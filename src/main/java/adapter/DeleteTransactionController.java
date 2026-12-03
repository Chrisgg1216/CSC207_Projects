package adapter;

import usecase.delete_transaction.DeleteTransactionInputBoundary;

public final class DeleteTransactionController {
    private final DeleteTransactionInputBoundary deletion;

    public DeleteTransactionController(DeleteTransactionInputBoundary deletion) {
        this.deletion = deletion;
    }

    public void delete(String transactionId) {
        deletion.delete(transactionId);
    }

    public void undoDelete() {
        deletion.undoDelete();
    }
}
