package framework;

import app.ApplicationBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.port.LedgerAccessException;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelRefreshTest {
    @TempDir
    Path temp;

    @Test
    void budgetMonthChangeRefreshesImmediatelyAndManualRefreshKeepsStatusDetails() throws Exception {
        BudgetPanel[] panel = new BudgetPanel[1];
        YearMonth month = YearMonth.now().minusYears(2);
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(temp.resolve("ledger.json")).buildTabs();
            tabs.setSelectedIndex(1);
            panel[0] = (BudgetPanel) tabs.getSelectedComponent();
            named(panel[0], MonthPicker.class, "Budget month").setMonth(month);
        });
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("No budgets are set for " + month + ".", message(panel[0]));
            button(panel[0], "Refresh status").doClick();
        });
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(message(panel[0]).startsWith("Refreshed at "));
            assertTrue(message(panel[0]).contains("No budgets are set for " + month));
            panel[0].setReloadAction(() -> { throw new LedgerAccessException("Ledger cannot be read."); });
            button(panel[0], "Refresh status").doClick();
        });
        SwingUtilities.invokeAndWait(() ->
                assertEquals("Error: Ledger cannot be read.", message(panel[0])));
    }

    @Test
    void transactionsReportManualRefreshAndPreserveDraftWhenReloadFails() throws Exception {
        TransactionsPanel[] panel = new TransactionsPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(temp.resolve("ledger.json")).buildTabs();
            panel[0] = (TransactionsPanel) tabs.getComponentAt(0);
            named(panel[0], JTextField.class, "Original amount").setText("8.75");
            button(panel[0], "Refresh list").doClick();
        });
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(message(panel[0]).startsWith("Refreshed at "));
            panel[0].setReloadAction(() -> { throw new LedgerAccessException("Ledger cannot be read."); });
            button(panel[0], "Refresh list").doClick();
        });
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Error: Ledger cannot be read.", message(panel[0]));
            assertEquals("8.75", named(panel[0], JTextField.class, "Original amount").getText());
        });
    }

    private static String message(JComponent panel) {
        return named(panel, JTextArea.class, "Message").getText();
    }

    private static JButton button(JComponent panel, String label) {
        return components(panel).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> label.equals(button.getText())).findFirst().orElseThrow();
    }

    private static <T extends JComponent> T named(JComponent panel, Class<T> type, String name) {
        return components(panel).filter(type::isInstance).map(type::cast)
                .filter(component -> name.equals(component.getAccessibleContext().getAccessibleName()))
                .findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component root) {
        if (root instanceof Container container) {
            return Stream.concat(Stream.of(root), Arrays.stream(container.getComponents())
                    .flatMap(PanelRefreshTest::components));
        }
        return Stream.of(root);
    }
}
