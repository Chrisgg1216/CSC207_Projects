package adapter;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;

/** UI-neutral screen state; Swing is confined to framework. */
public class TransactionViewModel {
    public record Row(String id, String text, boolean pending) {
        @Override
        public String toString() {
            return text;
        }
    }

    public record State(List<Row> rows, String message, boolean error, boolean canUndoDelete) { }

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private volatile State state = new State(List.of(), "", false, false);

    public State getState() { return state; }
    public List<String> getLines() { return state.rows().stream().map(Row::text).toList(); }
    public String getMessage() { return state.message(); }
    public boolean isError() { return state.error(); }

    public synchronized void update(List<Row> rows, String message, boolean error) {
        update(rows, message, error, state.canUndoDelete());
    }

    public synchronized void update(List<Row> rows, String message, boolean error, boolean canUndoDelete) {
        state = new State(List.copyOf(rows), message, error, canUndoDelete);
        changes.firePropertyChange("state", null, state);
    }

    public synchronized void showError(String message) {
        update(state.rows(), message, true);
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }
}
