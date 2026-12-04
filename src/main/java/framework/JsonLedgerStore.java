package framework;

import entity.Budget;
import entity.Money;
import entity.Category;
import entity.ExchangeRate;
import entity.Transaction;
import entity.TransactionType;
import usecase.port.BudgetDataAccess;
import usecase.port.CategoryManagementDataAccess;
import usecase.port.LedgerAccessException;
import usecase.port.TransactionDataAccess;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/** One shared, versioned ledger for transactions, budgets and category references. */
public final class JsonLedgerStore implements TransactionDataAccess, BudgetDataAccess, CategoryManagementDataAccess {
    private final Path file;
    private LedgerJson.Ledger ledger;
    private String loadedJson;

    public JsonLedgerStore(Path file) {
        this.file = file.toAbsolutePath().normalize();
        try {
            loadSnapshot();
        } catch (IOException | RuntimeException ex) {
            throw new LedgerAccessException("Cannot open the ledger at " + this.file
                    + ". Check the file and permissions before restarting.", ex);
        }
    }

    /** Loads the latest complete save, retaining the current snapshot if the new file is unreadable. */
    public synchronized void reload() {
        try {
            loadSnapshot();
        } catch (IOException | RuntimeException ex) {
            throw new LedgerAccessException("Could not refresh the ledger at " + file
                    + ". Check the file and permissions, then refresh again.", ex);
        }
    }

    private void loadSnapshot() throws IOException {
        String json = readFile();
        if (ledger != null && Objects.equals(json, loadedJson)) {
            return;
        }
        if (json == null && loadedJson != null) {
            throw new NoSuchFileException(file.toString());
        }
        LedgerJson.Ledger snapshot = json == null ? LedgerJson.emptyLedger() : LedgerJson.decode(json);
        validateReferences(snapshot);
        ledger = snapshot;
        loadedJson = json;
    }

    @Override
    public synchronized List<Transaction> findAll() {
        return ledger.transactions();
    }

    @Override
    public synchronized void save(Transaction transaction) {
        String name = currentCategory(transaction.categoryName())
                .filter(category -> category.getType() == transaction.type())
                .map(Category::getName)
                .orElseThrow(() -> new LedgerAccessException("The category changed. Choose a category and try again."));
        List<Transaction> updated = new ArrayList<>(ledger.transactions());
        updated.removeIf(existing -> existing.id().equals(transaction.id()));
        updated.add(withCategory(transaction, name));
        commit(new LedgerJson.Ledger(ledger.categories(), updated, ledger.budgets()));
    }

