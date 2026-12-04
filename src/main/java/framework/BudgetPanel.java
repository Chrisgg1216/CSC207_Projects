package framework;

import adapter.BudgetController;
import adapter.BudgetViewModel;
import usecase.port.LedgerAccessException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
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
    private final DefaultListModel<String> statusModel = new DefaultListModel<>();
    private final JList<String> statusList = new JList<>(statusModel);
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
        limitField.setHorizontalAlignment(JTextField.TRAILING);

        JButton setButton = new JButton("Set budget");
        setButton.addActionListener(e -> onSetBudget());
        JButton refreshButton = new JButton("Refresh status");
        refreshButton.addActionListener(e -> refreshManually());

        LedgerStyle.button(setButton, true);
        LedgerStyle.button(refreshButton, false);
        JPanel save = new JPanel(new BorderLayout());
        save.setOpaque(false);
        save.add(setButton, BorderLayout.SOUTH);
        JPanel entry = new JPanel(new BorderLayout(12, 0));
        entry.setOpaque(false);
        entry.add(LedgerStyle.fields(LedgerStyle.field("Category", categoryBox),
                LedgerStyle.field("Monthly limit (" + controller.getBaseCurrency() + ")", limitField)),
                BorderLayout.CENTER);
        entry.add(save, BorderLayout.LINE_END);
        JPanel form = new JPanel(new BorderLayout(0, 12));
        form.setOpaque(false);
        form.add(LedgerStyle.field("Month", monthPicker), BorderLayout.NORTH);
        form.add(entry, BorderLayout.CENTER);
        JPanel top = LedgerStyle.stack(LedgerStyle.title("Monthly budgets"), form);

        statusList.getAccessibleContext().setAccessibleName("Budget status for each category");
        statusList.setCellRenderer(new LedgerStyle.RowRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                String text = getText();
                if (text.startsWith("✖ [OVER]")) {
                    setForeground(LedgerStyle.ERROR);
                } else if (text.startsWith("⚠ [WARNING]")) {
                    setForeground(new java.awt.Color(126, 77, 16));
                }
                return this;
            }
        });
        messageArea.setEditable(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setOpaque(false);
        messageArea.getAccessibleContext().setAccessibleName("Message");

        add(top, BorderLayout.NORTH);
        add(LedgerStyle.listSection("Budget status by category", statusList, refreshButton), BorderLayout.CENTER);
        add(messageArea, BorderLayout.SOUTH);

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

    private void onSetBudget() {
        YearMonth month = monthPicker.getMonth();
        controller.setBudget((String) categoryBox.getSelectedItem(), month, limitField.getText());
        if (!viewModel.isError()) {
            controller.checkBudget(month);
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
        statusModel.clear();
        for (String line : viewModel.getLines()) {
            statusModel.addElement(line);
        }
        messageArea.setForeground(viewModel.isError() ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        String prefix = viewModel.isError() ? "Error: " : "";
        messageArea.setText(viewModel.getMessage().isEmpty() ? "" : prefix + viewModel.getMessage());
    }
}
