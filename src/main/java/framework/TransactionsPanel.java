package framework;

import adapter.TransactionController;
import adapter.TransactionViewModel;
import entity.TransactionType;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;

/** Add transactions without blocking the Swing event thread during HTTP. */
public class TransactionsPanel extends JPanel {
    private final TransactionController controller;
    private final TransactionViewModel viewModel;
    private final JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());
    private final JComboBox<String> category = new JComboBox<>();
    private final Function<TransactionType, List<String>> categoryNames;
    private final DefaultListModel<TransactionViewModel.Row> listModel = new DefaultListModel<>();
    private final JList<TransactionViewModel.Row> list = new JList<>(listModel);
    private final JTextField amount = new JTextField(8);
    private final JTextField note = new JTextField(20);
    private final JTextArea message = new JTextArea(2, 40);
    private final JButton add = new JButton("Add transaction");
    private final JButton refresh = new JButton("Refresh list");
    private final JButton retry = new JButton("Retry conversion");

    public TransactionsPanel(TransactionController controller, TransactionViewModel viewModel,
                             Function<TransactionType, List<String>> categoryNames) {
        super(new BorderLayout(8, 8));
        this.controller = controller;
        this.viewModel = viewModel;
        this.categoryNames = categoryNames;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JSpinner date = DateSpinners.create("Transaction date");
        type.setSelectedItem(TransactionType.SPENDING);
        type.getAccessibleContext().setAccessibleName("Income or spending");
        type.addActionListener(event -> updateCategories());
        updateCategories();
        category.getAccessibleContext().setAccessibleName("Transaction category");
        amount.getAccessibleContext().setAccessibleName("Original amount");
        JComboBox<String> currency = new JComboBox<>(new String[] {"CAD", "USD", "CNY"});
        currency.setSelectedItem("CAD");
        currency.getAccessibleContext().setAccessibleName("Original currency");
        note.getAccessibleContext().setAccessibleName("Transaction note, optional");

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row1.add(label("Date:", date));
        row1.add(date);
        row1.add(label("Type:", type));
        row1.add(type);
        row1.add(label("Category:", category));
        row1.add(category);
        row1.add(label("Amount:", amount));
        row1.add(amount);
        row1.add(currency);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row2.add(label("Note (optional):", note));
        row2.add(note);
        row2.add(add);
        row2.add(refresh);
        row2.add(retry);

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Transactions — base currency CAD");
        for (JComponent part : new JComponent[] {title, row1, row2}) {
            part.setAlignmentX(Component.LEFT_ALIGNMENT);
            form.add(part);
        }

        refresh.addActionListener(event -> controller.refresh());
        add.addActionListener(event -> {
            LocalDate selectedDate = DateSpinners.readDate(date).orElse(null);
            if (selectedDate == null) {
                viewModel.showError("Enter a valid date (YYYY-MM-DD).");
                return;
            }
            TransactionType selectedType = (TransactionType) type.getSelectedItem();
            String selectedCategory = (String) category.getSelectedItem();
            String selectedAmount = amount.getText();
            String selectedCurrency = (String) currency.getSelectedItem();
            String selectedNote = note.getText();
            runInBackground("Saving transaction; checking historical exchange rate if needed…",
                    () -> controller.add(selectedDate, selectedType, selectedCategory, selectedAmount,
                            selectedCurrency, selectedNote),
                    () -> {
                        amount.setText("");
                        note.setText("");
                    });
        });
        retry.setEnabled(false);
        retry.setToolTipText("Select a pending transaction to retry its historical currency conversion.");
        retry.addActionListener(event -> {
            TransactionViewModel.Row selected = list.getSelectedValue();
            if (selected != null && selected.pending()) {
                runInBackground("Checking the historical rate for this transaction…",
                        () -> controller.retryConversion(selected.id()), () -> { });
            }
        });
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addListSelectionListener(event -> updateRetryButton());

        list.getAccessibleContext().setAccessibleName(
                "Transactions with original amount, reference CAD amount and conversion status");
        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.getAccessibleContext().setAccessibleName("Message");

        add(form, BorderLayout.NORTH);
        add(new JScrollPane(list), BorderLayout.CENTER);
        add(message, BorderLayout.SOUTH);

        viewModel.addPropertyChangeListener(event -> SwingUtilities.invokeLater(this::render));
        controller.refresh();
    }

    public void refresh() {
        updateCategories();
        if (add.isEnabled()) {
            controller.refresh();
        }
    }

    private void updateCategories() {
        List<String> categories = categoryNames.apply((TransactionType) type.getSelectedItem());
        Object selected = category.getSelectedItem();
        category.setModel(new DefaultComboBoxModel<>(categories.toArray(String[]::new)));
        category.setSelectedItem(selected != null && categories.contains(selected) ? selected : null);
    }

    private static JLabel label(String text, Component target) {
        JLabel label = new JLabel(text);
        label.setLabelFor(target);
        return label;
    }

    private void runInBackground(String workingMessage, Runnable operation, Runnable onSuccess) {
        setBusy(true);
        message.setText(workingMessage);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                operation.run();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    if (!viewModel.isError()) {
                        onSuccess.run();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    viewModel.showError("Operation interrupted. Refresh the list before trying again.");
                } catch (ExecutionException ex) {
                    viewModel.showError("Could not complete the operation. Refresh the list before trying again.");
                } finally {
                    setBusy(false);
                    render();
                }
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        amount.setEditable(!busy);
        note.setEditable(!busy);
        add.setEnabled(!busy);
        refresh.setEnabled(!busy);
        updateRetryButton();
    }

    private void updateRetryButton() {
        TransactionViewModel.Row selected = list.getSelectedValue();
        retry.setEnabled(add.isEnabled() && selected != null && selected.pending());
    }

    private void render() {
        TransactionViewModel.Row selected = list.getSelectedValue();
        TransactionViewModel.State state = viewModel.getState();
        listModel.clear();
        for (TransactionViewModel.Row row : state.rows()) {
            listModel.addElement(row);
            if (selected != null && row.id().equals(selected.id())) {
                list.setSelectedIndex(listModel.size() - 1);
            }
        }
        if (listModel.isEmpty()) {
            listModel.addElement(new TransactionViewModel.Row("",
                    "No transactions yet. Add your first income or spending record.", false));
        }
        updateRetryButton();
        message.setText((state.error() ? "Error: " : "") + state.message());
    }
}
