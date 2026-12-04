package framework;

import adapter.BudgetRow;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLayeredPane;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/** Pins the edit and delete buttons to the right edge of the hovered budget. */
final class BudgetHistory extends JLayeredPane {
    private static final int BUTTON_SIZE = RowActionButton.SIZE;
    private static final int RIGHT_PADDING = 6;
    private static final Color WARNING = new Color(126, 77, 16);

    private final DefaultListModel<BudgetRow> model = new DefaultListModel<>();
    private final JList<BudgetRow> list = new JList<>(model);
    private final JScrollPane scroll = LedgerStyle.listScroll(list);
    private final JButton edit = new RowActionButton(RowActionButton.Action.EDIT, "Edit budget (F2)", "Edit hovered budget");
    private final JButton delete = new RowActionButton(RowActionButton.Action.DELETE, "Delete budget", "Delete hovered budget");
    private List<BudgetRow> rows = List.of();
    private Point pointer;
    private int hoveredRow = -1;
    private boolean actionsEnabled = true;

    BudgetHistory(Consumer<BudgetRow> editBudget, Consumer<BudgetRow> deleteBudget) {
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(34);
        list.getAccessibleContext().setAccessibleName("Budget status for each category");
        list.getAccessibleContext().setAccessibleDescription("Select a budget. Press F2 to edit or Delete to remove.");
        list.setCellRenderer(new LedgerStyle.RowRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                putClientProperty("html.disable", true);
                setBackground(LedgerStyle.tableRowColor(selected, hoveredRow == index, index));
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(focused ? LedgerStyle.TEAL : getBackground()),
                        BorderFactory.createEmptyBorder(0, 8, 0, BUTTON_SIZE * 2 + RIGHT_PADDING)));
                BudgetRow row = (BudgetRow) value;
                if (row != null) {
                    setForeground(switch (row.status()) {
                        case OVER -> LedgerStyle.ERROR;
                        case WARNING -> WARNING;
                        default -> LedgerStyle.INK;
                    });
                }
                return this;
            }
        });

        add(scroll, DEFAULT_LAYER);
        add(edit, PALETTE_LAYER);
        add(delete, PALETTE_LAYER);
        edit.addActionListener(event -> activate(hoveredRow, editBudget));
        delete.addActionListener(event -> activate(hoveredRow, deleteBudget));

        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                followPointer(event);
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                followPointer(event);
            }

            @Override
            public void mouseExited(MouseEvent event) {
                followPointer(event);
            }
        };
        for (Component component : List.of(list, edit, delete)) {
            component.addMouseListener(hover);
            component.addMouseMotionListener(hover);
        }
        scroll.getViewport().addChangeListener(event -> positionActions());

        bind(KeyEvent.VK_F2, "editBudget", editBudget);
        bind(KeyEvent.VK_DELETE, "deleteBudget", deleteBudget);
        bind(KeyEvent.VK_BACK_SPACE, "deleteBudget", deleteBudget);
    }

    @Override
    public Dimension getPreferredSize() {
        return scroll.getPreferredSize();
    }

    @Override
    public void doLayout() {
        scroll.setBounds(0, 0, getWidth(), getHeight());
        scroll.doLayout();
        positionActions();
    }

    void setRows(List<BudgetRow> updated) {
        if (rows.equals(updated)) {
            return;
        }
        rows = updated;
        pointer = null;
        model.clear();
        model.addAll(updated);
        positionActions();
    }

    void setActionsEnabled(boolean enabled) {
        actionsEnabled = enabled;
        positionActions();
    }

    private void bind(int key, String name, Consumer<BudgetRow> action) {
        list.getInputMap().put(KeyStroke.getKeyStroke(key, 0), name);
        list.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                activate(list.getSelectedIndex(), action);
            }
        });
    }

    private void activate(int index, Consumer<BudgetRow> action) {
        if (actionsEnabled && index >= 0 && index < rows.size()) {
            action.accept(rows.get(index));
        }
    }

    private void followPointer(MouseEvent event) {
        pointer = SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), this);
        positionActions();
    }

    private void positionActions() {
        Rectangle viewport = scroll.getViewport().getBounds();
        if (actionsEnabled && pointer != null && viewport.contains(pointer)) {
            Point local = SwingUtilities.convertPoint(this, pointer, list);
            int index = list.locationToIndex(local);
            Rectangle cell = list.getCellBounds(index, index);
            if (cell != null && cell.contains(local)) {
                Rectangle row = SwingUtilities.convertRectangle(list, cell, this);
                int x = viewport.x + viewport.width - RIGHT_PADDING - BUTTON_SIZE;
                int y = row.y + (row.height - BUTTON_SIZE) / 2;
                if (y >= viewport.y && y + BUTTON_SIZE <= viewport.y + viewport.height) {
                    delete.setBounds(x, y, BUTTON_SIZE, BUTTON_SIZE);
                    edit.setBounds(x - BUTTON_SIZE, y, BUTTON_SIZE, BUTTON_SIZE);
                    setHoveredRow(index);
                    return;
                }
            }
        }
        setHoveredRow(-1);
    }

    private void setHoveredRow(int index) {
        if (hoveredRow != index) {
            hoveredRow = index;
            list.repaint();
        }
        edit.setVisible(index >= 0);
        delete.setVisible(index >= 0);
    }
}
