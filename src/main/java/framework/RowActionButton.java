package framework;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

final class RowActionButton extends JButton {
    static final int SIZE = 26;
    private static final Color DELETE_HOVER = new Color(250, 231, 228);

    enum Action implements Icon {
        EDIT, DELETE;

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D drawing = (Graphics2D) graphics.create();
            drawing.translate(x, y);
            drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawing.setStroke(new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            boolean hovered = ((JButton) component).getModel().isRollover();
            drawing.setColor(hovered ? this == DELETE ? LedgerStyle.ERROR : LedgerStyle.TEAL : LedgerStyle.MUTED);
            if (this == DELETE) {
                drawing.drawLine(2, 4, 14, 4);
                drawing.drawRoundRect(6, 1, 4, 3, 2, 2);
                drawing.drawPolyline(new int[]{4, 5, 11, 12}, new int[]{4, 14, 14, 4}, 4);
            } else {
                Path2D pencil = new Path2D.Double();
                pencil.moveTo(2, 14);
                pencil.lineTo(3, 10);
                pencil.lineTo(11, 2);
                pencil.quadTo(12, 1, 13, 2);
                pencil.lineTo(14, 3);
                pencil.quadTo(15, 4, 14, 5);
                pencil.lineTo(6, 13);
                pencil.closePath();
                drawing.draw(pencil);
                drawing.drawLine(9, 4, 12, 7);
                drawing.drawLine(3, 10, 6, 13);
            }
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

    RowActionButton(Action action, String tooltip, String accessibleName) {
        super(action);
        setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics graphics, JComponent component) {
                if (getModel().isRollover() || getModel().isPressed()) {
                    Graphics2D rounded = (Graphics2D) graphics.create();
                    rounded.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    rounded.setColor(action == Action.DELETE ? DELETE_HOVER : LedgerStyle.SELECTION);
                    rounded.fillRoundRect(0, 0, component.getWidth(), component.getHeight(), 8, 8);
                    rounded.dispose();
                }
                super.paint(graphics, component);
            }
        });
        setPreferredSize(new Dimension(SIZE, SIZE));
        setBorder(BorderFactory.createEmptyBorder());
        setContentAreaFilled(false);
        setRolloverEnabled(true);
        setFocusable(false);
        setVisible(false);
        setToolTipText(tooltip);
        getAccessibleContext().setAccessibleName(accessibleName);
    }
}
