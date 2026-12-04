package framework;

import adapter.ExportCsvController;
import adapter.MonthlySummaryController;
import adapter.MonthlySummaryViewModel;
import entity.TransactionType;
import usecase.MonthlyTransactions.Query;
import usecase.port.LedgerAccessException;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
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
    private final JLabel heading = LedgerStyle.label(" ", 17, LedgerStyle.INK);
    private final JLabel income = LedgerStyle.label(" ", 15, LedgerStyle.INK);
    private final JLabel spending = LedgerStyle.label(" ", 15, LedgerStyle.INK);
    private final JLabel net = LedgerStyle.label(" ", 15, LedgerStyle.INK);
    private final JLabel actionResult = new JLabel(" ");
    private final JTextArea message = new JTextArea(2, 40);
    private final DefaultTableModel categoryModel = new DefaultTableModel(new String[] {"Category", "Spending"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable categories = new JTable(categoryModel);
    private final TransactionHistoryTable transactions = new TransactionHistoryTable(false);
    private final JPanel categoryResults;
    private final JPanel transactionResults;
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
        JPanel filters = new JPanel(new BorderLayout(12, 0));
        filters.setOpaque(false);
        filters.add(LedgerStyle.field("Period", period), BorderLayout.LINE_START);
        filters.add(LedgerStyle.fields(LedgerStyle.field("Type", type), LedgerStyle.field("Category", category)),
                BorderLayout.CENTER);

        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setOpaque(false);
        toolbar.add(LedgerStyle.title("Summary"), BorderLayout.LINE_START);
        toolbar.add(LedgerStyle.row(refreshButton), BorderLayout.LINE_END);

        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.getAccessibleContext().setAccessibleName("Message");

        message.setForeground(LedgerStyle.MUTED);
        message.setRows(1);
        message.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        JPanel top = LedgerStyle.stack(toolbar, filters, message);
        actionResult.getAccessibleContext().setAccessibleName("Summary action status");

        categories.getAccessibleContext().setAccessibleName("Spending by category");
        LedgerStyle.table(categories, row -> false);
        categories.getColumnModel().getColumn(0).setMinWidth(109);
        categories.getColumnModel().getColumn(0).setPreferredWidth(115);
        categories.getColumnModel().getColumn(1).setMinWidth(92);
        categories.getColumnModel().getColumn(1).setPreferredWidth(95);
        categories.setPreferredScrollableViewportSize(new Dimension(210, 100));
        transactions.setPreferredScrollableViewportSize(new Dimension(570, 100));
        categoryResults = tableResults(categories, "No converted spending");
        transactionResults = tableResults(transactions, "No transactions to show");

        JPanel breakdown = new JPanel(new GridLayout(1, 2, 24, 0));
        breakdown.setOpaque(false);
        breakdown.add(statement());
        breakdown.add(LedgerStyle.section("Spending by category", categories, categoryResults));
        JSplitPane groups = new JSplitPane(JSplitPane.VERTICAL_SPLIT, breakdown,
                LedgerStyle.section("Transactions", transactions, transactionResults, exportButton));
        groups.setBorder(BorderFactory.createEmptyBorder());
        groups.setOpaque(false);
        groups.setDividerSize(5);
        groups.setResizeWeight(0.25);

        add(top, BorderLayout.NORTH);
        add(groups, BorderLayout.CENTER);
        add(actionResult, BorderLayout.SOUTH);

        viewModel.addStateListener(event ->
                SwingUtilities.invokeLater(() -> render(viewModel.getState())));
        viewModel.addExportListener(event -> showAction((String) event.getNewValue(), false));
        refresh();
    }

    private JPanel statement() {
        JPanel totalLines = new JPanel(new GridLayout(3, 1, 0, 4));
        totalLines.setOpaque(false);
        totalLines.add(totalLine("Income", income));
        totalLines.add(totalLine("Spending", spending));
        JPanel netLine = totalLine("Net", net);
        net.setFont(net.getFont().deriveFont(Font.BOLD, 17f));
        netLine.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, LedgerStyle.LINE),
                BorderFactory.createEmptyBorder(3, 0, 0, 0)));
        totalLines.add(netLine);
        JPanel figures = new JPanel(new BorderLayout());
        figures.setOpaque(false);
        figures.add(totalLines, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(figures);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(LedgerStyle.CANVAS);
        scroll.getAccessibleContext().setAccessibleName("Income, spending and net for the selected period");
        JPanel statement = new JPanel(new BorderLayout(0, 8));
        statement.setOpaque(false);
        statement.add(heading, BorderLayout.NORTH);
        statement.add(scroll, BorderLayout.CENTER);
        return statement;
    }

    private static JPanel totalLine(String caption, JLabel amount) {
        JPanel line = new JPanel(new BorderLayout(12, 0));
        line.setOpaque(false);
        JLabel label = LedgerStyle.label(caption, 15, LedgerStyle.MUTED);
        label.setLabelFor(amount);
        amount.setHorizontalAlignment(SwingConstants.TRAILING);
        line.add(label, BorderLayout.LINE_START);
        line.add(amount, BorderLayout.LINE_END);
        return line;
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
        actionResult.setToolTipText(text.isBlank() ? null : text);
    }

    private TransactionType selectedType() {
        TypeChoice selected = (TypeChoice) type.getSelectedItem();
        return selected == null ? null : selected.type();
    }

    private String selectedCategory() {
        CategoryChoice selected = (CategoryChoice) category.getSelectedItem();
        return selected == null ? null : selected.name();
    }

    private static JPanel tableResults(JTable table, String emptyMessage) {
        JScrollPane scroll = LedgerStyle.listScroll(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        JLabel empty = LedgerStyle.label(emptyMessage, 13, LedgerStyle.MUTED);
        empty.setVerticalAlignment(JLabel.TOP);
        empty.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 0));
        JPanel body = new JPanel(new CardLayout());
        body.setOpaque(false);
        body.add(scroll, "table");
        body.add(empty, "empty");
        showResults(body, false);
        return body;
    }

    private static void showResults(JPanel body, boolean hasRows) {
        ((CardLayout) body.getLayout()).show(body, hasRows ? "table" : "empty");
    }

    private void render(MonthlySummaryViewModel.State state) {
        heading.setText(state.heading().isEmpty() ? " " : state.heading());
        var totals = state.totals();
        income.setText(totals == null ? " " : totals.income());
        spending.setText(totals == null ? " " : totals.spending());
        net.setText(totals == null ? " " : totals.net());
        message.setText(state.message());
        message.setVisible(!state.message().isEmpty());

        categoryModel.setRowCount(0);
        state.categories().forEach(row -> categoryModel.addRow(new String[] {row.name(), row.spending()}));
        transactions.setRows(state.transactions());
        showResults(categoryResults, !state.categories().isEmpty());
        showResults(transactionResults, !state.transactions().isEmpty());
    }
}
