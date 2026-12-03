package framework;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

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

    static JScrollPane listScroll(JList<?> list) {
        JScrollPane scroll = new JScrollPane(list);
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
