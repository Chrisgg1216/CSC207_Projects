package framework;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import entity.Budget;
import entity.Category;
import entity.ExchangeRate;
import entity.Money;
import entity.Transaction;
import entity.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.Objects;
import java.util.Optional;

/** File schema uses ISO dates and exact decimal strings, independent of Java reflection on entities. */
final class LedgerJson {
    private static final int VERSION = 2;
    private static final List<String> DEFAULT_SPENDING = List.of("Food", "Rent", "Transport", "Entertainment", "Other");
    private static final List<String> DEFAULT_INCOME = List.of("Salary", "Scholarship", "Other income");
    private static final Gson GSON = new GsonBuilder()
            .setStrictness(Strictness.STRICT).setPrettyPrinting().create();

    record Ledger(List<Category> categories, List<Transaction> transactions, List<Budget> budgets) {
        Ledger {
            categories = List.copyOf(categories);
            transactions = List.copyOf(transactions);
            budgets = List.copyOf(budgets);
        }
    }

    static Ledger emptyLedger() {
        return new Ledger(withDefaultIncome(DEFAULT_SPENDING.stream().map(Category::new).toList()),
                List.of(), List.of());
    }

    static Ledger decode(String json) {
        JsonObject root = Objects.requireNonNull(GSON.fromJson(json, JsonObject.class));
        Integer version = GSON.fromJson(root.get("version"), Integer.class);
        if (version == null) {
            throw new IllegalArgumentException("Ledger format version is required.");
        }
        return switch (version) {
            case 1 -> decodeLegacy(GSON.fromJson(root, LegacyFileData.class));
            case VERSION -> {
                FileData file = GSON.fromJson(root, FileData.class);
                yield new Ledger(file.categories().stream().map(CategoryRow::toCategory).toList(),
                        file.transactions().stream().map(TransactionRow::toTransaction).toList(),
                        file.budgets().stream().map(BudgetRow::toBudget).toList());
            }
            default -> throw new IllegalArgumentException("Unsupported ledger format version.");
        };
    }

    private static Ledger decodeLegacy(LegacyFileData file) {
        List<Transaction> transactions = file.transactions().stream().map(TransactionRow::toTransaction).toList();
        List<Budget> budgets = file.budgets().stream().map(BudgetRow::toBudget).toList();
        Set<String> spendingNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        spendingNames.addAll(DEFAULT_SPENDING);
        budgets.forEach(budget -> spendingNames.add(budget.getCategory().getName()));
        Set<String> incomeNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        incomeNames.addAll(DEFAULT_INCOME);
        for (Transaction transaction : transactions) {
            (transaction.type() == TransactionType.INCOME ? incomeNames : spendingNames)
                    .add(transaction.categoryName());
        }

        // Preserve historical references. A category with spending or a budget remains a
        // spending choice for new entries even if it was also used for income under v1.
        List<String> legacyNames = file.categories().stream().map(name -> new Category(name).getName()).toList();
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(legacyNames);
        if (transactions.stream().anyMatch(item -> !names.contains(item.categoryName()))
                || budgets.stream().anyMatch(item -> !names.contains(item.getCategory().getName()))) {
            throw new IllegalArgumentException("Invalid category references in legacy ledger.");
        }
        List<Category> categories = legacyNames.stream()
                .map(name -> {
                    TransactionType type = incomeNames.contains(name) && !spendingNames.contains(name)
                            ? TransactionType.INCOME : TransactionType.SPENDING;
                    return new Category(name, type);
                }).toList();
        return new Ledger(withDefaultIncome(categories), transactions, budgets);
    }

    private static List<Category> withDefaultIncome(List<Category> categories) {
        List<Category> result = new ArrayList<>(categories);
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        categories.forEach(category -> names.add(category.getName()));
        for (String name : DEFAULT_INCOME) {
            if (names.add(name)) {
                result.add(new Category(name, TransactionType.INCOME));
            }
        }
        if (result.stream().noneMatch(category -> category.getType() == TransactionType.INCOME)) {
            String fallback = "Income";
            int suffix = 2;
            while (!names.add(fallback)) {
                fallback = "Income " + suffix++;
            }
            result.add(new Category(fallback, TransactionType.INCOME));
        }
        return result;
    }

    static String encode(Ledger ledger) {
        return GSON.toJson(new FileData(VERSION, ledger.categories().stream().map(CategoryRow::from).toList(),
                ledger.transactions().stream().map(TransactionRow::from).toList(),
                ledger.budgets().stream().map(BudgetRow::from).toList())) + "\n";
    }

    private record LegacyFileData(List<String> categories, List<TransactionRow> transactions, List<BudgetRow> budgets) { }

    private record FileData(int version, List<CategoryRow> categories,
                            List<TransactionRow> transactions, List<BudgetRow> budgets) { }

    private record CategoryRow(String name, TransactionType type) {
        static CategoryRow from(Category category) {
            return new CategoryRow(category.getName(), category.getType());
        }

        Category toCategory() {
            return new Category(name, type);
        }
    }

    private record MoneyRow(String amount, String currency) {
        static MoneyRow from(Money money) {
            return new MoneyRow(money.getAmount().toPlainString(), money.getCurrency());
        }

        Money toMoney() {
            return new Money(new BigDecimal(amount), currency);
        }
    }

    private record QuoteRow(String currency, String cadPerUnit, String observedDate, String source) {
        static QuoteRow from(ExchangeRate rate) {
            return new QuoteRow(rate.currency(), rate.cadPerUnit().toPlainString(),
                    rate.observedDate().toString(), rate.source());
        }

        ExchangeRate toQuote() {
            return new ExchangeRate(currency, new BigDecimal(cadPerUnit), LocalDate.parse(observedDate), source);
        }
    }

    private record TransactionRow(String id, String date, TransactionType type, String category,
                                  MoneyRow original, QuoteRow quote, String note) {
        static TransactionRow from(Transaction transaction) {
            return new TransactionRow(transaction.id(), transaction.date().toString(), transaction.type(),
                    transaction.categoryName(), MoneyRow.from(transaction.originalMoney()),
                    transaction.exchangeRate().map(QuoteRow::from).orElse(null), transaction.note());
        }

        Transaction toTransaction() {
            return new Transaction(id, LocalDate.parse(date), type, category, original.toMoney(),
                    Optional.ofNullable(quote).map(QuoteRow::toQuote), note);
        }
    }

    private record BudgetRow(String category, String month, MoneyRow limit) {
        static BudgetRow from(Budget budget) {
            return new BudgetRow(budget.getCategory().getName(), budget.getMonth().toString(),
                    MoneyRow.from(budget.getLimit()));
        }

        Budget toBudget() {
            return new Budget(new Category(category), YearMonth.parse(month), limit.toMoney());
        }
    }
}
