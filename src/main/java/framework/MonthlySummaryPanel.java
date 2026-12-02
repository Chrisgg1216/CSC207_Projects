package framework;

import adapter.ExportCsvController;
import adapter.MonthlySummaryController;
import adapter.MonthlySummaryViewModel;
import entity.TransactionType;
import usecase.MonthlyTransactions.Query;
import usecase.port.LedgerAccessException;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The Summary tab: income, spending, net, category totals and the month's transactions. */
public final class MonthlySummaryPanel extends JPanel {
    private final MonthPicker period = new MonthPicker("Summary period", true);
    private static final CategoryChoice ALL_CATEGORIES = new CategoryChoice(null);
    private final JComboBox<TypeChoice> type = new JComboBox<>(new TypeChoice[] {
            new TypeChoice("All types", null), new TypeChoice("Income", TransactionType.INCOME),
            new TypeChoice("Spending", TransactionType.SPENDING)
    });
    private final JComboBox<CategoryChoice> category = new JComboBox<>();
    private final JLabel heading = LedgerStyle.label(" ", 19, LedgerStyle.INK);
    private final JLabel totals = LedgerStyle.label(" ", 15, LedgerStyle.INK);
    private final JLabel actionResult = new JLabel(" ");
    private final JTextArea message = new JTextArea(2, 40);
    private final DefaultListModel<String> categoryModel = new DefaultListModel<>();
    private final DefaultListModel<String> transactionModel = new DefaultListModel<>();
    private final JList<String> categories = new JList<>(categoryModel);
    private final JList<String> transactions = new JList<>(transactionModel);
    private final MonthlySummaryController controller;
    private final Supplier<List<String>> categoryNames;
    private final Runnable reload;

    private record TypeChoice(String label, TransactionType type) {
        @Override
        public String toString() { return label; }
    }

    private record CategoryChoice(String name) {
        @Override
        public String toString() { return name == null ? "All categories" : name; }
    }

    public MonthlySummaryPanel(MonthlySummaryController controller, MonthlySummaryViewModel viewModel,
                               ExportCsvController exportController, Supplier<List<String>> categoryNames) {
        this(controller, viewModel, exportController, categoryNames, () -> { });
    }

    public MonthlySummaryPanel(MonthlySummaryController controller, MonthlySummaryViewModel viewModel,
                               ExportCsvController exportController, Supplier<List<String>> categoryNames,
                               Runnable reload) {
        super(new BorderLayout(0, 12));
        this.controller = controller;
        this.categoryNames = categoryNames;
        this.reload = reload;
        LedgerStyle.page(this);

        JButton refreshButton = new JButton("Refresh summary");
        period.addChangeListener(this::showSelection);
        type.addActionListener(event -> showSelection());
        category.addActionListener(event -> showSelection());
        refreshButton.addActionListener(event -> refreshFromDisk());

        type.getAccessibleContext().setAccessibleName("Summary transaction type");
        category.getAccessibleContext().setAccessibleName("Summary category");
        JButton exportButton = new JButton("Export CSV…");
        exportButton.addActionListener(event -> chooseExportDestination(exportController));
        LedgerStyle.button(refreshButton, false);
        LedgerStyle.button(exportButton, true);
        JPanel form = new JPanel(new BorderLayout(12, 8));
        form.setOpaque(false);
        form.add(LedgerStyle.field("Period", period), BorderLayout.LINE_START);
        form.add(LedgerStyle.fields(LedgerStyle.field("Type", type), LedgerStyle.field("Category", category)),
                BorderLayout.CENTER);
        form.add(LedgerStyle.row(refreshButton, exportButton), BorderLayout.SOUTH);

        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.getAccessibleContext().setAccessibleName("Message");

        message.setForeground(LedgerStyle.MUTED);
        heading.setBorder(BorderFactory.createEmptyBorder(12, 0, 4, 0));
        JPanel top = LedgerStyle.stack(LedgerStyle.title("Spending summary"), LedgerStyle.card(form),
                heading, totals, message);
        actionResult.getAccessibleContext().setAccessibleName("Summary action status");

        categories.getAccessibleContext().setAccessibleName("Spending by category");
        transactions.getAccessibleContext().setAccessibleName("Matching transactions");
        categories.setCellRenderer(new LedgerStyle.RowRenderer());
        transactions.setCellRenderer(new LedgerStyle.RowRenderer());
        JSplitPane groups = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, LedgerStyle.listCard("Spending by category", categories),
                LedgerStyle.listCard("Transactions", transactions));
        groups.setBorder(BorderFactory.createEmptyBorder());
        groups.setResizeWeight(0.32);

