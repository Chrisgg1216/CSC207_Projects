package framework;

import adapter.ExportCsvController;
import adapter.MonthlySummaryController;
import adapter.MonthlySummaryViewModel;
import entity.TransactionType;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The Summary tab: income, spending, net, category totals and the month's transactions. */
public final class MonthlySummaryPanel extends JPanel {
    private final JSpinner date = DateSpinners.create("Any date in the month to show");
    private static final CategoryChoice ALL_CATEGORIES = new CategoryChoice(null);
    private final JComboBox<TypeChoice> type = new JComboBox<>(new TypeChoice[] {
            new TypeChoice("All types", null), new TypeChoice("Income", TransactionType.INCOME),
            new TypeChoice("Spending", TransactionType.SPENDING)
    });
    private final JComboBox<CategoryChoice> category = new JComboBox<>();
    private final JLabel heading = new JLabel(" ");
    private final JLabel totals = new JLabel(" ");
    private final JLabel exportResult = new JLabel(" ");
    private final JTextArea message = new JTextArea(2, 40);
    private final DefaultListModel<String> categoryModel = new DefaultListModel<>();
    private final DefaultListModel<String> transactionModel = new DefaultListModel<>();
    private final JList<String> categories = new JList<>(categoryModel);
    private final JList<String> transactions = new JList<>(transactionModel);
    private final MonthlySummaryController controller;
    private final Supplier<List<String>> categoryNames;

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
        super(new BorderLayout(8, 8));
        this.controller = controller;
        this.categoryNames = categoryNames;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel dateLabel = new JLabel("Choose any date in the month:");
        dateLabel.setLabelFor(date);
        JButton refreshButton = new JButton("Refresh summary");
        date.addChangeListener(event -> showSelection());
        type.addActionListener(event -> showSelection());
        category.addActionListener(event -> showSelection());
        refreshButton.addActionListener(event -> refresh());

        JPanel picker = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        picker.add(dateLabel);
        picker.add(date);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        JLabel typeLabel = new JLabel("Type:");
        typeLabel.setLabelFor(type);
        type.getAccessibleContext().setAccessibleName("Summary transaction type");
        filters.add(typeLabel);
        filters.add(type);
        JLabel categoryLabel = new JLabel("Category:");
        categoryLabel.setLabelFor(category);
        category.getAccessibleContext().setAccessibleName("Summary category");
        filters.add(categoryLabel);
        filters.add(category);
        picker.add(refreshButton);
        JButton exportButton = new JButton("Export CSV…");
        exportButton.addActionListener(event -> chooseExportDestination(exportController));
        picker.add(exportButton);

        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.getAccessibleContext().setAccessibleName("Message");

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        for (JComponent part : new JComponent[] {picker, filters, heading, totals, message, exportResult}) {
            part.setAlignmentX(Component.LEFT_ALIGNMENT);
            top.add(part);
        }

        categories.getAccessibleContext().setAccessibleName("Spending by category");
        transactions.getAccessibleContext().setAccessibleName("Matching transactions");
        JScrollPane categoryScroll = new JScrollPane(categories);
        categoryScroll.setBorder(BorderFactory.createTitledBorder("Spending by category"));
        JScrollPane transactionScroll = new JScrollPane(transactions);
        transactionScroll.setBorder(BorderFactory.createTitledBorder("Transactions"));
        JSplitPane groups = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, categoryScroll, transactionScroll);
        groups.setResizeWeight(0.32);

        add(top, BorderLayout.NORTH);
        add(groups, BorderLayout.CENTER);

        viewModel.addStateListener(event ->
                SwingUtilities.invokeLater(() -> render(viewModel.getState())));
        viewModel.addExportListener(event -> exportResult.setText((String) event.getNewValue()));
        refresh();
    }

    private void chooseExportDestination(ExportCsvController exportController) {
        LocalDate selectedDate = DateSpinners.readDate(date).orElse(null);
        if (selectedDate == null) {
            showSelection();
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export matching transactions");
        chooser.setSelectedFile(new java.io.File("transactions-" + YearMonth.from(selectedDate) + ".csv"));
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
        exportController.exportMonth(selectedDate, selectedType(), selectedCategory(), destination.toString());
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
        exportResult.setText(" ");
        controller.showMonth(DateSpinners.readDate(date).orElse(null), selectedType(), selectedCategory());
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
