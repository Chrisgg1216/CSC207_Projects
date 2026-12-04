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
    static final Color CANVAS = new Color(252, 251, 247);
    static final Color INK = new Color(39, 42, 38);
    static final Color MUTED = new Color(88, 93, 87);
    static final Color TEAL = new Color(38, 87, 74);
    static final Color LINE = new Color(208, 208, 196);
    static final Color ERROR = new Color(151, 53, 41);
    private static final Color CONTROL_EDGE = new Color(141, 145, 134);
    private static final Color PRESSED = new Color(25, 63, 53);
    private static final Color HOVER = new Color(237, 240, 232);
    private static final Color STRIPE = new Color(247, 247, 241);
    static final Color SELECTION = new Color(222, 234, 225);
    private static final DateTimeFormatter REFRESH_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private LedgerStyle() { }

    static String refreshed(String detail) {
        String time = "Refreshed at " + LocalTime.now().format(REFRESH_TIME) + ".";
        return detail.isBlank() ? time : time + " " + detail;
    }

    static void page(JPanel panel) {
        panel.setBackground(CANVAS);
        panel.setBorder(BorderFactory.createEmptyBorder(20, 24, 12, 24));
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
        Box buttons = Box.createHorizontalBox();
        for (JComponent item : items) {
            if (buttons.getComponentCount() > 0) {
                buttons.add(Box.createHorizontalStrut(8));
            }
            buttons.add(item);
        }
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(buttons, BorderLayout.LINE_START);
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
        JLabel label = label(caption, 12, MUTED);
        label.setFont(label.getFont().deriveFont(Font.PLAIN));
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
        title.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        title.setForeground(INK);
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
        return title;
    }

    static JScrollPane listScroll(JComponent view) {
        view.setBackground(CANVAS);
        view.setForeground(INK);
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(CANVAS);
        return scroll;
    }

    static JPanel listSection(String caption, JComponent view, JButton... actions) {
        return section(caption, view, listScroll(view), actions);
    }

    static JPanel section(String caption, JComponent labelTarget, JComponent body, JButton... actions) {
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                BorderFactory.createEmptyBorder(0, 0, 6, 0)));
        JLabel title = label(caption, 15, INK);
        title.setLabelFor(labelTarget);
        header.add(title, BorderLayout.CENTER);
        if (actions.length > 0) {
            header.add(row(actions), BorderLayout.LINE_END);
        }
        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(false);
        content.add(header, BorderLayout.NORTH);
        content.add(body, BorderLayout.CENTER);
        content.setMinimumSize(new Dimension(130, 80));
        return content;
    }

    static void button(JButton button, boolean primary) {
        button.setUI(new BasicButtonUI() {
            @Override
            public void update(Graphics g, JComponent component) {
                AbstractButton b = (AbstractButton) component;
                Color fill = b.getBackground();
                if (!b.isEnabled()) {
                    fill = CANVAS;
                } else if (b.getModel().isRollover()) {
                    fill = primary ? PRESSED : HOVER;
                }
                g.setColor(fill);
                g.fillRect(0, 0, b.getWidth(), b.getHeight());
                paint(g, component);
            }

            @Override
            protected void paintFocus(Graphics g, AbstractButton b, Rectangle view, Rectangle text, Rectangle icon) {
                g.setColor(primary ? Color.WHITE : TEAL);
                g.drawRect(3, 3, b.getWidth() - 7, b.getHeight() - 7);
            }

            @Override
            protected void paintButtonPressed(Graphics g, AbstractButton b) {
                g.setColor(primary ? PRESSED : SELECTION);
                g.fillRect(1, 1, b.getWidth() - 2, b.getHeight() - 2);
            }
        });
        button.setOpaque(true);
        button.setRolloverEnabled(true);
        button.setBackground(primary ? TEAL : CANVAS);
        button.setForeground(primary ? Color.WHITE : INK);
        button.setFont(button.getFont().deriveFont(primary ? Font.BOLD : Font.PLAIN, 13f));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? TEAL : CONTROL_EDGE),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
    }

    static void pickerButton(JButton button) {
        button(button, false);
        Dimension size = new Dimension(28, 26);
        button.setPreferredSize(size);
        button.setBorder(BorderFactory.createLineBorder(CONTROL_EDGE));
    }

    static void table(JTable table, IntPredicate hovered) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(34);
        table.setFont(table.getFont().deriveFont(Font.PLAIN));
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setBackground(CANVAS);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setResizingAllowed(false);
        table.getTableHeader().setDefaultRenderer(new TableRenderer(true, hovered));
        table.setDefaultRenderer(Object.class, new TableRenderer(false, hovered));
    }

    static Color tableRowColor(boolean selected, boolean hovered, int row) {
        if (selected) {
            return SELECTION;
        }
        return hovered ? HOVER : row % 2 == 0 ? CANVAS : STRIPE;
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
        RowRenderer() {
            putClientProperty("html.disable", true);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                     boolean selected, boolean focused) {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            setForeground(INK);
            setBackground(selected ? SELECTION : CANVAS);
            Border outline = focused ? BorderFactory.createLineBorder(TEAL)
                    : BorderFactory.createMatteBorder(0, 0, 1, 0, LINE);
            setBorder(BorderFactory.createCompoundBorder(outline, BorderFactory.createEmptyBorder(7, 6, 7, 6)));
            return this;
        }
    }
}
