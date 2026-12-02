package framework;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

/** Selects a reporting period without typing. Calendar and budget views use month-only mode. */
final class MonthPicker extends JPanel {
    private static final String ALL_MONTHS = "All months";
    private final JComboBox<String> months = new JComboBox<>();
    private final JComboBox<Integer> years = new JComboBox<>();
    private final JButton previous = new JButton("‹");
    private final JButton next = new JButton("›");
    private final boolean allowWholeYear;
    private YearMonth selected = YearMonth.now();
    private boolean wholeYear;
    private boolean updating;

    MonthPicker(String accessibleName) {
        this(accessibleName, false);
    }

    MonthPicker(String accessibleName, boolean allowWholeYear) {
        super(new FlowLayout(FlowLayout.LEADING, 2, 0));
        this.allowWholeYear = allowWholeYear;
        setOpaque(false);
        getAccessibleContext().setAccessibleName(accessibleName);
        months.getAccessibleContext().setAccessibleName(accessibleName + " month");
        years.getAccessibleContext().setAccessibleName(accessibleName + " year");
        if (allowWholeYear) {
            months.addItem(ALL_MONTHS);
        }
        for (Month month : Month.values()) {
            months.addItem(month.getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        }
        years.setMaximumRowCount(12);
        months.setMaximumRowCount(13);
        updateControls();
        configureArrow(previous, accessibleName + " previous", -1);
        configureArrow(next, accessibleName + " next", 1);
        months.addActionListener(event -> acceptSelection());
        years.addActionListener(event -> acceptSelection());
        add(previous);
        add(months);
        add(years);
        add(next);
    }

    YearMonth getMonth() {
        return selected;
    }

    boolean isWholeYear() {
        return wholeYear;
    }

    void setMonth(YearMonth month) {
        select(month, false);
    }

    void addChangeListener(Runnable listener) {
        addPropertyChangeListener("period", event -> listener.run());
    }

    private void configureArrow(JButton button, String name, int step) {
        button.getAccessibleContext().setAccessibleName(name);
        button.setToolTipText(step < 0 ? "Previous period" : "Next period");
        button.setMargin(new Insets(1, 5, 1, 5));
        button.addActionListener(event -> select(wholeYear ? selected.plusYears(step)
                : selected.plusMonths(step), wholeYear));
    }

    private void acceptSelection() {
        if (updating) {
            return;
        }
        boolean all = ALL_MONTHS.equals(months.getSelectedItem());
        int month = all ? selected.getMonthValue() : months.getSelectedIndex() + (allowWholeYear ? 0 : 1);
        select(YearMonth.of((Integer) years.getSelectedItem(), month), all);
    }

    private void select(YearMonth month, boolean all) {
        if (selected.equals(month) && wholeYear == all) {
            return;
        }
        selected = month;
        wholeYear = all;
        updateControls();
        firePropertyChange("period", null, month);
    }

    private void updateControls() {
        updating = true;
        int year = selected.getYear();
        // Jump directly across a century. Choosing an end year opens the next range too.
        if (years.getItemCount() == 0 || year <= years.getItemAt(0)
                || year >= years.getItemAt(years.getItemCount() - 1)) {
            years.removeAllItems();
            for (int option = Math.max(Year.MIN_VALUE, year - 100);
                    option <= Math.min(Year.MAX_VALUE, year + 100); option++) {
                years.addItem(option);
            }
        }
        years.setSelectedItem(year);
        months.setSelectedIndex(wholeYear ? 0 : selected.getMonthValue() - (allowWholeYear ? 0 : 1));
        previous.setEnabled(year > Year.MIN_VALUE || (!wholeYear && selected.getMonthValue() > 1));
        next.setEnabled(year < Year.MAX_VALUE || (!wholeYear && selected.getMonthValue() < 12));
        updating = false;
    }
}
