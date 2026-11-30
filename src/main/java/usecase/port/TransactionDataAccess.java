package usecase.port;

import entity.ExchangeRate;
import entity.Transaction;
import java.util.List;

/** Shared storage contract for transactions. */
public interface TransactionDataAccess {
    void save(Transaction transaction);

    List<Transaction> findAll();

    /** Attach a quote only while this record exists and is still pending. */
    boolean saveQuoteIfPending(String transactionId, ExchangeRate quote);
}
