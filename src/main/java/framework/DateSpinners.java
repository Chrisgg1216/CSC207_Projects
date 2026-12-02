package framework;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.SpinnerDateModel;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Calendar;
import java.util.Date;
import java.util.Optional;

/** Swing has no date picker; a spinner that shows yyyy-MM-dd does the same job. */
final class DateSpinners {

    private DateSpinners() {
    }

    static JSpinner create(String accessibleName) {
        JSpinner spinner = new JSpinner(new SpinnerDateModel(new Date(), null, null, Calendar.DAY_OF_MONTH));
        var editor = new JSpinner.DateEditor(spinner, "yyyy-MM-dd");
        editor.getFormat().setLenient(false);
        // Keep invalid text visible on focus loss so the action can report it.
        editor.getTextField().setFocusLostBehavior(JFormattedTextField.COMMIT);
        spinner.setEditor(editor);
        spinner.getAccessibleContext().setAccessibleName(accessibleName);
        spinner.setToolTipText(accessibleName + " (year-month-day)");
        return spinner;
    }

    static Optional<LocalDate> readDate(JSpinner spinner) {
        var editor = (JSpinner.DateEditor) spinner.getEditor();
        // The text may already be valid even when the spinner model still holds the previous date.
        try {
            return Optional.of(LocalDate.parse(editor.getTextField().getText().trim()));
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }
    }
}
