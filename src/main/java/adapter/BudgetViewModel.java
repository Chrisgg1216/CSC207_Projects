package adapter;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;

/**
 * State shown by the budget screen. No Swing here, so it can be tested directly.
 * The view listens for the "lines" and "message" property changes.
 */
public class BudgetViewModel {

    public static final String LINES = "lines";
    public static final String MESSAGE = "message";

    private final PropertyChangeSupport support = new PropertyChangeSupport(this);

    private List<BudgetRow> rows = List.of();
    private String undoLabel = "";
    private String message = "";
    private boolean error;

    public List<String> getLines() {
        return rows.stream().map(BudgetRow::text).toList();
    }

    public List<BudgetRow> getRows() {
        return rows;
    }

    public String getUndoLabel() {
        return undoLabel;
    }

    public void setUndoLabel(String label) {
        this.undoLabel = label;
    }

    public String getMessage() {
        return message;
    }

    public boolean isError() {
        return error;
    }

    public void setRows(List<BudgetRow> newRows) {
        List<BudgetRow> old = rows;
        rows = List.copyOf(newRows);
        support.firePropertyChange(LINES, old, rows);
    }

    /** Always notifies listeners, even if the same text is shown twice in a row. */
    public void setMessage(String newMessage, boolean isError) {
        this.error = isError;
        this.message = newMessage;
        support.firePropertyChange(MESSAGE, null, newMessage);
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        support.addPropertyChangeListener(listener);
    }
}
