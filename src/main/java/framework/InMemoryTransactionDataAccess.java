package framework;

import entity.ExchangeRate;
import entity.Transaction;
import usecase.port.TransactionDataAccess;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Milestone prototype only: replace through the port when Person C adds JSON. */
public class InMemoryTransactionDataAccess implements TransactionDataAccess {
    private final Map<String, Transaction> transactions = new LinkedHashMap<>();

    @Override
    public synchronized void save(Transaction transaction) {
        transactions.put(transaction.id(), transaction);
    }

    @Override
    public synchronized boolean saveQuoteIfPending(String transactionId, ExchangeRate quote) {
        Transaction existing = transactions.get(transactionId);
        if (existing == null || existing.exchangeRate().isPresent()) {
            return false;
        }
        transactions.put(transactionId, existing.withExchangeRate(quote));
        return true;
    }

    @Override
    public synchronized List<Transaction> findAll() {
        return List.copyOf(transactions.values());
    }
}
