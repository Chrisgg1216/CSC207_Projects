package framework;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.function.IntPredicate;

/** Shared layout, type and colors for the four ledger screens. */
final class LedgerStyle {
    static final Color CANVAS = new Color(248, 248, 243);
    static final Color INK = new Color(30, 48, 43);
    static final Color MUTED = new Color(79, 98, 88);
    static final Color FOREST = new Color(23, 62, 52);
    static final Color TEAL = new Color(26, 103, 80);
    static final Color LINE = new Color(210, 221, 212);
    static final Color ERROR = new Color(153, 54, 39);
    private static final Color STRIPE = new Color(247, 250, 246);
    private static final Color ROW_HOVER = new Color(233, 244, 236);
    private static final Color SELECTION = new Color(213, 235, 222);
    private static final DateTimeFormatter REFRESH_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private LedgerStyle() { }

    static String refreshed(String detail) {
        String time = "Refreshed at " + LocalTime.now().format(REFRESH_TIME) + ".";
        return detail.isBlank() ? time : time + " " + detail;
    }

    static void page(JPanel panel) {
        panel.setBackground(CANVAS);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));
    }

    static JPanel stack(JComponent... items) {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        for (JComponent item : items) {
            item.setAlignmentX(Component.LEFT_ALIGNMENT);
            panel.add(item);
        }
        return panel;
    }

    static JPanel row(JComponent... items) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        panel.setOpaque(false);
        for (JComponent item : items) {
            panel.add(item);
        }
        return panel;
    }

    static JPanel fields(JPanel... fields) {
        JPanel panel = new JPanel(new GridLayout(1, fields.length, 12, 0));
        panel.setOpaque(false);
        for (JPanel field : fields) {
            panel.add(field);
        }
        return panel;
    }

    static JPanel field(String caption, JComponent input) {
        JPanel panel = new JPanel(new BorderLayout(0, 5));
        panel.setOpaque(false);
        JLabel label = label(caption, 13, MUTED);
        label.setLabelFor(input);
        panel.add(label, BorderLayout.NORTH);
        panel.add(input, BorderLayout.CENTER);
        return panel;
    }

    static JLabel label(String caption, int size, Color color) {
        JLabel label = new JLabel(caption);
        label.setFont(label.getFont().deriveFont(Font.BOLD, (float) size));
        label.setForeground(color);
        return label;
    }

    static JLabel title(String caption) {
        JLabel title = new JLabel(caption);
        title.setFont(new Font(Font.SERIF, Font.PLAIN, 34));
        title.setForeground(INK);
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
        return title;
    }

    static JPanel card(JComponent body) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(13, 15, 13, 15)));
        panel.add(body);
        return panel;
    }

    static JScrollPane listScroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    static JPanel listCard(String caption, JList<?> list) {
        return listCard(caption, listScroll(list));
    }

    static JPanel listCard(String caption, JComponent rows) {
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        content.add(label(caption, 15, INK), BorderLayout.NORTH);
        content.add(rows, BorderLayout.CENTER);
        JPanel card = card(content);
        card.setMinimumSize(new Dimension(130, 80));
        return card;
    }

    static void button(JButton button, boolean primary) {
        button.setUI(new BasicButtonUI() {
            @Override
            protected void paintFocus(Graphics g, AbstractButton b, Rectangle view, Rectangle text, Rectangle icon) {
                g.setColor(primary ? Color.WHITE : TEAL);
                g.drawRect(3, 3, b.getWidth() - 7, b.getHeight() - 7);
            }

            @Override
            protected void paintButtonPressed(Graphics g, AbstractButton b) {
                g.setColor(primary ? FOREST : SELECTION);
                g.fillRect(1, 1, b.getWidth() - 2, b.getHeight() - 2);
            }
        });
        button.setOpaque(true);
        button.setRolloverEnabled(false);
        button.setBackground(primary ? TEAL : Color.WHITE);
        button.setForeground(primary ? Color.WHITE : INK);
        button.setFont(button.getFont().deriveFont(Font.BOLD, 13f));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? TEAL : LINE),
                BorderFactory.createEmptyBorder(7, 12, 7, 12)));
    }

    static void table(JTable table, IntPredicate hovered) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(34);
        table.setFont(table.getFont().deriveFont(Font.PLAIN));
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setBackground(Color.WHITE);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setResizingAllowed(false);
        table.getTableHeader().setDefaultRenderer(new TableRenderer(true, hovered));
        table.setDefaultRenderer(Object.class, new TableRenderer(false, hovered));
    }

    static Color tableRowColor(boolean selected, boolean hovered, int row) {
        if (selected) {
            return SELECTION;
        }
        return hovered ? ROW_HOVER : row % 2 == 0 ? Color.WHITE : STRIPE;
    }

    private static final class TableRenderer extends DefaultTableCellRenderer {
        private final boolean header;
        private final IntPredicate hovered;

        TableRenderer(boolean header, IntPredicate hovered) {
            this.header = header;
            this.hovered = hovered;
            setHorizontalAlignment(SwingConstants.LEFT);
            putClientProperty("html.disable", true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            setForeground(header ? MUTED : INK);
            setBackground(header ? CANVAS : tableRowColor(selected, hovered.test(row), row));
            if (header) {
                setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD));
            }
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, header ? 1 : 0, 0, LINE),
                    BorderFactory.createEmptyBorder(header ? 7 : 0, 8, header ? 7 : 0, 8)));
            return this;
        }
    }

    static class RowRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                     boolean selected, boolean focused) {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            setForeground(INK);
            Color background = index % 2 == 0 ? Color.WHITE : STRIPE;
            setBackground(selected ? SELECTION : background);
            Border outline = BorderFactory.createLineBorder(focused ? TEAL : getBackground());
            setBorder(BorderFactory.createCompoundBorder(outline, BorderFactory.createEmptyBorder(8, 8, 8, 8)));
            return this;
        }
    }
}
