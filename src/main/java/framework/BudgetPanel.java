package framework;

import adapter.BudgetController;
import adapter.BudgetRow;
import adapter.BudgetViewModel;
import usecase.port.LedgerAccessException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * The Budget tab: set a monthly limit per category and see spent / remaining /
 * status. Status is shown as text and a symbol, not only color.
 */
public class BudgetPanel extends JPanel {

    private final BudgetController controller;
    private final BudgetViewModel viewModel;

    private final JComboBox<String> categoryBox;
    private final JTextField limitField = new JTextField(8);
    private final MonthPicker monthPicker = new MonthPicker("Budget month");
    private final BudgetHistory history = new BudgetHistory(this::startEdit, this::deleteBudget);
    private final CardLayout formLayout = new CardLayout();
    private final JPanel forms = new JPanel(formLayout);
    private final JLabel editBudgetLabel = LedgerStyle.label("", 14, LedgerStyle.INK);
    private final JTextField editLimitField = new JTextField(8);
    private final JButton undo = new JButton();
    private BudgetRow editing;
    private final JTextArea messageArea = new JTextArea(2, 40);
    private Runnable reloadAction = this::refresh;

    public BudgetPanel(BudgetController controller, BudgetViewModel viewModel, List<String> categoryNames) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        this.viewModel = viewModel;
        LedgerStyle.page(this);

        categoryBox = new JComboBox<>(categoryNames.toArray(new String[0]));
        categoryBox.setSelectedIndex(-1);
        categoryBox.getAccessibleContext().setAccessibleName("Category");

        monthPicker.addChangeListener(this::refresh);
        limitField.getAccessibleContext().setAccessibleName("Monthly limit in " + controller.getBaseCurrency());

        JButton setButton = new JButton("Set budget");
        setButton.addActionListener(e -> onSetBudget());
        JButton refreshButton = new JButton("Refresh status");
        refreshButton.addActionListener(e -> refreshManually());

        LedgerStyle.button(setButton, true);
        LedgerStyle.button(refreshButton, false);
        JPanel inputs = new JPanel(new BorderLayout(12, 0));
        inputs.setOpaque(false);
        inputs.add(LedgerStyle.field("Month", monthPicker), BorderLayout.LINE_START);
        inputs.add(LedgerStyle.fields(LedgerStyle.field("Category", categoryBox),
                LedgerStyle.field("Monthly limit (" + controller.getBaseCurrency() + ")", limitField)),
                BorderLayout.CENTER);
        JPanel form = new JPanel(new BorderLayout(0, 12));
        form.setOpaque(false);
        form.add(inputs, BorderLayout.NORTH);
        form.add(LedgerStyle.row(setButton, refreshButton), BorderLayout.CENTER);
        forms.setOpaque(false);
        forms.add(form, "set");
        forms.add(createEditForm(), "edit");
        JPanel top = LedgerStyle.stack(LedgerStyle.title("Monthly budgets"), LedgerStyle.card(forms));

        messageArea.setEditable(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setOpaque(false);
        messageArea.getAccessibleContext().setAccessibleName("Message");

        LedgerStyle.button(undo, false);
        undo.addActionListener(event -> {
            controller.undoBudgetChange();
            refreshAfterChange();
        });
        JPanel feedback = new JPanel(new BorderLayout(8, 0));
        feedback.setOpaque(false);
        feedback.add(messageArea, BorderLayout.CENTER);
        feedback.add(LedgerStyle.row(undo), BorderLayout.LINE_END);

        add(top, BorderLayout.NORTH);
        add(LedgerStyle.listCard("Budget status by category", history), BorderLayout.CENTER);
        add(feedback, BorderLayout.SOUTH);

        viewModel.addPropertyChangeListener(evt -> SwingUtilities.invokeLater(this::render));
        render();
    }

    public void refresh(List<String> categories) {
        Object selected = categoryBox.getSelectedItem();
        categoryBox.setModel(new DefaultComboBoxModel<>(categories.toArray(String[]::new)));
        categoryBox.setSelectedItem(selected != null && categories.contains(selected) ? selected : null);
        refresh();
    }

