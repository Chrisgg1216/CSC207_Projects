package usecase.delete_transaction;

import usecase.port.LedgerAccessException;
import usecase.port.SpendingChangeNotifier;
import usecase.port.TransactionDataAccess;
import usecase.port.TransactionDataAccess.DeletedTransaction;

import java.time.YearMonth;

/** Keeps the last successful deletion available for undo in the current session. */
public final class DeleteTransactionInteractor implements DeleteTransactionInputBoundary {
    private final TransactionDataAccess transactions;
    private final DeleteTransactionOutputBoundary presenter;
    private final SpendingChangeNotifier notifier;
    private DeletedTransaction lastDeleted;

    public DeleteTransactionInteractor(TransactionDataAccess transactions, DeleteTransactionOutputBoundary presenter,
                                       SpendingChangeNotifier notifier) {
        this.transactions = transactions;
        this.presenter = presenter;
        this.notifier = notifier;
    }

    @Override
    public synchronized void delete(String transactionId) {
        DeletedTransaction deleted;
        try {
            deleted = transactions.delete(transactionId).orElseThrow(() ->
                    new LedgerAccessException("This transaction no longer exists. Refresh the list."));
        } catch (LedgerAccessException ex) {
            presenter.prepareFailView(ex.getMessage());
            return;
        }
        lastDeleted = deleted;
        presenter.prepareDeletionResult(transactions.findAll(), "Transaction deleted.", true);
        notifier.spendingChanged(YearMonth.from(deleted.transaction().date()));
    }

    @Override
    public synchronized void undoDelete() {
        DeletedTransaction deleted = lastDeleted;
        if (deleted == null) {
            return;
        }
        try {
            transactions.restore(deleted);
        } catch (LedgerAccessException ex) {
            presenter.prepareFailView(ex.getMessage());
            return;
        }
        lastDeleted = null;
        presenter.prepareDeletionResult(transactions.findAll(), "Transaction restored.", false);
        notifier.spendingChanged(YearMonth.from(deleted.transaction().date()));
    }
}
