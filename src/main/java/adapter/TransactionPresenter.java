package adapter;

import entity.Transaction;
import usecase.add_transaction.AddTransactionOutputBoundary;
import usecase.add_transaction.AddTransactionOutputData;
import usecase.delete_transaction.DeleteTransactionOutputBoundary;

import java.util.List;

public class TransactionPresenter implements AddTransactionOutputBoundary, DeleteTransactionOutputBoundary {
    private final TransactionViewModel viewModel;

    public TransactionPresenter(TransactionViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(AddTransactionOutputData output) {
        viewModel.update(rows(output.transactions()), output.message(), false);
    }

    @Override
    public void prepareDeletionResult(List<Transaction> transactions, String message, boolean canUndoDelete) {
        viewModel.update(rows(transactions), message, false, canUndoDelete);
    }

    private List<TransactionRow> rows(List<Transaction> transactions) {
        return transactions.stream().map(TransactionRow::from).toList();
    }

    @Override
    public void prepareFailView(String message) {
        viewModel.showError(message);
    }
}
