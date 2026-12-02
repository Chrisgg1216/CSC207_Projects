package usecase.export_csv;

import entity.Transaction;
import usecase.MonthlyTransactions;
import usecase.port.LedgerAccessException;
import usecase.port.TransactionCsvWriter;
import usecase.port.TransactionDataAccess;

import java.util.List;

public final class ExportCsvInteractor implements ExportCsvInputBoundary {
    private final TransactionDataAccess transactions;
    private final TransactionCsvWriter writer;
    private final ExportCsvOutputBoundary presenter;

    public ExportCsvInteractor(TransactionDataAccess transactions, TransactionCsvWriter writer,
                               ExportCsvOutputBoundary presenter) {
        this.transactions = transactions;
        this.writer = writer;
        this.presenter = presenter;
    }

    @Override
    public void execute(MonthlyTransactions.Query query, String destination) {
        if (query == null || query.month() == null || destination == null || destination.isBlank()) {
            presenter.showExportResult("Choose a month and a destination for the CSV.");
            return;
        }
        try {
            List<Transaction> rows = MonthlyTransactions.select(transactions, query);
            writer.write(destination, rows);
            String scope = query.isFiltered() ? "matching " : "";
            presenter.showExportResult("Exported " + rows.size() + " " + scope + "transaction(s) for " + query.periodKey() + ".");
        } catch (LedgerAccessException ex) {
            presenter.showExportResult(ex.getMessage());
        }
    }
}
