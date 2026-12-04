package framework;

import entity.Budget;
import entity.Category;
import entity.ExchangeRate;
import entity.Money;
import entity.Transaction;
import entity.TransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.port.LedgerAccessException;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonLedgerStoreTest {
    private static final LocalDate DATE = LocalDate.of(2026, 11, 10);
    private static final YearMonth MONTH = YearMonth.from(DATE);

    @TempDir
    Path temp;

    @Test
    void reopeningRestoresTransactionsBudgetsCategoriesAndExactQuotes() {
        Path file = temp.resolve("ledger.json");
        JsonLedgerStore store = new JsonLedgerStore(file);
        store.addCategory("出行", TransactionType.SPENDING);
        ExchangeRate rate = new ExchangeRate("USD", new BigDecimal("1.3819"), DATE.minusDays(1), "Test quote");
        Transaction converted = transaction("one", "出行", Optional.of(rate));
        Transaction pending = transaction("two", "Food", Optional.empty());

        store.save(converted);
        store.save(pending);
        store.save(new Budget(new Category("出行"), MONTH, money("25", "CAD")));
        store.save(new Budget(new Category("出行"), MONTH, money("30.45", "CAD")));

        JsonLedgerStore reopened = new JsonLedgerStore(file);
        assertEquals(converted, reopened.findAll().get(0));
        assertEquals(pending, reopened.findAll().get(1));
        assertEquals(money("13.82", "CAD"), reopened.findAll().get(0).convertedMoney().orElseThrow());
        assertTrue(reopened.findAll().get(1).convertedMoney().isEmpty());
        assertTrue(reopened.exists("出行"));
        assertEquals(money("30.45", "CAD"), reopened.find("出行", MONTH).orElseThrow().getLimit());
        assertEquals(1, reopened.findByMonth(MONTH).size());
    }

    @Test
    void renamePreservesHistoryAndUsageBlocksDeletion() {
        Path file = temp.resolve("ledger.json");
        JsonLedgerStore store = new JsonLedgerStore(file);
        store.save(transaction("one", "food", Optional.empty()));
        store.save(new Budget(new Category("FOOD"), MONTH, money("30", "CAD")));
        store.save(new Budget(new Category("Rent"), MONTH.plusMonths(1), money("50", "CAD")));

        assertThrows(IllegalArgumentException.class, () -> store.addCategory(" Food ", TransactionType.SPENDING));
        assertThrows(IllegalArgumentException.class, () -> store.renameCategory("Food", "rEnT"));
        store.renameCategory("food", "Dining");
        assertThrows(IllegalArgumentException.class, () -> store.deleteCategory("Dining"));
        assertThrows(IllegalArgumentException.class, () -> store.deleteCategory("Rent"));
        store.deleteCategory("Other");

        JsonLedgerStore reopened = new JsonLedgerStore(file);
        assertFalse(reopened.exists("Other"));
        assertFalse(reopened.exists("Food"));
        assertEquals("Dining", reopened.findAll().get(0).categoryName());
        assertTrue(reopened.find("dining", MONTH).isPresent());
        assertTrue(reopened.find("Food", MONTH).isEmpty());
    }

    @Test
    void corruptAndStaleFilesAreNotOverwritten() throws Exception {
        Path file = temp.resolve("ledger.json");
        JsonLedgerStore first = new JsonLedgerStore(file);
        JsonLedgerStore stale = new JsonLedgerStore(file);
        first.addCategory("Books", TransactionType.SPENDING);

        assertThrows(LedgerAccessException.class, () -> stale.addCategory("Travel", TransactionType.SPENDING));
        assertFalse(stale.exists("Travel"));
        assertTrue(new JsonLedgerStore(file).exists("Books"));

        Files.writeString(file, "{broken");
        assertThrows(LedgerAccessException.class, () -> new JsonLedgerStore(file));
        assertThrows(LedgerAccessException.class, () -> first.addCategory("Travel", TransactionType.SPENDING));
        assertEquals("{broken", Files.readString(file));
    }

    @Test
    void undoAfterRefreshingAStaleLedgerPreservesOtherWindowsChanges() {
        Path file = temp.resolve("ledger.json");
        var first = new JsonLedgerStore(file);
        Transaction pending = transaction("one", "Food", Optional.empty());
        first.save(pending);

        var second = new JsonLedgerStore(file);
        var deleted = first.delete(pending.id()).orElseThrow();
        Transaction other = transaction("two", "Rent", Optional.empty());
        assertThrows(LedgerAccessException.class, () -> second.save(other));
        second.reload();
        second.save(other);

        assertThrows(LedgerAccessException.class, () -> first.restore(deleted));
        assertEquals(List.of(other), new JsonLedgerStore(file).findAll());
        first.reload();
        first.restore(deleted);
        assertEquals(List.of(pending, other), new JsonLedgerStore(file).findAll());
        assertThrows(LedgerAccessException.class, () -> first.restore(deleted));
    }

    @Test
    void reloadSeesAnotherWindowsChangesAndAllowsNewSaves() {
        Path file = temp.resolve("ledger.json");
        var viewer = new JsonLedgerStore(file);
        viewer.reload();
        assertFalse(Files.exists(file));
        var writer = new JsonLedgerStore(file);
        writer.addCategory("Books", TransactionType.SPENDING);
        Transaction purchase = transaction("book", "Books", Optional.empty());
        writer.save(purchase);
        writer.save(new Budget(new Category("Books"), MONTH, money("25", "CAD")));

        viewer.reload();
        assertEquals(List.of(purchase), viewer.findAll());
        assertTrue(viewer.exists("Books"));
        assertEquals(money("25", "CAD"), viewer.find("Books", MONTH).orElseThrow().getLimit());
        viewer.renameCategory("Books", "Reading");
        writer.reload();
        assertEquals("Reading", writer.findAll().get(0).categoryName());
        assertTrue(writer.find("Reading", MONTH).isPresent());
    }

    @Test
    void invalidOrMissingReplacementPreservesTheLastValidSnapshotAndBlocksStaleSaves() throws Exception {
        Path file = temp.resolve("ledger.json");
        var store = new JsonLedgerStore(file);
        Transaction purchase = transaction("one", "Food", Optional.empty());
        store.save(purchase);
        String saved = Files.readString(file);
        String invalid = saved.replace("\"category\": \"Food\"", "\"category\": \"Unknown\"");
        Files.writeString(file, invalid);
        assertThrows(LedgerAccessException.class, store::reload);
        assertEquals(List.of(purchase), store.findAll());
        assertThrows(LedgerAccessException.class, () -> store.addCategory("Travel", TransactionType.SPENDING));
        assertEquals(invalid, Files.readString(file));

        Files.delete(file);
        assertThrows(LedgerAccessException.class, store::reload);
        assertEquals(List.of(purchase), store.findAll());
        assertThrows(LedgerAccessException.class, () -> store.addCategory("Travel", TransactionType.SPENDING));
        assertFalse(Files.exists(file));
        Files.writeString(file, saved);
        store.reload();
        store.addCategory("Travel", TransactionType.SPENDING);
        assertTrue(new JsonLedgerStore(file).exists("Travel"));
    }

    @Test
    void legacyLedgerKeepsHistoricalCategoriesAndEnforcesTypesForNewEntries() throws Exception {
        Path file = temp.resolve("legacy.json");
        String legacy = """
                {
                  "version": 1,
                  "categories": ["Food", "Grant"],
                  "transactions": [
                    {
                      "id": "legacy-food-income", "date": "2026-11-10", "type": "INCOME",
                      "category": "Food", "original": {"amount":"15.00","currency":"CAD"}
                    },
                    {
                      "id": "legacy-grant", "date": "2026-11-10", "type": "INCOME",
                      "category": "Grant", "original": {"amount":"150.00","currency":"CAD"}
                    }
                  ],
                  "budgets": [
                    {"category":"Food","month":"2026-11","limit":{"amount":"75.00","currency":"CAD"}}
                  ]
                }
                """;
        Files.writeString(file, legacy);
        JsonLedgerStore store = new JsonLedgerStore(file);
        assertEquals(legacy, Files.readString(file));
        assertTrue(store.exists("Food", TransactionType.SPENDING));
        assertFalse(store.exists("Food", TransactionType.INCOME));
        assertTrue(store.exists("Grant", TransactionType.INCOME));
        assertTrue(store.exists("Salary", TransactionType.INCOME));
        var oldRows = store.findAll();
        assertEquals("Food", oldRows.get(0).categoryName());
        assertEquals(TransactionType.INCOME, oldRows.get(0).type());
        assertTrue(store.find("Food", MONTH).isPresent());
        var deleted = store.delete(oldRows.get(0).id()).orElseThrow();
        store.restore(deleted);

        assertThrows(LedgerAccessException.class, () -> store.save(new Transaction(
                "new-food-income", DATE, TransactionType.INCOME, "Food", money("40", "CAD"),
                Optional.empty(), "")));
        assertThrows(LedgerAccessException.class, () ->
                store.save(new Budget(new Category("Grant"), MONTH, money("30", "CAD"))));
        store.addCategory("Pay", TransactionType.INCOME);
        store.renameCategory("Pay", "Wages");

        var reopened = new JsonLedgerStore(file);
        assertEquals(oldRows, reopened.findAll());
        assertTrue(reopened.find("Food", MONTH).isPresent());
        assertTrue(reopened.exists("Wages", TransactionType.INCOME));
        assertFalse(reopened.exists("Wages", TransactionType.SPENDING));
    }

    private static Transaction transaction(String id, String category, Optional<ExchangeRate> rate) {
        return new Transaction(id, DATE, TransactionType.SPENDING, category, money("10", "USD"), rate, "Test");
    }

    private static Money money(String amount, String currency) {
        return new Money(new BigDecimal(amount), currency);
    }
}
