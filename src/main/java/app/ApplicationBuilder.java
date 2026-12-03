package app;

import adapter.BudgetController;
import adapter.BudgetPresenter;
import adapter.BudgetViewModel;
import adapter.CategoryController;
import adapter.CategoryPresenter;
import adapter.CategoryViewModel;
import adapter.DeleteTransactionController;
import adapter.ExportCsvController;
import adapter.MonthlySummaryController;
import adapter.MonthlySummaryPresenter;
import adapter.MonthlySummaryViewModel;
import adapter.TransactionController;
import adapter.TransactionPresenter;
import adapter.TransactionViewModel;
import entity.Category;
import entity.TransactionType;
import framework.BankOfCanadaExchangeRateGateway;
import framework.BudgetPanel;
import framework.CategoriesPanel;
import framework.CsvTransactionWriter;
import framework.JsonLedgerStore;
import framework.LedgerNavigation;
import framework.MonthlySummaryPanel;
import framework.SpendingEventBus;
import framework.TransactionSpendingDataAccess;
import framework.TransactionsPanel;
import usecase.add_transaction.AddTransactionInteractor;
import usecase.check_budget.CheckBudgetInteractor;
import usecase.delete_transaction.DeleteTransactionInteractor;
import usecase.export_csv.ExportCsvInteractor;
import usecase.manage_categories.CategoryManagementInteractor;
import usecase.monthly_summary.MonthlySummaryInteractor;
import usecase.port.ExchangeRateGateway;
import usecase.set_budget.SetBudgetInteractor;

import javax.swing.JTabbedPane;
import java.nio.file.Path;
import java.time.Clock;

/** Creates data access, use cases, presenters, controllers and views, and connects them. */
public class ApplicationBuilder {
    private static final String BASE_CURRENCY = "CAD";

    private final JsonLedgerStore ledger;
    private final ExchangeRateGateway exchangeRates;
    private final SpendingEventBus spendingEvents = new SpendingEventBus();

    public ApplicationBuilder() {
        this(Path.of(System.getProperty("user.home"), ".csc207-budget", "ledger.json"));
    }

    public ApplicationBuilder(Path ledgerPath) {
        this(ledgerPath, new BankOfCanadaExchangeRateGateway());
    }

    ApplicationBuilder(Path ledgerPath, ExchangeRateGateway exchangeRates) {
        ledger = new JsonLedgerStore(ledgerPath);
        this.exchangeRates = exchangeRates;
    }

    public JTabbedPane buildTabs() {
        JTabbedPane tabs = LedgerNavigation.create();
        TransactionsPanel transactions = buildTransactionsView();
        BudgetPanel budget = buildBudgetView();
        MonthlySummaryPanel summary = buildSummaryView();
        CategoriesPanel categories = buildCategoriesView();

        tabs.addTab("Transactions", transactions);
        tabs.addTab("Budget", budget);
        tabs.addTab("Summary", summary);
        tabs.addTab("Categories", categories);
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() == summary) {
                summary.refresh();
            } else if (tabs.getSelectedComponent() == transactions) {
                transactions.refresh();
            } else if (tabs.getSelectedComponent() == budget) {
                budget.refresh(ledger.findAllNames(TransactionType.SPENDING));
            } else if (tabs.getSelectedComponent() == categories) {
                categories.refresh();
            }
        });
        return tabs;
    }

    private BudgetPanel buildBudgetView() {
        BudgetViewModel viewModel = new BudgetViewModel();
        BudgetPresenter presenter = new BudgetPresenter(viewModel);
        BudgetController controller = new BudgetController(
                new SetBudgetInteractor(ledger, ledger, presenter),
                new CheckBudgetInteractor(ledger, new TransactionSpendingDataAccess(ledger), presenter),
                BASE_CURRENCY);
        BudgetPanel panel = new BudgetPanel(controller, viewModel, ledger.findAllNames(TransactionType.SPENDING));
        panel.setReloadAction(() -> {
            ledger.reload();
            panel.refresh(ledger.findAllNames(TransactionType.SPENDING));
        });
        spendingEvents.addListener(panel::onSpendingChanged);
        return panel;
    }

    private TransactionsPanel buildTransactionsView() {
        TransactionViewModel viewModel = new TransactionViewModel();
        TransactionPresenter presenter = new TransactionPresenter(viewModel);
        TransactionController controller = new TransactionController(new AddTransactionInteractor(
                ledger, ledger, exchangeRates, presenter, Clock.systemDefaultZone(), spendingEvents));
        var deletion = new DeleteTransactionController(new DeleteTransactionInteractor(ledger, presenter, spendingEvents));
        TransactionsPanel panel = new TransactionsPanel(controller, deletion, viewModel, ledger::findAllNames);
        panel.setReloadAction(() -> {
            ledger.reload();
            panel.refresh();
        });
        return panel;
    }

    private MonthlySummaryPanel buildSummaryView() {
        MonthlySummaryViewModel viewModel = new MonthlySummaryViewModel();
        MonthlySummaryPresenter presenter = new MonthlySummaryPresenter(viewModel);
        MonthlySummaryController controller = new MonthlySummaryController(
                new MonthlySummaryInteractor(ledger, presenter, BASE_CURRENCY));
        ExportCsvController export = new ExportCsvController(
                new ExportCsvInteractor(ledger, new CsvTransactionWriter(), presenter));
        MonthlySummaryPanel panel = new MonthlySummaryPanel(controller, viewModel, export,
                () -> ledger.findAllCategories().stream().map(Category::getName).toList(), ledger::reload);
        spendingEvents.addListener(panel::onSpendingChanged);
        return panel;
    }

    private CategoriesPanel buildCategoriesView() {
        CategoryViewModel viewModel = new CategoryViewModel();
        CategoryPresenter presenter = new CategoryPresenter(viewModel);
        CategoryController controller = new CategoryController(new CategoryManagementInteractor(ledger, presenter));
        return new CategoriesPanel(controller, viewModel, ledger::reload);
    }
}
