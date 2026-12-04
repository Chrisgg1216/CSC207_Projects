package framework;

import adapter.TransactionRow;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneLayout;
import javax.swing.SwingUtilities;
import javax.swing.event.ListSelectionListener;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.function.Consumer;

/** Keeps the row action visible beside its transaction when the table scrolls. */
final class TransactionHistory extends JLayeredPane {
    private static final int ACTION_WIDTH = 38;
    private static final int BUTTON_SIZE = 26;
    private static final Color DELETE_HOVER = new Color(250, 231, 228);
    private final TransactionHistoryTable table = new TransactionHistoryTable(true);
    private final JLabel empty = new JLabel("No transactions yet. Add your first income or spending record.");
    private final JScrollPane scroll;
    private final JButton delete = new JButton(new TrashIcon());
    private final JComponent actions = new ActionColumn();
    private Point pointer;
    private int hoveredRow = -1;

    TransactionHistory(Consumer<String> deleteTransaction) {
        scroll = LedgerStyle.listScroll(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.setLayout(new RightActionLayout());
        scroll.setRowHeaderView(actions);
        scroll.getRowHeader().setBackground(Color.WHITE);
        JPanel actionHeader = new JPanel();
        actionHeader.setBackground(LedgerStyle.CANVAS);
        actionHeader.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LedgerStyle.LINE));
        scroll.setCorner(JScrollPane.UPPER_LEFT_CORNER, actionHeader);
        add(scroll, DEFAULT_LAYER);
        empty.setForeground(LedgerStyle.MUTED);
        add(empty, PALETTE_LAYER);
        add(delete, PALETTE_LAYER);

