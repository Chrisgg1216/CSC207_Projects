package usecase.monthly_summary;

import usecase.MonthlyTransactions.Query;

public interface MonthlySummaryInputBoundary {
    void execute(Query query);
}
