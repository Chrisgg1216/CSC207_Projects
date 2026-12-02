package framework;

import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.*;

/** A sidebar backed by real tabs so keyboard navigation and tab accessibility remain available. */
public final class LedgerNavigation extends BasicTabbedPaneUI {
    private static final Color SELECTED = new Color(48, 92, 75);
    private static final Color MINT = new Color(179, 221, 183);
    private final Insets sidebarInsets = new Insets(79, 9, 0, 9);

    public static JTabbedPane create() {
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
        tabs.setFont(tabs.getFont().deriveFont(Font.BOLD, 14f));
        tabs.setBackground(LedgerStyle.CANVAS);
        tabs.setUI(new LedgerNavigation());
        return tabs;
    }

    @Override
    protected void installDefaults() {
        super.installDefaults();
        selectedTabPadInsets = new Insets(0, 0, 0, 0);
        contentBorderInsets = new Insets(0, 0, 0, 0);
    }

    @Override
    protected Insets getTabAreaInsets(int placement) {
        // BasicTabbedPaneUI rotates its default insets for LEFT tabs. Our header stays at the top.
        return placement == LEFT ? sidebarInsets : super.getTabAreaInsets(placement);
    }

    @Override
    protected int calculateTabWidth(int placement, int index, FontMetrics metrics) {
        return Math.max(148, metrics.stringWidth(tabPane.getTitleAt(index)) + 38);
    }

    @Override
    protected int calculateTabHeight(int placement, int index, int fontHeight) {
        return Math.max(43, fontHeight + 16);
    }

    @Override
    public void paint(Graphics graphics, JComponent component) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int width = calculateTabAreaWidth(LEFT, 1, calculateMaxTabWidth(LEFT));
        g.setColor(LedgerStyle.FOREST);
        g.fillRect(0, 0, width, component.getHeight());
        g.setColor(MINT);
        g.fillRoundRect(18, 26, 22, 24, 5, 5);
        g.setColor(LedgerStyle.FOREST);
        g.drawLine(24, 34, 34, 34);
        g.drawLine(24, 39, 31, 39);
        g.setColor(Color.WHITE);
        g.setFont(tabPane.getFont().deriveFont(Font.BOLD, 18f));
        g.drawString("Budgeting", 48, 45);
        super.paint(g, component);
        g.dispose();
    }

    @Override
    protected void paintTab(Graphics g, int placement, Rectangle[] rectangles, int index,
                            Rectangle icon, Rectangle text) {
        Rectangle r = rectangles[index];
        boolean active = index == tabPane.getSelectedIndex();
        if (active) {
            g.setColor(SELECTED);
            g.fillRoundRect(r.x, r.y + 2, r.width, r.height - 4, 10, 10);
            g.setColor(MINT);
            g.fillRoundRect(r.x + 1, r.y + 12, 3, r.height - 24, 3, 3);
        }
        g.setFont(tabPane.getFont());
        g.setColor(active ? Color.WHITE : new Color(212, 228, 216));
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(tabPane.getTitleAt(index), r.x + 17,
                r.y + (r.height - metrics.getHeight()) / 2 + metrics.getAscent());
        if (active && tabPane.hasFocus()) {
            g.setColor(MINT);
            g.drawRoundRect(r.x + 3, r.y + 4, r.width - 7, r.height - 9, 8, 8);
        }
    }

    @Override
    protected void paintContentBorder(Graphics g, int placement, int index) {
        // The page background meets the sidebar without a second tab-frame border.
    }
}