        delete.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics graphics, JComponent component) {
                if (delete.getModel().isRollover() || delete.getModel().isPressed()) {
                    Graphics2D rounded = (Graphics2D) graphics.create();
                    rounded.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    rounded.setColor(DELETE_HOVER);
                    rounded.fillRoundRect(0, 0, component.getWidth(), component.getHeight(), 8, 8);
                    rounded.dispose();
                }
                super.paint(graphics, component);
            }
        });
        delete.setPreferredSize(new Dimension(BUTTON_SIZE, BUTTON_SIZE));
        delete.setBorder(BorderFactory.createEmptyBorder());
        delete.setContentAreaFilled(false);
        delete.setRolloverEnabled(true);
        delete.setFocusable(false);
        delete.setVisible(false);
        delete.setToolTipText("Delete transaction");
        delete.getAccessibleContext().setAccessibleName("Delete hovered transaction");
        delete.addActionListener(event -> deleteRow(table.rowAt(hoveredRow), deleteTransaction));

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
        table.addMouseListener(hover);
        table.addMouseMotionListener(hover);
        delete.addMouseListener(hover);
        delete.addMouseMotionListener(hover);
        actions.addMouseListener(hover);
        actions.addMouseMotionListener(hover);
        scroll.getViewport().addChangeListener(event -> positionDelete());
        table.getSelectionModel().addListSelectionListener(event -> actions.repaint());

        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteTransaction");
        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "deleteTransaction");
        table.getActionMap().put("deleteTransaction", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                deleteRow(selectedRow(), deleteTransaction);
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
        Rectangle viewport = scroll.getViewport().getBounds();
        empty.setBounds(viewport.x + 8, viewport.y, Math.max(0, viewport.width - 16), table.getRowHeight());
        positionDelete();
    }

    TransactionRow selectedRow() {
        return table.rowAt(table.getSelectedRow());
    }

    void addSelectionListener(ListSelectionListener listener) {
        table.getSelectionModel().addListSelectionListener(listener);
    }

    void setRows(List<TransactionRow> rows) {
        TransactionRow selected = selectedRow();
        hideDelete();
        table.setRows(rows);
        actions.revalidate();
        actions.repaint();
        empty.setVisible(rows.isEmpty());
        if (selected != null) {
            for (int index = 0; index < rows.size(); index++) {
                if (rows.get(index).id().equals(selected.id())) {
                    table.setRowSelectionInterval(index, index);
                    break;
                }
            }
        }
    }

    void setDeletionEnabled(boolean enabled) {
        delete.setEnabled(enabled);
        if (!enabled) {
            hideDelete();
        }
    }

    private void hideDelete() {
        pointer = null;
        setHoveredRow(-1);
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
        Point tablePoint = SwingUtilities.convertPoint(this, pointer, table);
        Rectangle visibleRows = SwingUtilities.convertRectangle(table, scroll.getViewport().getViewRect(), this);
        Rectangle actionArea = scroll.getRowHeader().getBounds();
        Rectangle hoverArea = visibleRows.union(actionArea);
        int index = table.rowAtPoint(tablePoint);
        if (index < 0 || !hoverArea.contains(pointer)) {
            hideDelete();
            return;
        }

        setHoveredRow(index);
        Rectangle row = SwingUtilities.convertRectangle(table, table.getCellRect(index, 0, true), this);
        Dimension size = delete.getPreferredSize();
        int buttonX = actionArea.x + (actionArea.width - size.width) / 2;
        int buttonY = row.y + (row.height - size.height) / 2;
        if (buttonY < visibleRows.y || buttonY + size.height > visibleRows.y + visibleRows.height) {
            hideDelete();
            return;
        }
        delete.setBounds(buttonX, buttonY, size.width, size.height);
        delete.setVisible(true);
    }

    private void setHoveredRow(int index) {
        if (hoveredRow != index) {
            hoveredRow = index;
            table.setHoveredRow(index);
            actions.repaint();
        }
    }

    private void deleteRow(TransactionRow row, Consumer<String> deleteTransaction) {
        if (delete.isEnabled() && row != null) {
            deleteTransaction.accept(row.id());
        }
    }

    private final class ActionColumn extends JComponent {
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(ACTION_WIDTH, table.getRowHeight() * table.getRowCount());
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Rectangle clip = graphics.getClipBounds();
            int height = table.getRowHeight();
            int first = Math.max(0, clip.y / height);
            int end = Math.min(table.getRowCount(), (clip.y + clip.height + height - 1) / height);
            for (int index = first; index < end; index++) {
                graphics.setColor(LedgerStyle.tableRowColor(table.isRowSelected(index), index == hoveredRow, index));
                graphics.fillRect(0, index * height, getWidth(), height);
            }
        }
    }

    /** Moves the synchronized row header to the right while keeping the scrollbar at the outer edge. */
    private static final class RightActionLayout extends ScrollPaneLayout {
        @Override
        public void layoutContainer(Container parent) {
            super.layoutContainer(parent);
            int width = rowHead.getWidth();
            viewport.setLocation(viewport.getX() - width, viewport.getY());
            colHead.setLocation(colHead.getX() - width, colHead.getY());
            hsb.setLocation(hsb.getX() - width, hsb.getY());
            int actionX = viewport.getX() + viewport.getWidth();
            rowHead.setLocation(actionX, rowHead.getY());
            upperLeft.setLocation(actionX, upperLeft.getY());
        }
    }

    private static final class TrashIcon implements Icon {
        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D drawing = (Graphics2D) graphics.create();
            drawing.translate(x, y);
            drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawing.setStroke(new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            JButton button = (JButton) component;
            drawing.setColor(button.getModel().isRollover() ? LedgerStyle.ERROR : LedgerStyle.MUTED);
            drawing.drawLine(2, 4, 14, 4);
            drawing.drawRoundRect(6, 1, 4, 3, 2, 2);
            Path2D bin = new Path2D.Double();
            bin.moveTo(4, 4);
            bin.lineTo(5, 14);
            bin.lineTo(11, 14);
            bin.lineTo(12, 4);
            drawing.draw(bin);
            drawing.dispose();
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }
}
