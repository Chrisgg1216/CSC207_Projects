package framework;

import adapter.CategoryController;
import adapter.CategoryViewModel;
import entity.Category;
import entity.TransactionType;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

public final class CategoriesPanel extends JPanel {
    private final CategoryController controller;
    private final DefaultListModel<Category> model = new DefaultListModel<>();
    private final JList<Category> categories = new JList<>(model);
    private final JTextField name = new JTextField(18);
    private final JLabel message = new JLabel(" ");

    public CategoriesPanel(CategoryController controller, CategoryViewModel viewModel) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        LedgerStyle.page(this);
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
        categories.addListSelectionListener(event -> {
            boolean selected = !categories.isSelectionEmpty();
            rename.setEnabled(selected);
            delete.setEnabled(selected);
        });

        LedgerStyle.button(add, true);
        LedgerStyle.button(rename, false);
        LedgerStyle.button(delete, false);
        delete.setForeground(LedgerStyle.ERROR);
        JPanel form = new JPanel(new BorderLayout(0, 12));
        form.setOpaque(false);
        form.add(LedgerStyle.fields(LedgerStyle.field("Category name", name),
                LedgerStyle.field("New category type", type)), BorderLayout.NORTH);
        form.add(LedgerStyle.row(add, rename, delete), BorderLayout.CENTER);
        add(LedgerStyle.stack(LedgerStyle.title("Categories"), LedgerStyle.card(form)), BorderLayout.NORTH);
        add(LedgerStyle.listCard("Saved categories", categories), BorderLayout.CENTER);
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
        message.setForeground(state.error() ? LedgerStyle.ERROR : LedgerStyle.MUTED);
        message.setText(text.isEmpty() ? " " : (state.error() ? "Error: " : "") + text);
        if (!state.error() && !text.isEmpty()) {
            name.setText("");
        }
    }
}
