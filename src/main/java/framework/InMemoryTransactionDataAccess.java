package framework;

import entity.ExchangeRate;
import entity.Transaction;
import usecase.port.LedgerAccessException;
import usecase.port.TransactionDataAccess;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Milestone prototype only: replace through the port when Person C adds JSON. */
public class InMemoryTransactionDataAccess implements TransactionDataAccess {
    private final Map<String, Transaction> transactions = new LinkedHashMap<>();

    @Override
    public synchronized void save(Transaction transaction) {
        transactions.put(transaction.id(), transaction);
    }

    @Override
    public synchronized Optional<DeletedTransaction> delete(String transactionId) {
        int index = new ArrayList<>(transactions.keySet()).indexOf(transactionId);
        if (index < 0) {
            return Optional.empty();
        }
        return Optional.of(new DeletedTransaction(transactions.remove(transactionId), index));
    }

    @Override
    public synchronized void restore(DeletedTransaction deleted) {
        if (transactions.containsKey(deleted.transaction().id())) {
            throw new LedgerAccessException("This transaction is already in the ledger.");
        }
        List<Transaction> updated = new ArrayList<>(transactions.values());
        updated.add(Math.min(deleted.index(), updated.size()), deleted.transaction());
        transactions.clear();
        updated.forEach(transaction -> transactions.put(transaction.id(), transaction));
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
