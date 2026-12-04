package framework;

import adapter.ExportCsvController;
import adapter.MonthlySummaryController;
import adapter.MonthlySummaryPresenter;
import adapter.MonthlySummaryViewModel;
import adapter.MonthlySummaryViewModel.CategoryRow;
import adapter.MonthlySummaryViewModel.Totals;
import entity.ExchangeRate;
import entity.Money;
import entity.Transaction;
import entity.TransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.MonthlyTransactions.Query;
import usecase.export_csv.ExportCsvInteractor;
import usecase.monthly_summary.MonthlySummaryInteractor;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExportCsvFlowTest {
    @TempDir
    Path temp;

    @Test
    void exportsOnlySelectedMonthWithExactFieldsAndPendingQuotes() throws Exception {
        JsonLedgerStore store = new JsonLedgerStore(temp.resolve("ledger.json"));
        LocalDate november = LocalDate.of(2026, 11, 10);
        ExchangeRate quote = new ExchangeRate("USD", new BigDecimal("1.38"), november.minusDays(1), "Test");
        store.save(transaction("pending", november.plusDays(1), Optional.empty(), "=1+1"));
        store.save(transaction("converted", november, Optional.of(quote), "咖啡, \"朋友\"\nLunch"));
        store.save(transaction("october", november.minusMonths(1), Optional.empty(), "October only"));

        var viewModel = new MonthlySummaryViewModel();
        var messages = new AtomicReference<String>();
        viewModel.addExportListener(event -> messages.set((String) event.getNewValue()));
        var controller = new ExportCsvController(new ExportCsvInteractor(
                store, new CsvTransactionWriter(), new MonthlySummaryPresenter(viewModel)));
        Path csv = temp.resolve("november.csv");

        controller.exportMonth(november, csv.toString());
        assertEquals("Exported 2 transaction(s) for 2026-11.", messages.get());
        String exported = Files.readString(csv);
        assertTrue(exported.contains("2026-11-11,SPENDING,\"Food\",10.00,\"USD\",,PENDING,,\"'=1+1\""));
        assertTrue(exported.contains("2026-11-10,SPENDING,\"Food\",10.00,\"USD\",13.80,CONVERTED,2026-11-09,"
                + "\"咖啡, \"\"朋友\"\"\nLunch\""));
        assertFalse(exported.contains("October only"));

        Path missingDirectory = temp.resolve("missing/november.csv");
        controller.exportMonth(november, missingDirectory.toString());
        assertTrue(messages.get().startsWith("Could not write the CSV"));
        assertFalse(Files.exists(missingDirectory));
    }

    @Test
    void exportedRowsMatchTheMonthTypeAndCategoryTogether() throws Exception {
        var store = new InMemoryTransactionDataAccess();
        LocalDate date = LocalDate.of(2026, 11, 10);
        store.save(transaction("included", date, Optional.empty(), "Included Food spending"));
        store.save(new Transaction("wrong-type", date, TransactionType.INCOME, "Food",
                new Money(BigDecimal.TEN, "USD"), Optional.empty(), "Legacy Food income"));
        store.save(new Transaction("wrong-category", date, TransactionType.SPENDING, "Rent",
                new Money(BigDecimal.TEN, "USD"), Optional.empty(), "Excluded Rent spending"));
        store.save(transaction("wrong-month", date.minusMonths(1), Optional.empty(), "October spending"));

        var viewModel = new MonthlySummaryViewModel();
        var controller = new ExportCsvController(new ExportCsvInteractor(
                store, new CsvTransactionWriter(), new MonthlySummaryPresenter(viewModel)));
        Path csv = temp.resolve("filtered.csv");
        controller.exportMonth(date, TransactionType.SPENDING, "food", csv.toString());

        var lines = Files.readAllLines(csv);
        assertEquals(2, lines.size());
        assertTrue(lines.get(1).contains("Included Food spending"));
        assertTrue(lines.get(1).contains("PENDING"));
    }

    @Test
    void yearSummaryAndExportUseTheSameFilteredRowsAndPeriod() throws Exception {
        var store = new InMemoryTransactionDataAccess();
        LocalDate firstDay = LocalDate.of(2026, 1, 1);
        LocalDate lastDay = LocalDate.of(2026, 12, 31);
        var quote = new ExchangeRate("USD", new BigDecimal("1.38"), firstDay, "Test");
        store.save(transaction("jan", firstDay, Optional.of(quote), "January purchase"));
        store.save(transaction("dec", lastDay, Optional.empty(), "December purchase"));
        store.save(transaction("prior", firstDay.minusDays(1), Optional.empty(), "Previous year"));
        store.save(transaction("next", lastDay.plusDays(1), Optional.empty(), "Following year"));
        store.save(new Transaction("income", firstDay, TransactionType.INCOME, "Food",
                new Money(BigDecimal.TEN, "USD"), Optional.of(quote), "Food refund"));
        store.save(new Transaction("rent", lastDay, TransactionType.SPENDING, "Rent",
                new Money(BigDecimal.TEN, "USD"), Optional.empty(), "Rent expense"));

        var viewModel = new MonthlySummaryViewModel();
        var presenter = new MonthlySummaryPresenter(viewModel);
        var summary = new MonthlySummaryController(new MonthlySummaryInteractor(store, presenter, "CAD"));
        var export = new ExportCsvController(new ExportCsvInteractor(store, new CsvTransactionWriter(), presenter));
        var exportStatus = new AtomicReference<String>();
        viewModel.addExportListener(event -> exportStatus.set((String) event.getNewValue()));
        var selection = new Query(YearMonth.of(2026, 6), TransactionType.SPENDING, "food", true);

        summary.show(selection);
        var state = viewModel.getState();
        assertEquals("2026 (filtered results)", state.heading());
        assertEquals(new Totals("0.00 CAD", "13.80 CAD", "-13.80 CAD"), state.totals());
        assertEquals(List.of(new CategoryRow("Food", "13.80 CAD")), state.categories());
        assertTrue(state.message().contains("Pending conversions excluded: 1"));
        assertEquals(2, state.transactions().size());
        assertEquals("December purchase", state.transactions().get(0).note());
        assertEquals("January purchase", state.transactions().get(1).note());

        Path csv = temp.resolve("year.csv");
        export.export(selection, csv.toString());
        assertEquals("Exported 2 matching transaction(s) for 2026.", exportStatus.get());
        var rows = Files.readAllLines(csv);
        assertEquals(3, rows.size());
        assertTrue(rows.get(1).contains(",PENDING,,\"December purchase\""));
        assertTrue(rows.get(2).contains(",13.80,CONVERTED,2026-01-01,\"January purchase\""));
    }

    private static Transaction transaction(String id, LocalDate date, Optional<ExchangeRate> quote, String note) {
        return new Transaction(id, date, TransactionType.SPENDING, "Food",
                new Money(new BigDecimal("10"), "USD"), quote, note);
    }
}
