package framework;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PickerTest {
    @BeforeAll
    static void runWithoutWindow() {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void changingPeriodEmitsOneSelectionAndWholeYearMovesByYears() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var picker = new MonthPicker("Period", true);
            picker.setMonth(YearMonth.of(2025, 12));
            var changes = new ArrayList<YearMonth>();
            picker.addChangeListener(() -> changes.add(picker.getMonth()));
            named(picker, JButton.class, "Period next").doClick();
            assertEquals(YearMonth.of(2026, 1), picker.getMonth());
            var months = named(picker, JComboBox.class, "Period month");
            var years = named(picker, JComboBox.class, "Period year");
            months.setSelectedItem("All months");
            assertTrue(picker.isWholeYear());
            named(picker, JButton.class, "Period previous").doClick();
            assertEquals(2025, picker.getMonth().getYear());
            years.setSelectedItem(2010);
            assertTrue(picker.isWholeYear());
            months.setSelectedItem("February");
            assertFalse(picker.isWholeYear());
            assertEquals(YearMonth.of(2010, 2), picker.getMonth());
            assertEquals(5, changes.size());
            months.setSelectedItem("All months");
            picker.setMonth(YearMonth.of(2010, 2));
            assertFalse(picker.isWholeYear());
        });
    }

    @Test
    void calendarChoosesLeapDayAndRedrawsForNonLeapYear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var choice = new AtomicReference<LocalDate>();
            var calendar = new CalendarDatePicker.DayCalendar(LocalDate.of(2023, 1, 31), choice::set);
            named(calendar, JComboBox.class, "Calendar year").setSelectedItem(2024);
            named(calendar, JComboBox.class, "Calendar month").setSelectedItem("February");
            named(calendar, JButton.class, "2024-02-29").doClick();
            assertEquals(LocalDate.of(2024, 2, 29), choice.get());
            named(calendar, JComboBox.class, "Calendar year").setSelectedItem(2023);
            assertTrue(descendants(calendar).filter(JButton.class::isInstance).noneMatch(button ->
                    "29".equals(((JButton) button).getText())));
            named(calendar, JButton.class, "2023-02-28").doClick();
            assertEquals(LocalDate.of(2023, 2, 28), choice.get());
        });
    }

    @Test
    void calendarKeepsKeyboardDateEntryAndCanDisableBothControls() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var picker = new CalendarDatePicker("Transaction date");
            var spinner = named(picker, JSpinner.class, "Transaction date");
            var field = ((JSpinner.DateEditor) spinner.getEditor()).getTextField();
            field.setText("2024-02-29");
            assertEquals(LocalDate.of(2024, 2, 29), picker.readDate().orElseThrow());
            field.setText("2023-02-29");
            assertTrue(picker.readDate().isEmpty());
            picker.setEnabled(false);
            assertFalse(spinner.isEnabled());
            assertFalse(named(picker, JButton.class, "Open calendar").isEnabled());
        });
    }

    private static <T extends JComponent> T named(Container parent, Class<T> type, String name) {
        return descendants(parent).filter(type::isInstance).map(type::cast)
                .filter(component -> name.equals(component.getAccessibleContext().getAccessibleName()))
                .findFirst().orElseThrow();
    }

    private static Stream<Component> descendants(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(child -> child instanceof Container container
                ? Stream.concat(Stream.of(child), descendants(container)) : Stream.of(child));
    }
}