        add(top, BorderLayout.NORTH);
        add(groups, BorderLayout.CENTER);
        add(actionResult, BorderLayout.SOUTH);

        viewModel.addStateListener(event ->
                SwingUtilities.invokeLater(() -> render(viewModel.getState())));
        viewModel.addExportListener(event -> showAction((String) event.getNewValue(), false));
        refresh();
    }

    private void chooseExportDestination(ExportCsvController exportController) {
        Query selected = selection();
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export matching transactions");
        chooser.setSelectedFile(new java.io.File("transactions-" + selected.periodKey() + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path destination = chooser.getSelectedFile().toPath();
        if (!destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            destination = destination.resolveSibling(destination.getFileName() + ".csv");
        }
        if (Files.exists(destination) && JOptionPane.showConfirmDialog(this,
                "Replace " + destination.getFileName() + "?", "Replace CSV",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        exportController.export(selected, destination.toString());
    }

    private void refreshFromDisk() {
        try {
            reload.run();
            refresh();
            showAction(LedgerStyle.refreshed(""), false);
        } catch (LedgerAccessException ex) {
            showAction(ex.getMessage(), true);
        }
    }

    public void onSpendingChanged(YearMonth changed) {
        SwingUtilities.invokeLater(() -> {
            if (selection().includes(changed)) {
                showSelection();
            }
        });
    }

    public void refresh() {
        var selected = (CategoryChoice) category.getSelectedItem();
        var choices = new ArrayList<CategoryChoice>();
        choices.add(ALL_CATEGORIES);
        categoryNames.get().stream().map(CategoryChoice::new).forEach(choices::add);
        var model = new DefaultComboBoxModel<>(choices.toArray(CategoryChoice[]::new));
        if (choices.contains(selected)) {
            model.setSelectedItem(selected);
        }
        category.setModel(model);
        showSelection();
    }

    private void showSelection() {
        showAction(" ", false);
        controller.show(selection());
    }

    private Query selection() {
        return new Query(period.getMonth(), selectedType(), selectedCategory(), period.isWholeYear());
    }

    private void showAction(String text, boolean error) {
        actionResult.setForeground(error ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        actionResult.setText(text);
    }

    private TransactionType selectedType() {
        TypeChoice selected = (TypeChoice) type.getSelectedItem();
        return selected == null ? null : selected.type();
    }

    private String selectedCategory() {
        CategoryChoice selected = (CategoryChoice) category.getSelectedItem();
        return selected == null ? null : selected.name();
    }

    private void render(MonthlySummaryViewModel.State state) {
        heading.setText(state.heading().isEmpty() ? " " : state.heading());
        totals.setText(state.totals().isEmpty() ? " " : state.totals());
        message.setText(state.message());
        message.setVisible(!state.message().isEmpty());
        categoryModel.clear();
        state.categoryLines().forEach(categoryModel::addElement);
        if (categoryModel.isEmpty()) {
            categoryModel.addElement("No converted spending");
        }
        transactionModel.clear();
        state.transactionLines().forEach(transactionModel::addElement);
        if (transactionModel.isEmpty()) {
            transactionModel.addElement("No transactions to show");
        }
    }
}
