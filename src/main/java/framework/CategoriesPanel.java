package framework;

import adapter.CategoryController;
import adapter.CategoryViewModel;
import entity.Category;
import entity.TransactionType;
import usecase.port.LedgerAccessException;

import javax.swing.JButton;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;

public final class CategoriesPanel extends JPanel {
    private final CategoryController controller;
    private final DefaultListModel<Category> model = new DefaultListModel<>();
    private final JList<Category> categories = new JList<>(model);
    private final JTextField name = new JTextField(18);
    private final JLabel message = new JLabel(" ");

    public CategoriesPanel(CategoryController controller, CategoryViewModel viewModel) {
        this(controller, viewModel, () -> { });
    }

    public CategoriesPanel(CategoryController controller, CategoryViewModel viewModel, Runnable reloadLedger) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        LedgerStyle.page(this);
        name.getAccessibleContext().setAccessibleName("Category name");
        message.getAccessibleContext().setAccessibleName("Category status");
        categories.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        categories.getAccessibleContext().setAccessibleName("Categories");
        var renderer = new LedgerStyle.RowRenderer();
        categories.setCellRenderer((list, category, index, selected, focused) ->
                renderer.getListCellRendererComponent(list,
                        category.getName() + (category.getType() == TransactionType.INCOME ? " (Income)" : " (Spending)"),
                        index, selected, focused));

        JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());
        type.setSelectedItem(TransactionType.SPENDING);
        type.getAccessibleContext().setAccessibleName("New category type");
        JButton add = new JButton("Add category");
        JButton rename = new JButton("Rename selected");
        JButton delete = new JButton("Delete selected");
        JButton refresh = new JButton("Refresh categories");
        refresh.addActionListener(event -> {
            try {
                reloadLedger.run();
                controller.refresh();
                showStatus(LedgerStyle.refreshed(""), false);
            } catch (LedgerAccessException ex) {
                showStatus(ex.getMessage(), true);
            }
        });
        add.addActionListener(event -> controller.add(name.getText(), (TransactionType) type.getSelectedItem()));
        rename.addActionListener(event -> {
            Category selected = categories.getSelectedValue();
            if (selected != null) {
                controller.rename(selected.getName(), name.getText());
            }
        });
        delete.addActionListener(event -> {
            Category selected = categories.getSelectedValue();
            if (selected != null && JOptionPane.showConfirmDialog(this,
                    "Delete category \"" + selected + "\"?", "Delete category",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                controller.delete(selected.getName());
            }
        });
        rename.setEnabled(false);
        delete.setEnabled(false);
        rename.setToolTipText("Enter the new category name above, then rename the selected category.");
        delete.setToolTipText("Delete the selected category if it has no transactions or budgets.");
        categories.addListSelectionListener(event -> {
            boolean selected = !categories.isSelectionEmpty();
            rename.setEnabled(selected);
            delete.setEnabled(selected);
        });

        LedgerStyle.button(add, true);
        LedgerStyle.button(rename, false);
        LedgerStyle.button(delete, false);
        LedgerStyle.button(refresh, false);
        delete.setForeground(LedgerStyle.ERROR);
        JPanel addAction = new JPanel(new BorderLayout());
        addAction.setOpaque(false);
        addAction.add(add, BorderLayout.SOUTH);
        JPanel form = new JPanel(new BorderLayout(12, 0));
        form.setOpaque(false);
        form.add(LedgerStyle.fields(LedgerStyle.field("Category name", name),
                LedgerStyle.field("New category type", type)), BorderLayout.CENTER);
        form.add(addAction, BorderLayout.LINE_END);
        add(LedgerStyle.stack(LedgerStyle.title("Categories"), form), BorderLayout.NORTH);
        add(LedgerStyle.listSection("Saved categories", categories, rename, delete, refresh), BorderLayout.CENTER);
        add(message, BorderLayout.SOUTH);
        viewModel.addStateListener(event -> render(viewModel.getState()));
        controller.refresh();
    }

    public void refresh() {
        controller.refresh();
    }

    private void render(CategoryViewModel.State state) {
        Category selected = categories.getSelectedValue();
        model.clear();
        state.categories().forEach(model::addElement);
        categories.setSelectedValue(selected, true);
        String text = state.message();
        showStatus(text, state.error());
        if (!state.error() && !text.isEmpty()) {
            name.setText("");
        }
    }

    private void showStatus(String text, boolean error) {
        message.setForeground(error ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        message.setText(text.isEmpty() ? " " : (error ? "Error: " : "") + text);
    }
}
