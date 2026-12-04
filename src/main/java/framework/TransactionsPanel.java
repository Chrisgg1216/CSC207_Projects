package framework;

import adapter.DeleteTransactionController;
import adapter.TransactionController;
import adapter.TransactionRow;
import adapter.TransactionViewModel;
import entity.TransactionType;
import usecase.port.LedgerAccessException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;

/** Add transactions without blocking the Swing event thread during HTTP. */
public class TransactionsPanel extends JPanel {
    private final TransactionController controller;
    private final TransactionViewModel viewModel;
    private final CalendarDatePicker date = new CalendarDatePicker("Transaction date");
    private final JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());
    private final JComboBox<String> category = new JComboBox<>();
    private final JComboBox<String> currency = new JComboBox<>(new String[] {"CAD", "USD", "CNY"});
    private final Function<TransactionType, List<String>> categoryNames;
    private final JTextField amount = new JTextField(8);
    private final JTextField note = new JTextField(20);
    private final JTextArea message = new JTextArea(2, 40);
    private final JButton add = new JButton("Add transaction");
    private final JButton refresh = new JButton("Refresh list");
    private final JButton retry = new JButton("Retry conversion");
    private final JButton undoDelete = new JButton("Undo delete");
    private final TransactionHistory history;
    private Runnable reloadAction = this::refresh;

    public TransactionsPanel(TransactionController controller, DeleteTransactionController deletion,
                             TransactionViewModel viewModel, Function<TransactionType, List<String>> categoryNames) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        this.viewModel = viewModel;
        this.categoryNames = categoryNames;
        LedgerStyle.page(this);

        type.setSelectedItem(TransactionType.SPENDING);
        type.getAccessibleContext().setAccessibleName("Income or spending");
        type.addActionListener(event -> updateCategories());
        updateCategories();
        category.getAccessibleContext().setAccessibleName("Transaction category");
        amount.getAccessibleContext().setAccessibleName("Original amount");
        amount.setHorizontalAlignment(JTextField.TRAILING);
        currency.setSelectedItem("CAD");
        currency.getAccessibleContext().setAccessibleName("Original currency");
        note.getAccessibleContext().setAccessibleName("Transaction note, optional");

        LedgerStyle.button(add, true);
        LedgerStyle.button(refresh, false);
        LedgerStyle.button(retry, false);
        JPanel inputs = new JPanel(new BorderLayout(12, 0));
        inputs.setOpaque(false);
        inputs.add(LedgerStyle.field("Date", date), BorderLayout.LINE_START);
        inputs.add(LedgerStyle.fields(LedgerStyle.field("Type", type), LedgerStyle.field("Category", category)),
                BorderLayout.CENTER);
        JPanel amounts = new JPanel(new BorderLayout(8, 0));
        amounts.setOpaque(false);
        amounts.add(LedgerStyle.field("Amount", amount), BorderLayout.CENTER);
        amounts.add(LedgerStyle.field("Currency", currency), BorderLayout.LINE_END);
        JPanel secondRow = new JPanel(new BorderLayout(12, 0));
        secondRow.setOpaque(false);
        secondRow.add(amounts, BorderLayout.LINE_START);
        secondRow.add(LedgerStyle.field("Note (optional)", note), BorderLayout.CENTER);
        JPanel formBody = new JPanel(new BorderLayout(0, 12));
        formBody.setOpaque(false);
        formBody.add(inputs, BorderLayout.NORTH);
        formBody.add(secondRow, BorderLayout.CENTER);
        formBody.add(LedgerStyle.row(add), BorderLayout.SOUTH);
        JPanel form = LedgerStyle.stack(LedgerStyle.title("Transactions"), formBody);
        history = new TransactionHistory(id -> runInBackground("Deleting transaction…",
                () -> deletion.delete(id), () -> { }));

        refresh.addActionListener(event -> refreshManually());
        add.addActionListener(event -> {
            LocalDate selectedDate = date.readDate().orElse(null);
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
            TransactionRow selected = history.selectedRow();
            if (selected != null && selected.pending()) {
                runInBackground("Checking the historical rate for this transaction…",
                        () -> controller.retryConversion(selected.id()), () -> { });
            }
        });
        history.addSelectionListener(event -> updateRetryButton());
        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.getAccessibleContext().setAccessibleName("Message");

        LedgerStyle.button(undoDelete, false);
        undoDelete.setVisible(false);
        undoDelete.addActionListener(event -> runInBackground("Restoring transaction…",
                deletion::undoDelete, () -> { }));
        JPanel feedback = new JPanel(new BorderLayout(8, 0));
        feedback.setOpaque(false);
        feedback.add(message, BorderLayout.CENTER);
        feedback.add(undoDelete, BorderLayout.LINE_END);

        add(form, BorderLayout.NORTH);
        add(LedgerStyle.section("Transaction history", history, history, retry, refresh), BorderLayout.CENTER);
        add(feedback, BorderLayout.SOUTH);

        viewModel.addPropertyChangeListener(event -> SwingUtilities.invokeLater(this::render));
        controller.refresh();
    }

    public void refresh() {
        updateCategories();
        if (add.isEnabled()) {
            controller.refresh();
        }
    }

    /** Re-read the ledger and update this panel when the user requests a refresh. */
    public void setReloadAction(Runnable reloadAction) {
        this.reloadAction = Objects.requireNonNull(reloadAction);
    }

    private void refreshManually() {
        try {
            reloadAction.run();
            TransactionViewModel.State state = viewModel.getState();
            if (!state.error()) {
                viewModel.update(state.rows(), LedgerStyle.refreshed(state.message()), false);
            }
        } catch (LedgerAccessException ex) {
            viewModel.showError(ex.getMessage());
        }
    }

    private void updateCategories() {
        List<String> categories = categoryNames.apply((TransactionType) type.getSelectedItem());
        Object selected = category.getSelectedItem();
        category.setModel(new DefaultComboBoxModel<>(categories.toArray(String[]::new)));
        category.setSelectedItem(selected != null && categories.contains(selected) ? selected : null);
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
        date.setEnabled(!busy);
        type.setEnabled(!busy);
        category.setEnabled(!busy);
        currency.setEnabled(!busy);
        amount.setEditable(!busy);
        note.setEditable(!busy);
        add.setEnabled(!busy);
        refresh.setEnabled(!busy);
        history.setDeletionEnabled(!busy);
        undoDelete.setEnabled(!busy);
        updateRetryButton();
    }

    private void updateRetryButton() {
        TransactionRow selected = history.selectedRow();
        retry.setEnabled(add.isEnabled() && selected != null && selected.pending());
    }

    private void render() {
        TransactionViewModel.State state = viewModel.getState();
        history.setRows(state.rows());
        updateRetryButton();
        message.setForeground(state.error() ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        String text = state.message();
        if (text.isEmpty() && state.canUndoDelete()) {
            text = "The last deletion can still be undone.";
        }
        message.setText((state.error() ? "Error: " : "") + text);
        undoDelete.setVisible(state.canUndoDelete());
    }
}
