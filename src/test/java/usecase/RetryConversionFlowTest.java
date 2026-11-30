package usecase;

import adapter.TransactionController;
import adapter.TransactionPresenter;
import adapter.TransactionViewModel;
import entity.ExchangeRate;
import entity.Money;
import entity.TransactionType;
import framework.JsonLedgerStore;
import framework.SpendingEventBus;
import framework.TransactionSpendingDataAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.add_transaction.AddTransactionInteractor;
import usecase.port.ExchangeRateUnavailableException;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RetryConversionFlowTest {
    @TempDir
    Path directory;

    @Test
    void retryUpdatesTheSamePersistedTransactionAndNotifiesBudgetOnce() {
        Path file = directory.resolve("ledger.json");
        JsonLedgerStore ledger = new JsonLedgerStore(file);
        LocalDate date = LocalDate.of(2025, 11, 15);
        YearMonth month = YearMonth.from(date);
        var requests = new AtomicInteger();
        var reply = new AtomicReference<ExchangeRate>();
        var notifications = new ArrayList<YearMonth>();
        var spendingEvents = new SpendingEventBus();
        spendingEvents.addListener(notifications::add);
        var viewModel = new TransactionViewModel();
        var controller = new TransactionController(new AddTransactionInteractor(
                ledger, ledger, (currency, requested) -> {
                    assertEquals("USD", currency);
                    assertEquals(date, requested);
                    requests.incrementAndGet();
                    return Optional.ofNullable(reply.get());
                }, new TransactionPresenter(viewModel), Clock.systemUTC(), spendingEvents));

        controller.add(date, TransactionType.SPENDING, "Food", "50", "USD", "Lunch");
        var original = ledger.findAll().get(0);
        assertTrue(viewModel.getState().rows().get(0).pending());
        controller.retryConversion(original.id());
        assertEquals(List.of(original), ledger.findAll());
        assertTrue(viewModel.getMessage().contains("still pending"));
        assertEquals(List.of(month), notifications);

        var quote = new ExchangeRate("USD", new BigDecimal("1.4317"), date.minusDays(1), "Bank of Canada");
        reply.set(quote);
        controller.retryConversion(original.id());

        var reopened = new JsonLedgerStore(file);
        assertEquals(List.of(original.withExchangeRate(quote)), reopened.findAll());
        assertEquals(original.id(), viewModel.getState().rows().get(0).id());
        assertFalse(viewModel.getState().rows().get(0).pending());
        assertTrue(viewModel.getState().rows().get(0).text().contains(quote.observedDate() + "; Bank of Canada"));
        assertEquals(new Money(new BigDecimal("71.59"), "CAD"),
                new TransactionSpendingDataAccess(reopened).totalSpent("Food", month, "CAD"));

        controller.retryConversion(original.id());
        assertEquals(3, requests.get());
        assertEquals(List.of(month, month), notifications);
        assertEquals(1, ledger.findAll().size());
    }

    @Test
    void networkFailureDuringRetryPreservesThePendingRecord() {
        var ledger = new JsonLedgerStore(directory.resolve("ledger.json"));
        var viewModel = new TransactionViewModel();
        var controller = new TransactionController(new AddTransactionInteractor(
                ledger, ledger, (currency, date) -> {
                    throw new ExchangeRateUnavailableException("offline", null);
                }, new TransactionPresenter(viewModel), Clock.systemUTC()));

        controller.add(LocalDate.of(2025, 11, 15), TransactionType.SPENDING, "Food", "20", "CNY", "");
        var original = ledger.findAll().get(0);
        controller.retryConversion(original.id());

        assertEquals(List.of(original), ledger.findAll());
        assertTrue(viewModel.isError());
        assertTrue(viewModel.getState().rows().get(0).pending());
        assertTrue(viewModel.getMessage().contains("exchange-rate service"));
    }
}
