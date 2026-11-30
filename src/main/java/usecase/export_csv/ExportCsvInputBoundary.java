package usecase.export_csv;

import usecase.MonthlyTransactions.Query;

public interface ExportCsvInputBoundary {
    void execute(Query query, String destination);
}
