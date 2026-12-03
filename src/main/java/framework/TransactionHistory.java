package framework;

import adapter.TransactionViewModel.Row;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLayeredPane;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/** Positions a real Delete button over the right edge of the hovered transaction. */
final class TransactionHistory extends JLayeredPane {
    private final JList<Row> list;
    private final JScrollPane scroll;
    private final JButton delete = new JButton("Delete");
    private Point pointer;
    private Row hoveredRow;

    TransactionHistory(JList<Row> list, Consumer<String> deleteTransaction) {
        this.list = list;
        scroll = LedgerStyle.listScroll(list);
        add(scroll, DEFAULT_LAYER);
        add(delete, PALETTE_LAYER);

        LedgerStyle.button(delete, false);
        delete.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LedgerStyle.LINE),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));
        delete.setForeground(LedgerStyle.ERROR);
        delete.setFocusable(false);
        delete.setVisible(false);
        delete.getAccessibleContext().setAccessibleName("Delete hovered transaction");
        delete.addActionListener(event -> deleteRow(hoveredRow, deleteTransaction));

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
        list.addMouseListener(hover);
        list.addMouseMotionListener(hover);
        delete.addMouseListener(hover);
        delete.addMouseMotionListener(hover);
        scroll.getViewport().addChangeListener(event -> positionDelete());

        list.getAccessibleContext().setAccessibleDescription("Select a transaction and press Delete to remove it.");
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteTransaction");
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "deleteTransaction");
        list.getActionMap().put("deleteTransaction", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                deleteRow(list.getSelectedValue(), deleteTransaction);
            }
        });
    }

    @Override
    public Dimension getPreferredSize() {
        return scroll.getPreferredSize();
    }

    @Override
    public void doLayout() {
        scroll.setBounds(0, 0, getWidth(), getHeight());
        scroll.doLayout();
        positionDelete();
    }

    void setDeletionEnabled(boolean enabled) {
        delete.setEnabled(enabled);
        if (!enabled) {
            hideDelete();
        }
    }

    void hideDelete() {
        pointer = null;
        hoveredRow = null;
        delete.setVisible(false);
    }

    private void followPointer(MouseEvent event) {
        pointer = SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), this);
        positionDelete();
    }

    private void positionDelete() {
        if (pointer == null || !delete.isEnabled()) {
            return;
        }
        Point listPoint = SwingUtilities.convertPoint(this, pointer, list);
        Rectangle visibleRows = scroll.getViewport().getViewRect();
        int index = list.locationToIndex(listPoint);
        Rectangle row = index < 0 ? null : list.getCellBounds(index, index);
        if (row == null || !row.contains(listPoint) || !visibleRows.contains(listPoint)
                || list.getModel().getElementAt(index).id().isEmpty()) {
            hideDelete();
            return;
        }

        hoveredRow = list.getModel().getElementAt(index);
        Dimension size = delete.getPreferredSize();
        int buttonX = visibleRows.x + visibleRows.width - size.width - 8;
        int buttonY = row.y + (row.height - size.height) / 2;
        if (!visibleRows.contains(new Rectangle(buttonX, buttonY, size.width, size.height))) {
            hideDelete();
            return;
        }
        Point position = SwingUtilities.convertPoint(list, buttonX, buttonY, this);
        delete.setBounds(position.x, position.y, size.width, size.height);
        delete.setVisible(true);
    }

    private void deleteRow(Row row, Consumer<String> deleteTransaction) {
        if (delete.isEnabled() && row != null && !row.id().isEmpty()) {
            deleteTransaction.accept(row.id());
        }
    }
}
