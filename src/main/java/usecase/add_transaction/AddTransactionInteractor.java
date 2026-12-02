package usecase.add_transaction;

import entity.ExchangeRate;
import entity.Money;
import entity.Transaction;
import usecase.port.CategoryDataAccess;
import usecase.port.ExchangeRateGateway;
import usecase.port.ExchangeRateUnavailableException;
import usecase.port.SpendingChangeNotifier;
import usecase.port.LedgerAccessException;
import usecase.port.TransactionDataAccess;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Add one transaction; an unavailable quote never silently becomes a zero amount. */
public class AddTransactionInteractor implements AddTransactionInputBoundary {
    private final TransactionDataAccess transactions;
    private final CategoryDataAccess categories;
    private final ExchangeRateGateway rates;
    private final AddTransactionOutputBoundary presenter;
    private final Clock clock;
    private final SpendingChangeNotifier notifier;

    public AddTransactionInteractor(TransactionDataAccess transactions, CategoryDataAccess categories,
                                    ExchangeRateGateway rates, AddTransactionOutputBoundary presenter,
                                    Clock clock) {
        this(transactions, categories, rates, presenter, clock, SpendingChangeNotifier.NONE);
    }

    /** The notifier is told after each saved transaction, so other screens can update themselves. */
    public AddTransactionInteractor(TransactionDataAccess transactions, CategoryDataAccess categories,
                                    ExchangeRateGateway rates, AddTransactionOutputBoundary presenter,
                                    Clock clock, SpendingChangeNotifier notifier) {
        this.transactions = transactions;
        this.categories = categories;
        this.rates = rates;
        this.presenter = presenter;
        this.clock = clock;
        this.notifier = notifier;
    }

    @Override
    public void execute(AddTransactionInputData input) {
        String error = validate(input);
        if (error != null) {
            presenter.prepareFailView(error);
            return;
        }
        String currency = input.currency().trim().toUpperCase(Locale.ROOT);
        Optional<ExchangeRate> quote;
        try {
            quote = findQuote(currency, input.date());
        } catch (ExchangeRateUnavailableException ex) {
            quote = Optional.empty();
        }
        Transaction transaction = new Transaction(UUID.randomUUID().toString(), input.date(), input.type(),
                input.categoryName(), new Money(input.amount(), currency), quote, input.note());
        try {
            transactions.save(transaction);
        } catch (LedgerAccessException ex) {
            presenter.prepareFailView(ex.getMessage());
            return;
        }
        String message = quote.isPresent() ? "Transaction added. CAD amounts are reference estimates."
                : "Transaction added [PENDING CONVERSION]. No quote available; excluded from budget totals.";
        presenter.prepareSuccessView(new AddTransactionOutputData(transactions.findAll(), message));
        notifier.spendingChanged(YearMonth.from(input.date()));
    }

    @Override
    public void retryConversion(String transactionId) {
        Optional<Transaction> pending = transactions.findAll().stream()
                .filter(item -> item.id().equals(transactionId) && item.exchangeRate().isEmpty())
                .findFirst();
        if (pending.isEmpty()) {
            presenter.prepareFailView("Choose a transaction with a pending conversion.");
            return;
        }
        Transaction transaction = pending.orElseThrow();
        try {
            Optional<ExchangeRate> quote = findQuote(transaction.originalMoney().getCurrency(), transaction.date());
            if (quote.isEmpty()) {
                presenter.prepareFailView("No historical quote is available for this date. Conversion is still pending.");
                return;
            }
            if (!transactions.saveQuoteIfPending(transaction.id(), quote.orElseThrow())) {
                presenter.prepareFailView("This transaction is no longer pending. Refresh the list.");
                return;
            }
        } catch (ExchangeRateUnavailableException ex) {
            presenter.prepareFailView("Could not reach the exchange-rate service. Conversion is still pending.");
            return;
        } catch (LedgerAccessException ex) {
            presenter.prepareFailView(ex.getMessage());
            return;
        }
        presenter.prepareSuccessView(new AddTransactionOutputData(
                transactions.findAll(), "Conversion updated. CAD amounts are reference estimates."));
        notifier.spendingChanged(YearMonth.from(transaction.date()));
    }

    private Optional<ExchangeRate> findQuote(String currency, LocalDate date) {
        if (currency.equals("CAD")) {
            return Optional.of(new ExchangeRate("CAD", BigDecimal.ONE, date, "Identity"));
        }
        return rates.findRate(currency, date);
    }

    private String validate(AddTransactionInputData input) {
        if (input == null || input.date() == null || input.date().isAfter(LocalDate.now(clock))) {
            return "Choose a valid transaction date, not in the future.";
        }
        if (input.type() == null) {
            return "Choose income or spending.";
        }
        if (input.categoryName() == null || input.categoryName().isBlank()
                || !categories.exists(input.categoryName().trim(), input.type())) {
            return "Choose a category for this transaction type.";
        }
        if (input.amount() == null || input.amount().signum() <= 0
                || input.amount().stripTrailingZeros().scale() > 2) {
            return "Amount must be positive with at most two decimal places.";
        }
        if (input.currency() == null
                || !Set.of("CAD", "USD", "CNY").contains(input.currency().trim().toUpperCase(Locale.ROOT))) {
            return "Choose CAD, USD or CNY.";
        }
        return null;
    }

    @Override
    public void refresh() {
        presenter.prepareSuccessView(new AddTransactionOutputData(transactions.findAll(), ""));
    }
}
