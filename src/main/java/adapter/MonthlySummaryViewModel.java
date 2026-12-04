package adapter;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;

public final class MonthlySummaryViewModel {
    public record Totals(String income, String spending, String net) { }

    public record CategoryRow(String name, String spending) { }

    public record State(String heading, Totals totals, List<CategoryRow> categories,
                        List<TransactionRow> transactions, String message) { }

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private State state = new State("", null, List.of(), List.of(), "");

    public State getState() {
        return state;
    }

    void setState(State newState) {
        State previous = state;
        state = newState;
        changes.firePropertyChange("state", previous, newState);
    }

    void showExportResult(String message) {
        changes.firePropertyChange("exportResult", null, message);
    }

    public void addExportListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener("exportResult", listener);
    }

    public void addStateListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener("state", listener);
    }
}
