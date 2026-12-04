package app;

import adapter.DeleteTransactionController;
import adapter.TransactionController;
import adapter.TransactionPresenter;
import adapter.TransactionViewModel;
import entity.Budget;
import entity.Category;
import entity.ExchangeRate;
import entity.Money;
import entity.Transaction;
import entity.TransactionType;
import framework.JsonLedgerStore;
import framework.TransactionsPanel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import usecase.add_transaction.AddTransactionInteractor;
import usecase.delete_transaction.DeleteTransactionInteractor;
import usecase.port.SpendingChangeNotifier;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the actual Swing wiring without opening a window. */
class ApplicationBuilderTest {
    @TempDir
    Path temp;

    @BeforeAll
    static void useHeadlessSwing() {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void buildsFourTabsInOrder() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(temp.resolve("ledger.json")).buildTabs();
            assertEquals(4, tabs.getTabCount());
            assertEquals("Transactions", tabs.getTitleAt(0));
            assertEquals("Budget", tabs.getTitleAt(1));
            assertEquals("Summary", tabs.getTitleAt(2));
            assertEquals("Categories", tabs.getTitleAt(3));
        });
    }

    @Test
    void renamedCategoryPersistsInTransactionsBudgetAndSummary() throws Exception {
        Path file = temp.resolve("ledger.json");
        var transactionSaved = new CountDownLatch(1);
        var screens = new JTabbedPane[1];

        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(file).buildTabs();
            screens[0] = tabs;
            tabs.setSelectedIndex(3);
            Component categories = tabs.getSelectedComponent();
            first(categories, JTextField.class).setText("Coffee");
            click(categories, "Add category");

            tabs.setSelectedIndex(0);
            Component transactions = tabs.getSelectedComponent();
            categoryBox(transactions, "Transaction category").setSelectedItem("Coffee");
            field(transactions, "Original amount").setText("20");
            JButton add = button(transactions, "Add transaction");
            add.addPropertyChangeListener("enabled", event -> {
                if (Boolean.TRUE.equals(event.getNewValue())) {
                    transactionSaved.countDown();
                }
            });
            add.doClick();
        });
        assertTrue(transactionSaved.await(5, TimeUnit.SECONDS), "CAD transaction save did not finish");

        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = screens[0];
            tabs.setSelectedIndex(1);
            Component budget = tabs.getSelectedComponent();
            categoryBox(budget, "Category").setSelectedItem("Coffee");
            field(budget, "Monthly limit in CAD").setText("30");
            click(budget, "Set budget");
            tabs.setSelectedIndex(3);
            Component categories = tabs.getSelectedComponent();
            first(categories, JList.class).setSelectedValue(new Category("Coffee"), true);
            first(categories, JTextField.class).setText("Cafés");
            click(categories, "Rename selected");
        });

        SwingUtilities.invokeAndWait(() -> {
            screens[0] = new ApplicationBuilder(file).buildTabs();
            screens[0].setSelectedIndex(1);
            screens[0].setSelectedIndex(2);
        });
        SwingUtilities.invokeAndWait(() -> {
            var tabs = screens[0];
            Component budget = tabs.getComponentAt(1);
            assertTrue(listContains(budget, "Cafés: 20.00 of 30.00 CAD"));
            Component summary = tabs.getComponentAt(2);
            assertTrue(summaryCategoryTotal(summary, "Cafés", "20.00 CAD"));
            assertTrue(components(summary).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .anyMatch(label -> label.getText().contains("Spending: 20.00 CAD")));
        });
    }

    @Test
    void incomeAndSpendingHaveSeparateCategoryChoicesAcrossTabs() throws Exception {
        Path file = temp.resolve("ledger.json");
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(file).buildTabs();
            tabs.setSelectedIndex(3);
            Component categories = tabs.getSelectedComponent();
            first(categories, JTextField.class).setText("Research stipend");
            categoryBox(categories, "New category type").setSelectedItem(TransactionType.INCOME);
            click(categories, "Add category");
        });
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(file).buildTabs();
            Component transactions = tabs.getSelectedComponent();
            var type = categoryBox(transactions, "Income or spending");
            var category = categoryBox(transactions, "Transaction category");
            assertTrue(comboContains(category, "Food"));
            assertFalse(comboContains(category, "Research stipend"));
            category.setSelectedItem("Food");
            type.setSelectedItem(TransactionType.INCOME);
            assertNull(category.getSelectedItem());
            assertFalse(comboContains(category, "Food"));
            assertTrue(comboContains(category, "Salary"));
            assertTrue(comboContains(category, "Research stipend"));

            tabs.setSelectedIndex(1);
            var budgetCategory = categoryBox(tabs.getSelectedComponent(), "Category");
            assertTrue(comboContains(budgetCategory, "Food"));
            assertFalse(comboContains(budgetCategory, "Salary"));
            assertFalse(comboContains(budgetCategory, "Research stipend"));
        });
    }

    @Test
    void summaryDropdownsFilterTransactionsAndRecalculateTotals() throws Exception {
        LocalDate today = LocalDate.now();
        Path file = temp.resolve("ledger.json");
        JsonLedgerStore ledger = new JsonLedgerStore(file);
        saveCad(ledger, today, TransactionType.INCOME, "Salary", "100");
        saveCad(ledger, today, TransactionType.SPENDING, "Food", "20");
        saveCad(ledger, today, TransactionType.SPENDING, "Rent", "7");
        saveCad(ledger, today.minusMonths(1), TransactionType.SPENDING, "Food", "40");

        var screens = new JTabbedPane[1];
        SwingUtilities.invokeAndWait(() -> {
            screens[0] = new ApplicationBuilder(file).buildTabs();
            screens[0].setSelectedIndex(2);
            assertEquals("All types", categoryBox(screens[0].getSelectedComponent(),
                    "Summary transaction type").getSelectedItem().toString());
            assertEquals("All categories", categoryBox(screens[0].getSelectedComponent(),
                    "Summary category").getSelectedItem().toString());
        });
        SwingUtilities.invokeAndWait(() -> {
            Component summary = screens[0].getSelectedComponent();
            assertTrue(tableContains(matchingTransactions(summary), "Salary"));
            assertTrue(tableContains(matchingTransactions(summary), "Rent"));
            selectChoice(categoryBox(summary, "Summary transaction type"), "Income");
        });
        SwingUtilities.invokeAndWait(() -> {
            Component summary = screens[0].getSelectedComponent();
            assertTrue(tableContains(matchingTransactions(summary), "Salary"));
            assertFalse(tableContains(matchingTransactions(summary), "Food"));
            selectChoice(categoryBox(summary, "Summary transaction type"), "Spending");
            selectChoice(categoryBox(summary, "Summary category"), "Food");
        });
        SwingUtilities.invokeAndWait(() -> {
            Component summary = screens[0].getSelectedComponent();
            assertTrue(summaryCategoryTotal(summary, "Food", "20.00 CAD"));
            JTable matches = matchingTransactions(summary);
            assertEquals("Category", matches.getColumnName(2));
            assertEquals("CAD estimate", matches.getColumnName(5));
            assertEquals("Food", matches.getValueAt(0, 2));
            assertEquals("20.00", matches.getValueAt(0, 5));
            var cell = (JLabel) matches.prepareRenderer(matches.getCellRenderer(0, 5), 0, 5);
            assertEquals(SwingConstants.LEFT, cell.getHorizontalAlignment());
            assertFalse(tableContains(matchingTransactions(summary), "Salary"));
            assertFalse(tableContains(matchingTransactions(summary), "Rent"));
            assertFalse(tableContains(matchingTransactions(summary), "40.00"));
            assertTrue(components(summary).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .anyMatch(label -> label.getText().contains("Spending: 20.00 CAD")));
            selectChoice(categoryBox(summary, "Summary transaction type"), "Income");
        });
        SwingUtilities.invokeAndWait(() -> {
            Component summary = screens[0].getSelectedComponent();
            assertTrue(components(summary).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .anyMatch(label -> label.isVisible() && "No transactions to show".equals(label.getText())));
            assertFalse(tableContains(matchingTransactions(summary), "Salary"));
        });
    }

    @Test
    void addingUsesTheTypedDateAndLocksDraftFieldsUntilTheRateReturns() throws Exception {
        Path file = temp.resolve("ledger.json");
        JsonLedgerStore ledger = new JsonLedgerStore(file);
        LocalDate typedDate = LocalDate.now().minusDays(1);
        var rateRequested = new CountDownLatch(1);
        var finishRequest = new CountDownLatch(1);
        var finished = new CountDownLatch(1);
        var panels = new TransactionsPanel[1];

        try {
            SwingUtilities.invokeAndWait(() -> {
                var viewModel = new TransactionViewModel();
                var presenter = new TransactionPresenter(viewModel);
                var controller = new TransactionController(new AddTransactionInteractor(ledger, ledger, (currency, date) -> {
                    rateRequested.countDown();
                    try {
                        assertTrue(finishRequest.await(5, TimeUnit.SECONDS));
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(ex);
                    }
                    return Optional.of(new ExchangeRate(currency, new BigDecimal("1.4"), date, "Test quote"));
                }, presenter, Clock.systemDefaultZone()));
                var deletion = new DeleteTransactionController(new DeleteTransactionInteractor(
                        ledger, presenter, SpendingChangeNotifier.NONE));
                panels[0] = new TransactionsPanel(controller, deletion, viewModel, ledger::findAllNames);
                var panel = panels[0];
                dateText(panel, "Transaction date").setText(typedDate.toString());
                categoryBox(panel, "Transaction category").setSelectedItem("Food");
                categoryBox(panel, "Original currency").setSelectedItem("USD");
                field(panel, "Original amount").setText("50");
                field(panel, "Transaction note, optional").setText("Lunch");
                JButton add = button(panel, "Add transaction");
                add.addPropertyChangeListener("enabled", event -> {
                    if (Boolean.TRUE.equals(event.getNewValue())) {
                        finished.countDown();
                    }
                });
                add.doClick();
            });
            assertTrue(rateRequested.await(5, TimeUnit.SECONDS), "Rate request did not start");
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(field(panels[0], "Original amount").isEditable());
                assertFalse(field(panels[0], "Transaction note, optional").isEditable());
            });
        } finally {
            finishRequest.countDown();
        }

        assertTrue(finished.await(5, TimeUnit.SECONDS), "Save did not finish");
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(field(panels[0], "Original amount").isEditable());
            assertTrue(field(panels[0], "Transaction note, optional").isEditable());
        });
        var entries = new JsonLedgerStore(file).findAll();
        assertEquals(1, entries.size());
        assertEquals(typedDate, entries.get(0).date());
        assertEquals(typedDate, entries.get(0).exchangeRate().orElseThrow().observedDate());
        assertEquals("Lunch", entries.get(0).note());
    }

    @Test
    void hoveredTransactionCanBeDeletedAndRestoredAcrossAllScreens() throws Exception {
        Path file = temp.resolve("ledger.json");
        LocalDate date = LocalDate.now();
        JsonLedgerStore ledger = new JsonLedgerStore(file);
        Transaction lunch = new Transaction("lunch", date, TransactionType.SPENDING, "Food",
                new Money(new BigDecimal("20"), "USD"),
                Optional.of(new ExchangeRate("USD", new BigDecimal("1.4"), date, "Test quote")), "Lunch");
        LocalDate earlier = date.minusDays(1);
        saveCad(ledger, earlier, TransactionType.SPENDING, "Rent", "7");
        ledger.save(lunch);
        List<Transaction> original = ledger.findAll();
        ledger.save(new Budget(new Category("Food"), YearMonth.from(date), new Money(new BigDecimal("100"), "CAD")));
        JTabbedPane[] screens = new JTabbedPane[1];

        SwingUtilities.invokeAndWait(() -> {
            screens[0] = new ApplicationBuilder(file).buildTabs();
            screens[0].setSize(1120, 700);
        });
        var deleted = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            Component transactions = screens[0].getComponentAt(0);
            layoutTree(screens[0]);
            JTable rows = first(transactions, JTable.class);
            rows.setRowSelectionInterval(1, 1);
            assertEquals("Date", rows.getColumnName(0));
            assertEquals(date.toString(), rows.getValueAt(0, 0));
            assertEquals(earlier.toString(), rows.getValueAt(1, 0));
            assertEquals("Category", rows.getColumnName(2));
            assertEquals("CAD estimate", rows.getColumnName(5));
            assertEquals("Food", rows.getValueAt(0, 2));
            assertEquals("20.00", rows.getValueAt(0, 3));
            assertEquals("USD", rows.getValueAt(0, 4));
            assertEquals("28.00", rows.getValueAt(0, 5));
            assertEquals("Lunch", rows.getValueAt(0, 7));
            Rectangle rate = rows.getCellRect(0, 6, true);
            assertTrue(rows.getToolTipText(new MouseEvent(rows, MouseEvent.MOUSE_MOVED, 0, 0,
                    rate.x + 4, rate.y + 4, 0, false)).contains("Test quote"));
            for (int column = 0; column < rows.getColumnCount(); column++) {
                assertEquals(rows.getTableHeader().getHeaderRect(column).x, rows.getCellRect(0, column, true).x);
                assertEquals(rows.getTableHeader().getHeaderRect(column).width, rows.getCellRect(1, column, true).width);
                var cell = (JLabel) rows.prepareRenderer(rows.getCellRenderer(0, column), 0, column);
                var header = (JLabel) rows.getTableHeader().getDefaultRenderer()
                        .getTableCellRendererComponent(rows, rows.getColumnName(column), false, false, -1, column);
                assertEquals(SwingConstants.LEFT, cell.getHorizontalAlignment());
                assertEquals(cell.getHorizontalAlignment(), header.getHorizontalAlignment());
            }
            JButton delete = byAccessibleName(transactions, JButton.class, "Delete hovered transaction");
            assertTrue(delete.getIcon() != null);
            assertFalse(delete.isVisible());
            Rectangle row = rows.getCellRect(0, 0, true);
            rows.dispatchEvent(new MouseEvent(rows, MouseEvent.MOUSE_MOVED, 0, 0,
                    row.x + 10, row.y + row.height / 2, 0, false));
            assertTrue(delete.isVisible());
            Rectangle buttonInTable = SwingUtilities.convertRectangle(delete.getParent(), delete.getBounds(), rows);
            assertTrue(buttonInTable.x >= rows.getVisibleRect().x + rows.getVisibleRect().width);
            assertTrue(buttonInTable.y >= row.y && buttonInTable.y + buttonInTable.height <= row.y + row.height);
            rows.dispatchEvent(new MouseEvent(rows, MouseEvent.MOUSE_EXITED, 0, 0,
                    buttonInTable.x + 1, buttonInTable.y + 1, 0, false));
            assertTrue(delete.isVisible(), "Crossing from the row onto Delete must keep it visible");

            watchTransactionOperation(transactions, deleted);
            delete.doClick();
        });
        assertTrue(deleted.await(5, TimeUnit.SECONDS), "Delete did not finish");
        assertEquals(original.subList(0, 1), new JsonLedgerStore(file).findAll());

        var restored = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            Component transactions = screens[0].getComponentAt(0);
            assertFalse(tableContains(first(transactions, JTable.class), "Lunch"));
            assertTrue(tableContains(first(transactions, JTable.class), "Rent"));
            assertTrue(listContains(screens[0].getComponentAt(1), "Food: 0.00 of 100.00 CAD"));
            assertFalse(tableContains(matchingTransactions(screens[0].getComponentAt(2)), "Lunch"));
            assertEquals("Transaction deleted.", byAccessibleName(transactions, JTextArea.class, "Message").getText());
            JButton undo = button(transactions, "Undo delete");
            assertTrue(undo.isVisible());
            watchTransactionOperation(transactions, restored);
            undo.doClick();
        });
        assertTrue(restored.await(5, TimeUnit.SECONDS), "Undo did not finish");
        assertEquals(original, new JsonLedgerStore(file).findAll());
        SwingUtilities.invokeAndWait(() -> {
            Component transactions = screens[0].getComponentAt(0);
            JTable rows = first(transactions, JTable.class);
            assertEquals(date.toString(), rows.getValueAt(0, 0));
            assertEquals("Lunch", rows.getValueAt(0, 7));
            assertTrue(listContains(screens[0].getComponentAt(1), "Food: 28.00 of 100.00 CAD"));
            assertTrue(tableContains(matchingTransactions(screens[0].getComponentAt(2)), "Lunch"));
            assertEquals("Transaction restored.", byAccessibleName(transactions, JTextArea.class, "Message").getText());
            assertFalse(button(transactions, "Undo delete").isVisible());
        });
    }

    @Test
    void hoveredBudgetCanBeEditedDeletedAndRestored() throws Exception {
        Path file = temp.resolve("ledger.json");
        YearMonth month = YearMonth.now();
        JsonLedgerStore ledger = new JsonLedgerStore(file);
        ledger.save(new Budget(new Category("Food"), month, new Money(new BigDecimal("100"), "CAD")));
        ledger.save(new Budget(new Category("Rent"), month, new Money(new BigDecimal("600"), "CAD")));
        saveCad(ledger, month.atDay(1), TransactionType.SPENDING, "Food", "25");

        JTabbedPane[] tabs = new JTabbedPane[1];
        SwingUtilities.invokeAndWait(() -> {
            tabs[0] = new ApplicationBuilder(file).buildTabs();
            tabs[0].setSize(1120, 700);
            tabs[0].setSelectedIndex(1);
        });
        SwingUtilities.invokeAndWait(() -> {
            layoutTree(tabs[0]);
            Component budget = tabs[0].getComponentAt(1);
            JList<?> list = first(budget, JList.class);
            list.setSelectedIndex(1);
            JButton edit = byAccessibleName(budget, JButton.class, "Edit hovered budget");
            JButton delete = byAccessibleName(budget, JButton.class, "Delete hovered budget");
            assertFalse(edit.isVisible());
            assertFalse(delete.isVisible());
            hoverBudget(list, 0);
            assertTrue(edit.isVisible());
            assertTrue(delete.isVisible());
            assertTrue(edit.getX() < delete.getX());
            Rectangle firstRow = list.getCellBounds(0, 0);
            Rectangle editBounds = SwingUtilities.convertRectangle(edit.getParent(), edit.getBounds(), list);
            assertTrue(firstRow.contains(editBounds));
            list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_EXITED, 0, 0,
                    editBounds.x + 1, editBounds.y + 1, 0, false));
            assertTrue(edit.isVisible());
            edit.doClick();
            assertFalse(delete.isVisible());
            JTextField limit = field(budget, "Edited monthly limit");
            assertEquals("100.00", limit.getText());
            limit.setText("0");
            click(budget, "Save changes");
            assertTrue(button(budget, "Save changes").getParent().getParent().isVisible());
            limit.setText("20");
            click(budget, "Save changes");
        });
        SwingUtilities.invokeAndWait(() -> {
            Component budget = tabs[0].getComponentAt(1);
            assertTrue(listContains(budget, "[OVER] Food: 25.00 of 20.00 CAD"));
            assertTrue(listContains(budget, "Rent: 0.00 of 600.00 CAD"));
            assertTrue(button(budget, "Undo edit").isVisible());
            click(budget, "Undo edit");
        });
        SwingUtilities.invokeAndWait(() -> {
            Component budget = tabs[0].getComponentAt(1);
            assertTrue(listContains(budget, "[OK] Food: 25.00 of 100.00 CAD"));
            layoutTree(tabs[0]);
            JList<?> list = first(budget, JList.class);
            list.setSelectedIndex(0);
            hoverBudget(list, 1);
            byAccessibleName(budget, JButton.class, "Delete hovered budget").doClick();
        });
        assertTrue(new JsonLedgerStore(file).find("Rent", month).isEmpty());
        SwingUtilities.invokeAndWait(() -> {
            Component budget = tabs[0].getComponentAt(1);
            assertFalse(listContains(budget, "Rent:"));
            assertTrue(listContains(budget, "Food:"));
            assertTrue(button(budget, "Undo delete").isVisible());
            click(budget, "Undo delete");
        });
        JsonLedgerStore reopened = new JsonLedgerStore(file);
        assertEquals(new Money(new BigDecimal("600"), "CAD"), reopened.find("Rent", month).orElseThrow().getLimit());
        assertEquals(new Money(new BigDecimal("100"), "CAD"), reopened.find("Food", month).orElseThrow().getLimit());
        assertEquals(1, reopened.findAll().size());
    }

    private static void hoverBudget(JList<?> list, int index) {
        Rectangle row = list.getCellBounds(index, index);
        list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_MOVED, 0, 0,
                row.x + 10, row.y + row.height / 2, 0, false));
    }

    private static void layoutTree(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container nested) {
                layoutTree(nested);
            }
        }
    }

    private static void watchTransactionOperation(Component transactions, CountDownLatch finished) {
        button(transactions, "Add transaction").addPropertyChangeListener("enabled", event -> {
            if (Boolean.TRUE.equals(event.getNewValue())) {
                finished.countDown();
            }
        });
    }

    @Test
    void invalidTypedDateRejectsTransaction() throws Exception {
        Path file = temp.resolve("ledger.json");
        var screens = new JTabbedPane[1];
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = new ApplicationBuilder(file).buildTabs();
            screens[0] = tabs;
            var transactions = tabs.getSelectedComponent();
            dateText(transactions, "Transaction date").setText("2026-02-30");
            categoryBox(transactions, "Transaction category").setSelectedItem("Food");
            field(transactions, "Original amount").setText("50");
            click(transactions, "Add transaction");
            assertTrue(button(transactions, "Add transaction").isEnabled(), "Invalid date must stop before saving");
        });
        SwingUtilities.invokeAndWait(() -> {
            var tabs = screens[0];
            assertTrue(byAccessibleName(tabs.getSelectedComponent(), JTextArea.class, "Message")
                    .getText().contains("Enter a valid date"));
        });
        assertTrue(new JsonLedgerStore(file).findAll().isEmpty());
    }

    @Test
    void refreshReloadsDiskAndRetainsTheSelectedYearTypeAndCategory() throws Exception {
        Path file = temp.resolve("ledger.json");
        LocalDate today = LocalDate.now();
        LocalDate january = today.withDayOfMonth(1).withMonth(1);
        var tabs = new JTabbedPane[1];
        SwingUtilities.invokeAndWait(() -> {
            tabs[0] = new ApplicationBuilder(file).buildTabs();
            tabs[0].setSelectedIndex(2);
            Component summary = tabs[0].getSelectedComponent();
            selectChoice(categoryBox(summary, "Summary period month"), "All months");
            selectChoice(categoryBox(summary, "Summary transaction type"), "Spending");
            selectChoice(categoryBox(summary, "Summary category"), "Food");
        });
        JsonLedgerStore otherWindow = new JsonLedgerStore(file);
        saveCad(otherWindow, january, TransactionType.SPENDING, "Food", "20");
        saveCad(otherWindow, january.withMonth(12), TransactionType.SPENDING, "Food", "15");
        saveCad(otherWindow, january.minusYears(1), TransactionType.SPENDING, "Food", "90");
        saveCad(otherWindow, january, TransactionType.SPENDING, "Rent", "80");
        SwingUtilities.invokeAndWait(() -> click(tabs[0].getSelectedComponent(), "Refresh summary"));
        SwingUtilities.invokeAndWait(() -> {
            Component summary = tabs[0].getSelectedComponent();
            assertTrue(summaryCategoryTotal(summary, "Food", "35.00 CAD"));
            assertFalse(tableContains(matchingTransactions(summary), "Rent"));
            assertTrue(byAccessibleName(summary, JLabel.class, "Summary action status").getText().contains("Refreshed"));
        });
        Files.writeString(file, "{broken");
        SwingUtilities.invokeAndWait(() -> {
            Component summary = tabs[0].getSelectedComponent();
            click(summary, "Refresh summary");
            assertTrue(byAccessibleName(summary, JLabel.class, "Summary action status").getText().contains("Could not refresh"));
            assertTrue(summaryCategoryTotal(summary, "Food", "35.00 CAD"));
        });
    }

    @Test
    void summaryUpdatesWhenBackgroundSaveFinishesAfterSwitchingTabs() throws Exception {
        Path file = temp.resolve("ledger.json");
        var releaseQuote = new CountDownLatch(1);
        var saved = new CountDownLatch(1);
        var tabs = new JTabbedPane[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                tabs[0] = new ApplicationBuilder(file, (currency, date) -> {
                    try {
                        assertTrue(releaseQuote.await(5, TimeUnit.SECONDS));
                    } catch (InterruptedException ex) {
                        throw new AssertionError(ex);
                    }
                    return Optional.of(new ExchangeRate(currency, new BigDecimal("1.4"), date, "Test rate"));
                }).buildTabs();
                Component transactions = tabs[0].getSelectedComponent();
                categoryBox(transactions, "Original currency").setSelectedItem("USD");
                categoryBox(transactions, "Transaction category").setSelectedItem("Food");
                field(transactions, "Original amount").setText("20");
                JButton add = button(transactions, "Add transaction");
                add.addPropertyChangeListener("enabled", event -> {
                    if (Boolean.TRUE.equals(event.getNewValue())) saved.countDown();
                });
                add.doClick();
                tabs[0].setSelectedIndex(2);
                Component summary = tabs[0].getSelectedComponent();
                selectChoice(categoryBox(summary, "Summary category"), "Food");
                assertFalse(summaryCategoryTotal(summary, "Food", "28.00 CAD"));
            });
        } finally {
            releaseQuote.countDown();
        }
        assertTrue(saved.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            Component summary = tabs[0].getSelectedComponent();
            assertTrue(summaryCategoryTotal(summary, "Food", "28.00 CAD"));
            assertEquals("Food", categoryBox(summary, "Summary category").getSelectedItem().toString());
        });
    }

    private static JTextField dateText(Component panel, String label) {
        JSpinner spinner = byAccessibleName(panel, JSpinner.class, label);
        return ((JSpinner.DateEditor) spinner.getEditor()).getTextField();
    }

    private static void saveCad(JsonLedgerStore ledger, LocalDate date, TransactionType type,
                                String category, String amount) {
        ledger.save(new Transaction(date + "-" + category, date, type, category,
                new Money(new BigDecimal(amount), "CAD"),
                Optional.of(new ExchangeRate("CAD", BigDecimal.ONE, date, "Test")), ""));
    }

    private static void selectChoice(JComboBox<?> box, String label) {
        int index = java.util.stream.IntStream.range(0, box.getItemCount())
                .filter(i -> label.equals(box.getItemAt(i).toString())).findFirst().orElseThrow();
        box.setSelectedIndex(index);
    }

    private static boolean comboContains(JComboBox<?> box, String value) {
        return java.util.stream.IntStream.range(0, box.getItemCount())
                .mapToObj(box::getItemAt).anyMatch(value::equals);
    }

    private static JTable matchingTransactions(Component summary) {
        return byAccessibleName(summary, JTable.class, "Matching transactions");
    }

    private static boolean summaryCategoryTotal(Component summary, String category, String total) {
        JTable table = byAccessibleName(summary, JTable.class, "Spending by category");
        for (int row = 0; row < table.getRowCount(); row++) {
            if (category.equals(table.getValueAt(row, 0)) && total.equals(table.getValueAt(row, 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean tableContains(JTable table, String text) {
        for (int row = 0; row < table.getRowCount(); row++) {
            for (int column = 0; column < table.getColumnCount(); column++) {
                if (table.getValueAt(row, column).toString().contains(text)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean listContains(Component panel, String text) {
        return components(panel).filter(JList.class::isInstance).map(JList.class::cast).anyMatch(list -> {
            for (int index = 0; index < list.getModel().getSize(); index++) {
                if (list.getModel().getElementAt(index).toString().contains(text)) {
                    return true;
                }
            }
            return false;
        });
    }

    private static void click(Component panel, String text) {
        button(panel, text).doClick();
    }

    private static JButton button(Component panel, String text) {
        return components(panel).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static JTextField field(Component panel, String label) {
        return byAccessibleName(panel, JTextField.class, label);
    }

    private static JComboBox<?> categoryBox(Component panel, String label) {
        return byAccessibleName(panel, JComboBox.class, label);
    }

    private static <T extends Component> T byAccessibleName(Component panel, Class<T> type, String name) {
        return components(panel).filter(type::isInstance).map(type::cast)
                .filter(component -> name.equals(component.getAccessibleContext().getAccessibleName()))
                .findFirst().orElseThrow();
    }

    private static <T extends Component> T first(Component panel, Class<T> type) {
        return components(panel).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component root) {
        if (root instanceof Container container) {
            return Stream.concat(Stream.of(root), Arrays.stream(container.getComponents())
                    .flatMap(ApplicationBuilderTest::components));
        }
        return Stream.of(root);
    }
}
