package usecase.monthly_summary;

import entity.Money;
import entity.Transaction;

import usecase.MonthlyTransactions.Query;
import java.util.List;

public record MonthlySummaryOutputData(Query query, Money income, Money spending,
                                       List<CategoryTotal> categoryTotals, List<Transaction> transactions,
                                       int pendingConversions) {
    public MonthlySummaryOutputData {
        categoryTotals = List.copyOf(categoryTotals);
        transactions = List.copyOf(transactions);
    }

    public record CategoryTotal(String category, Money spending) { }
}
