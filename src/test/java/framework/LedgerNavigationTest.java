package framework;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerNavigationTest {
    @BeforeAll
    static void useHeadlessSwing() {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void tabsSitBelowTheHeaderAndMatchTheirClickTargetsAfterResizing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTabbedPane tabs = LedgerNavigation.create();
            for (String name : List.of("Transactions", "Budget", "Summary", "Categories")) {
                tabs.addTab(name, new JPanel());
            }

            for (Dimension size : List.of(new Dimension(830, 550), new Dimension(1120, 670),
                    new Dimension(1440, 870))) {
                tabs.setSize(size);
                for (int selected = 0; selected < tabs.getTabCount(); selected++) {
                    tabs.setSelectedIndex(selected);
                    tabs.doLayout();
                    int contentStart = tabs.getSelectedComponent().getX();
                    Rectangle first = tabs.getBoundsAt(0);
                    // The header icon reaches y=50. Leave a visible gap underneath it.
                    assertTrue(first.y >= 58, () -> "Header overlaps first tab: " + first);
                    assertEquals(-1, tabs.indexAtLocation(contentStart / 2, 38));
                    int rowEnd = first.y;
                    for (int index = 0; index < tabs.getTabCount(); index++) {
                        Rectangle row = tabs.getBoundsAt(index);
                        int rightMargin = contentStart - row.x - row.width;
                        assertTrue(row.y >= rowEnd && row.y + row.height <= size.height);
                        assertTrue(row.x > 0 && rightMargin > 0);
                        assertTrue(Math.abs(row.x - rightMargin) <= 4,
                                () -> "Uneven sidebar margins: " + row.x + " and " + rightMargin);
                        assertEquals(index, tabs.indexAtLocation(row.x + 5, row.y + row.height / 2));
                        assertEquals(index, tabs.indexAtLocation(row.x + row.width - 5, row.y + row.height / 2));
                        rowEnd = row.y + row.height;
                    }
                }
            }
        });
    }
}
