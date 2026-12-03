package usecase.delete_transaction;

public interface DeleteTransactionInputBoundary {
    void delete(String transactionId);

    void undoDelete();
}
