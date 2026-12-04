package usecase.delete_transaction;

import entity.Transaction;

import java.util.List;

public interface DeleteTransactionOutputBoundary {
    void prepareDeletionResult(List<Transaction> transactions, String message, boolean canUndoDelete);

    void prepareFailView(String message);
}
