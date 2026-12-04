package adapter;

import adapter.MonthlySummaryViewModel.CategoryRow;
import adapter.MonthlySummaryViewModel.Totals;
import usecase.export_csv.ExportCsvOutputBoundary;
import usecase.monthly_summary.MonthlySummaryOutputBoundary;
import usecase.monthly_summary.MonthlySummaryOutputData;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class MonthlySummaryPresenter implements MonthlySummaryOutputBoundary, ExportCsvOutputBoundary {
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);
    private final MonthlySummaryViewModel viewModel;

    public MonthlySummaryPresenter(MonthlySummaryViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(MonthlySummaryOutputData summary) {
        Totals totals = new Totals(summary.income().toString(), summary.spending().toString(),
                summary.income().subtract(summary.spending()).toString());
        var categories = summary.categoryTotals().stream()
                .map(category -> new CategoryRow(category.category(), category.spending().toString()))
                .toList();
        var transactions = summary.transactions().stream().map(TransactionRow::from).toList();
        String message = "";
        if (summary.pendingConversions() > 0) {
            message = "Totals are partial. Pending conversions excluded: " + summary.pendingConversions() + ".";
        } else if (transactions.isEmpty()) {
            message = summary.query().isFiltered() ? "No transactions match these filters."
                    : summary.query().wholeYear() ? "No transactions for this year." : "No transactions for this month.";
        }
        String heading = summary.query().wholeYear() ? summary.query().periodKey() : summary.query().month().format(MONTH_FORMAT);
        if (summary.query().isFiltered()) {
            heading += " (filtered results)";
        }
        viewModel.setState(new MonthlySummaryViewModel.State(heading, totals, categories, transactions, message));
    }

    @Override
    public void showExportResult(String message) {
        viewModel.showExportResult(message);
    }

    @Override
    public void prepareFailView(String message) {
        viewModel.setState(new MonthlySummaryViewModel.State("Monthly summary", null, List.of(), List.of(), message));
    }
}