    /** Re-read the ledger and update this panel when the user requests a refresh. */
    public void setReloadAction(Runnable reloadAction) {
        this.reloadAction = Objects.requireNonNull(reloadAction);
    }

    private JPanel createEditForm() {
        editLimitField.getAccessibleContext().setAccessibleName("Edited monthly limit");
        editLimitField.addActionListener(event -> saveEdit());
        JButton save = new JButton("Save changes");
        save.addActionListener(event -> saveEdit());
        LedgerStyle.button(save, true);
        JButton cancel = new JButton("Cancel edit");
        cancel.addActionListener(event -> {
            finishEdit();
            refresh();
        });
        LedgerStyle.button(cancel, false);
        JPanel inputs = new JPanel(new BorderLayout(16, 0));
        inputs.setOpaque(false);
        inputs.add(editBudgetLabel, BorderLayout.LINE_START);
        inputs.add(LedgerStyle.field("Monthly limit (" + controller.getBaseCurrency() + ")", editLimitField),
                BorderLayout.CENTER);
        JPanel editForm = new JPanel(new BorderLayout(0, 12));
        editForm.setOpaque(false);
        editForm.add(inputs, BorderLayout.NORTH);
        editForm.add(LedgerStyle.row(save, cancel), BorderLayout.CENTER);
        return editForm;
    }

    private void startEdit(BudgetRow row) {
        editing = row;
        editBudgetLabel.setText("Editing " + row.categoryName() + " · " + row.month());
        editLimitField.setText(row.limit().getAmount().toPlainString());
        history.setActionsEnabled(false);
        undo.setEnabled(false);
        formLayout.show(forms, "edit");
        editLimitField.requestFocusInWindow();
        editLimitField.selectAll();
    }

    private void saveEdit() {
        controller.editBudget(editing, editLimitField.getText());
        if (!viewModel.isError()) {
            finishEdit();
            refreshAfterChange();
        }
    }

    private void finishEdit() {
        editing = null;
        history.setActionsEnabled(true);
        undo.setEnabled(true);
        formLayout.show(forms, "set");
    }

    private void deleteBudget(BudgetRow row) {
        controller.deleteBudget(row);
        refreshAfterChange();
    }

    private void onSetBudget() {
        controller.setBudget((String) categoryBox.getSelectedItem(), monthPicker.getMonth(), limitField.getText());
        refreshAfterChange();
    }

    private void refreshAfterChange() {
        if (!viewModel.isError()) {
            String result = viewModel.getMessage();
            refresh();
            String status = viewModel.getMessage();
            viewModel.setMessage(status.isEmpty() ? result : result + "\n" + status, false);
        }
    }

    private void refreshManually() {
        try {
            reloadAction.run();
            if (!viewModel.isError()) {
                viewModel.setMessage(LedgerStyle.refreshed(viewModel.getMessage()), false);
            }
        } catch (LedgerAccessException ex) {
            viewModel.setMessage(ex.getMessage(), true);
        }
    }

    /** Re-checks the selected month when it changes or the tab opens. */
    public void refresh() {
        controller.checkBudget(monthPicker.getMonth());
    }

    /**
     * Observer callback: a transaction changed spending in {@code month}. Safe to call
     * from any thread. The status is re-checked only if that month is the one on screen.
     */
    public void onSpendingChanged(YearMonth month) {
        SwingUtilities.invokeLater(() -> {
            if (month.equals(monthPicker.getMonth())) {
                controller.checkBudget(month);
            }
        });
    }

    private void render() {
        history.setRows(viewModel.getRows());
        undo.setText(viewModel.getUndoLabel());
        undo.setVisible(!viewModel.getUndoLabel().isEmpty());
        messageArea.setForeground(viewModel.isError() ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        String prefix = viewModel.isError() ? "Error: " : "";
        messageArea.setText(viewModel.getMessage().isEmpty() ? "" : prefix + viewModel.getMessage());
    }
}