    @Override
    public synchronized Optional<DeletedTransaction> delete(String transactionId) {
        List<Transaction> updated = new ArrayList<>(ledger.transactions());
        for (int index = 0; index < updated.size(); index++) {
            if (updated.get(index).id().equals(transactionId)) {
                Transaction removed = updated.remove(index);
                commit(new LedgerJson.Ledger(ledger.categories(), updated, ledger.budgets()));
                return Optional.of(new DeletedTransaction(removed, index));
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized void restore(DeletedTransaction deleted) {
        Transaction transaction = deleted.transaction();
        List<Transaction> updated = new ArrayList<>(ledger.transactions());
        if (updated.stream().anyMatch(item -> item.id().equals(transaction.id()))) {
            throw new LedgerAccessException("This transaction is already in the ledger.");
        }
        // A legacy category can have both income and spending records.
        currentCategory(transaction.categoryName()).orElseThrow(() -> new LedgerAccessException(
                "The original category no longer exists. Recreate it before undoing the deletion."));
        updated.add(Math.min(deleted.index(), updated.size()), transaction);
        commit(new LedgerJson.Ledger(ledger.categories(), updated, ledger.budgets()));
    }

    @Override
    public synchronized boolean saveQuoteIfPending(String transactionId, ExchangeRate quote) {
        List<Transaction> updated = new ArrayList<>(ledger.transactions());
        for (int i = 0; i < updated.size(); i++) {
            Transaction existing = updated.get(i);
            if (existing.id().equals(transactionId) && existing.exchangeRate().isEmpty()) {
                updated.set(i, existing.withExchangeRate(quote));
                commit(new LedgerJson.Ledger(ledger.categories(), updated, ledger.budgets()));
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized Optional<Budget> find(String categoryName, YearMonth month) {
        return ledger.budgets().stream().filter(budget -> matchesBudget(budget, categoryName, month)).findFirst();
    }

    @Override
    public synchronized List<Budget> findByMonth(YearMonth month) {
        return ledger.budgets().stream().filter(budget -> budget.getMonth().equals(month)).toList();
    }

    @Override
    public synchronized void save(Budget budget) {
        String name = currentCategory(budget.getCategory().getName())
                .filter(category -> category.getType() == TransactionType.SPENDING)
                .map(Category::getName)
                .orElseThrow(() -> new LedgerAccessException("The category changed. Choose a category and try again."));
        List<Budget> updated = new ArrayList<>(ledger.budgets());
        updated.removeIf(existing -> matchesBudget(existing, name, budget.getMonth()));
        updated.add(withCategory(budget, name));
        commit(new LedgerJson.Ledger(ledger.categories(), ledger.transactions(), updated));
    }

    @Override
    public synchronized boolean changeLimit(String categoryName, YearMonth month, Money expected, Money replacement) {
        Money current = find(categoryName, month).map(Budget::getLimit).orElse(null);
        if (!Objects.equals(current, expected)) {
            return false;
        }
        if (replacement != null) {
            save(new Budget(new Category(categoryName), month, replacement));
        } else {
            List<Budget> updated = ledger.budgets().stream()
                    .filter(budget -> !matchesBudget(budget, categoryName, month))
                    .toList();
            commit(new LedgerJson.Ledger(ledger.categories(), ledger.transactions(), updated));
        }
        return true;
    }

    @Override
    public synchronized List<Category> findAllCategories() {
        return ledger.categories();
    }

    @Override
    public synchronized void addCategory(String name, TransactionType type) {
        Category category = new Category(name, type);
        requireAvailable(category.getName());
        List<Category> updated = new ArrayList<>(ledger.categories());
        updated.add(category);
        commit(new LedgerJson.Ledger(updated, ledger.transactions(), ledger.budgets()));
    }

    @Override
    public synchronized void renameCategory(String currentName, String newName) {
        Category existing = requireCategory(currentName);
        String oldName = existing.getName();
        String updatedName = new Category(newName).getName();
        if (oldName.equals(updatedName)) {
            return;
        }
        if (!oldName.equalsIgnoreCase(updatedName)) {
            requireAvailable(updatedName);
        }
        Category renamed = new Category(updatedName, existing.getType());
        List<Category> categories = ledger.categories().stream()
                .map(category -> category.equals(existing) ? renamed : category).toList();
        List<Transaction> transactions = ledger.transactions().stream()
                .map(item -> item.categoryName().equalsIgnoreCase(oldName) ? withCategory(item, updatedName) : item)
                .toList();
        List<Budget> budgets = ledger.budgets().stream()
                .map(item -> item.getCategory().getName().equalsIgnoreCase(oldName) ? withCategory(item, updatedName) : item)
                .toList();
        commit(new LedgerJson.Ledger(categories, transactions, budgets));
    }

    @Override
    public synchronized void deleteCategory(String name) {
        Category category = requireCategory(name);
        String existing = category.getName();
        if (ledger.transactions().stream().anyMatch(item -> item.categoryName().equalsIgnoreCase(existing))
                || ledger.budgets().stream().anyMatch(item -> item.getCategory().getName().equalsIgnoreCase(existing))) {
            throw new IllegalArgumentException("This category is used by a transaction or budget and cannot be deleted.");
        }
        List<Category> categories = ledger.categories().stream().filter(item -> !item.equals(category)).toList();
        commit(new LedgerJson.Ledger(categories, ledger.transactions(), ledger.budgets()));
    }

    private void commit(LedgerJson.Ledger updated) {
        try {
            Files.createDirectories(file.getParent());
            Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
            try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                if (!Objects.equals(loadedJson, readFile())) {
                    throw new LedgerAccessException("The ledger changed in another session. Refresh before saving.");
                }
                String json = LedgerJson.encode(updated);
                AtomicTextFile.write(file, json);
                loadedJson = json;
                ledger = updated;
            }
        } catch (IOException | OverlappingFileLockException ex) {
            throw new LedgerAccessException("Could not save the ledger at " + file + ".", ex);
        }
    }

    private String readFile() throws IOException {
        try {
            return Files.readString(file);
        } catch (NoSuchFileException ex) {
            return null;
        }
    }

    private static void validateReferences(LedgerJson.Ledger snapshot) {
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (Category category : snapshot.categories()) {
            if (!names.add(category.getName())) {
                throw new IllegalArgumentException("Duplicate category in ledger.");
            }
        }
        var ids = new HashSet<String>();
        for (Transaction transaction : snapshot.transactions()) {
            if (!ids.add(transaction.id()) || !names.contains(transaction.categoryName())) {
                throw new IllegalArgumentException("Invalid transaction references in ledger.");
            }
        }
        var budgetNamesByMonth = new HashMap<YearMonth, TreeSet<String>>();
        for (Budget budget : snapshot.budgets()) {
            String name = budget.getCategory().getName();
            if (!names.contains(name) || !budgetNamesByMonth.computeIfAbsent(budget.getMonth(),
                    month -> new TreeSet<>(String.CASE_INSENSITIVE_ORDER)).add(name)) {
                throw new IllegalArgumentException("Invalid budget references in ledger.");
            }
        }
    }

    private Optional<Category> currentCategory(String name) {
        return ledger.categories().stream().filter(item -> item.getName().equalsIgnoreCase(name.trim())).findFirst();
    }

    private Category requireCategory(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Choose a category.");
        }
        return currentCategory(name).orElseThrow(() -> new IllegalArgumentException("Category no longer exists."));
    }

    private void requireAvailable(String name) {
        if (currentCategory(name).isPresent()) {
            throw new IllegalArgumentException("A category with that name already exists.");
        }
    }

    private static boolean matchesBudget(Budget budget, String name, YearMonth month) {
        return budget.getCategory().getName().equalsIgnoreCase(name.trim()) && budget.getMonth().equals(month);
    }

    private static Transaction withCategory(Transaction item, String name) {
        return new Transaction(item.id(), item.date(), item.type(), name, item.originalMoney(),
                item.exchangeRate(), item.note());
    }

    private static Budget withCategory(Budget item, String name) {
        return new Budget(new Category(name), item.getMonth(), item.getLimit());
    }
}
