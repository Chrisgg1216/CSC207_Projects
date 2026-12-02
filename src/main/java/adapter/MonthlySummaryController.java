package adapter;

import entity.TransactionType;
import usecase.MonthlyTransactions.Query;
import usecase.monthly_summary.MonthlySummaryInputBoundary;

import java.time.LocalDate;

public final class MonthlySummaryController {
    private final MonthlySummaryInputBoundary summary;

    public MonthlySummaryController(MonthlySummaryInputBoundary summary) {
        this.summary = summary;
    }

    public void showMonth(LocalDate selectedDate) {
        showMonth(selectedDate, null, null);
    }

    public void showMonth(LocalDate selectedDate, TransactionType type, String category) {
        show(Query.forDate(selectedDate, type, category));
    }

    public void show(Query selection) {
        summary.execute(selection);
    }
}
