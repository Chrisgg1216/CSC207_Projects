package adapter;

import entity.TransactionType;
import usecase.MonthlyTransactions.Query;
import usecase.export_csv.ExportCsvInputBoundary;

import java.time.LocalDate;

public final class ExportCsvController {
    private final ExportCsvInputBoundary useCase;

    public ExportCsvController(ExportCsvInputBoundary useCase) {
        this.useCase = useCase;
    }

    public void exportMonth(LocalDate date, String destination) {
        exportMonth(date, null, null, destination);
    }

    public void exportMonth(LocalDate date, TransactionType type, String category, String destination) {
        export(Query.forDate(date, type, category), destination);
    }

    public void export(Query selection, String destination) {
        useCase.execute(selection, destination);
    }
}
