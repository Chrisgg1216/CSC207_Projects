package usecase.port;

import entity.ExchangeRate;
import entity.Transaction;
import java.util.List;
import java.util.Optional;

/** Shared storage contract for transactions. */
public interface TransactionDataAccess {
    record DeletedTransaction(Transaction transaction, int index) { }

    void save(Transaction transaction);

    /** Remove a transaction by ID and return its original row for undo. */
    Optional<DeletedTransaction> delete(String transactionId);

    /** Restore the original row without overwriting an existing transaction. */
    void restore(DeletedTransaction deleted);

    List<Transaction> findAll();

    /** Attach a quote only while this record exists and is still pending. */
    boolean saveQuoteIfPending(String transactionId, ExchangeRate quote);
}
