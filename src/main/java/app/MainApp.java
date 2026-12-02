package app;

import usecase.port.LedgerAccessException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * Entry point: the main window with one tab per feature.
 * Run with: app.Launcher (IDE) or mvn exec:java
 */
public class MainApp {

    /** Creates and shows the window. Must be called on the Swing event thread. */
    public static void show() {
        JFrame frame = new JFrame("Budgeting App");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        try {
            frame.setContentPane(new ApplicationBuilder().buildTabs());
        } catch (LedgerAccessException ex) {
            frame.dispose();
            JOptionPane.showMessageDialog(null, ex.getMessage(), "Could not open ledger", JOptionPane.ERROR_MESSAGE);
            return;
        }
        java.awt.Rectangle screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        frame.setMinimumSize(new java.awt.Dimension(Math.min(830, screen.width), Math.min(580, screen.height)));
        frame.setSize(Math.min(1120, screen.width), Math.min(700, screen.height));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(MainApp::show);
    }
}
