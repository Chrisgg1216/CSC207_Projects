package framework;

import app.ApplicationBuilder;
import entity.Category;
import entity.TransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.port.LedgerAccessException;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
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

    @Test
    void categoriesCanRefreshAndRetryAStaleSaveInTheSameTab() throws Exception {
        Path file = temp.resolve("ledger.json");
        SwingUtilities.invokeAndWait(() -> {
            var first = openCategories(file);
            var second = openCategories(file);
            var draft = named(second, JTextField.class, "Category name");
            var type = named(second, JComboBox.class, "New category type");
            var list = named(second, JList.class, "Categories");
            list.setSelectedValue(new Category("Food"), true);
            draft.setText("Tutoring");
            type.setSelectedItem(TransactionType.INCOME);

            named(first, JTextField.class, "Category name").setText("Transit pass");
            button(first, "Add category").doClick();
            button(second, "Add category").doClick();
            assertTrue(showsStatus(second, "Refresh before saving"));

            button(second, "Refresh categories").doClick();
            assertTrue(showsStatus(second, "Refreshed at"));
            assertTrue(categoryNames(list).contains("Transit pass"));
            assertEquals(new Category("Food"), list.getSelectedValue());
            assertEquals("Tutoring", draft.getText());
            assertEquals(TransactionType.INCOME, type.getSelectedItem());
            button(second, "Add category").doClick();
        });
        var persisted = new JsonLedgerStore(file);
        assertTrue(persisted.findAllNames(TransactionType.SPENDING).contains("Transit pass"));
        assertTrue(persisted.findAllNames(TransactionType.INCOME).contains("Tutoring"));
    }

    @Test
    void failedCategoryRefreshKeepsVisibleDataAndDraft() throws Exception {
        Path file = temp.resolve("ledger.json");
        new JsonLedgerStore(file).addCategory("Transit pass", TransactionType.SPENDING);
        var panel = new CategoriesPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = openCategories(file));
        Files.writeString(file, "{broken");
        SwingUtilities.invokeAndWait(() -> {
            var categories = panel[0];
            var list = named(categories, JList.class, "Categories");
            var before = categoryNames(list);
            list.setSelectedValue(new Category("Transit pass"), true);
            var draft = named(categories, JTextField.class, "Category name");
            draft.setText("Annual pass");
            button(categories, "Refresh categories").doClick();
            assertTrue(showsStatus(categories, "Could not refresh"));
            assertEquals(before, categoryNames(list));
            assertEquals(new Category("Transit pass"), list.getSelectedValue());
            assertEquals("Annual pass", draft.getText());
        });
        assertEquals("{broken", Files.readString(file));
    }

    private static CategoriesPanel openCategories(Path file) {
        var tabs = new ApplicationBuilder(file).buildTabs();
        tabs.setSelectedIndex(tabs.indexOfTab("Categories"));
        return (CategoriesPanel) tabs.getSelectedComponent();
    }

    private static List<String> categoryNames(JList<?> list) {
        return java.util.stream.IntStream.range(0, list.getModel().getSize())
                .mapToObj(index -> list.getModel().getElementAt(index).toString()).toList();
    }

    private static boolean showsStatus(JComponent panel, String message) {
        return components(panel).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .anyMatch(label -> label.getText().contains(message));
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
