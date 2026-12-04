package framework;

import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.*;

/** A sidebar backed by real tabs so keyboard navigation and tab accessibility remain available. */
public final class LedgerNavigation extends BasicTabbedPaneUI {
    private static final Color SIDEBAR = new Color(236, 235, 226);
    private final Insets sidebarInsets = new Insets(74, 10, 0, 10);

    public static JTabbedPane create() {
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
        tabs.setFont(tabs.getFont().deriveFont(Font.PLAIN, 14f));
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
        return Math.max(134, metrics.stringWidth(tabPane.getTitleAt(index)) + 32);
    }

    @Override
    protected int calculateTabHeight(int placement, int index, int fontHeight) {
        return Math.max(39, fontHeight + 14);
    }

    @Override
    public void paint(Graphics graphics, JComponent component) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int width = calculateTabAreaWidth(LEFT, 1, calculateMaxTabWidth(LEFT));
        g.setColor(SIDEBAR);
        g.fillRect(0, 0, width, component.getHeight());
        g.setColor(LedgerStyle.LINE);
        g.drawLine(width - 1, 0, width - 1, component.getHeight());
        g.drawLine(20, 57, width - 20, 57);
        g.setColor(LedgerStyle.INK);
        g.setFont(new Font(Font.SERIF, Font.BOLD, 23));
        g.drawString("Budgeting", 20, 41);
        super.paint(g, component);
        g.dispose();
    }

    @Override
    protected void paintTab(Graphics g, int placement, Rectangle[] rectangles, int index,
                            Rectangle icon, Rectangle text) {
        Rectangle r = rectangles[index];
        boolean active = index == tabPane.getSelectedIndex();
        if (active) {
            g.setColor(LedgerStyle.TEAL);
            g.fillRect(r.x, r.y + 2, r.width, r.height - 4);
        }
        g.setFont(active ? tabPane.getFont().deriveFont(Font.BOLD) : tabPane.getFont());
        g.setColor(active ? Color.WHITE : LedgerStyle.INK);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(tabPane.getTitleAt(index), r.x + 10,
                r.y + (r.height - metrics.getHeight()) / 2 + metrics.getAscent());
        if (active && tabPane.hasFocus()) {
            g.setColor(Color.WHITE);
            g.drawRect(r.x + 3, r.y + 5, r.width - 7, r.height - 11);
        }
    }

    @Override
    protected void paintContentBorder(Graphics g, int placement, int index) {
        // The page background meets the sidebar without a second tab-frame border.
    }
}
