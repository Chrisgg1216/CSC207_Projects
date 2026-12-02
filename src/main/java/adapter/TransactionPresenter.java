package adapter;

import entity.Transaction;
import usecase.add_transaction.AddTransactionOutputBoundary;
import usecase.add_transaction.AddTransactionOutputData;

public class TransactionPresenter implements AddTransactionOutputBoundary {
    private final TransactionViewModel viewModel;

    public TransactionPresenter(TransactionViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(AddTransactionOutputData output) {
        var rows = output.transactions().stream()
                .map(item -> new TransactionViewModel.Row(item.id(), format(item), item.exchangeRate().isEmpty()))
                .toList();
        viewModel.update(rows, output.message(), false);
    }

    private String format(Transaction t) {
        String conversion = t.exchangeRate().map(quote -> {
            String source = quote.currency().equals("CAD") ? "" : "; " + quote.source();
            return t.convertedMoney().orElseThrow() + " (reference; rate "
                    + quote.cadPerUnit().toPlainString() + ", " + quote.observedDate() + source + ")";
        })
                .orElse("[PENDING CONVERSION]");
        return t.date() + " | " + t.type() + " | " + t.categoryName() + " | "
                + t.originalMoney() + " → " + conversion + (t.note().isEmpty() ? "" : " | " + t.note());
    }

    @Override
    public void prepareFailView(String message) {
        viewModel.showError(message);
    }
}
