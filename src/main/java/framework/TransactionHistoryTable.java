package framework;

import adapter.TransactionRow;

import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumn;
import java.awt.Font;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** A read-only table with a shared set of columns for transaction rows and headers. */
final class TransactionHistoryTable extends JTable {
    private enum Column {
        DATE("Date", 98, 101, TransactionRow::date),
        TYPE("Type", 76, 81, TransactionRow::type),
        CATEGORY("Category", 106, 112, TransactionRow::category),
        AMOUNT("Amount", 70, 83, TransactionRow::amount),
        CURRENCY("Currency", 73, 77, TransactionRow::currency),
        CAD("CAD estimate", 99, 105, row -> row.quote().map(quote -> quote.cadAmount()).orElse("Pending")),
        RATE("Exchange rate", 149, 159,
                row -> row.quote().map(quote -> quote.rate() + " · " + quote.date()).orElse("")),
        NOTE("Note", 64, 108, TransactionRow::note);

        final String title;
        final int minimumWidth;
        final int preferredWidth;
        final Function<TransactionRow, String> value;

        Column(String title, int minimumWidth, int preferredWidth, Function<TransactionRow, String> value) {
            this.title = title;
            this.minimumWidth = minimumWidth;
            this.preferredWidth = preferredWidth;
            this.value = value;
        }
    }

    private final List<Column> columns;
    private final HistoryModel model = new HistoryModel();
    private int hoveredRow = -1;

    TransactionHistoryTable(boolean showRateDetails) {
        columns = Arrays.stream(Column.values()).filter(column -> showRateDetails || column != Column.RATE).toList();
        setModel(model);
        LedgerStyle.table(this, row -> row == hoveredRow);
        setAutoResizeMode(AUTO_RESIZE_ALL_COLUMNS);
        setToolTipText("");
        getAccessibleContext().setAccessibleName(showRateDetails ? "Transaction history" : "Matching transactions");
        getAccessibleContext().setAccessibleDescription(showRateDetails
                ? "Amounts in CAD are estimates. Select a transaction and press Delete to remove it."
                : "Matching transactions. Amounts in CAD are estimates.");

        var headingFont = getTableHeader().getFont().deriveFont(Font.BOLD);
        var headingMetrics = getFontMetrics(headingFont);
        for (int index = 0; index < columns.size(); index++) {
            Column spec = columns.get(index);
            TableColumn column = getColumnModel().getColumn(index);
            int minimum = Math.max(spec.minimumWidth, headingMetrics.stringWidth(spec.title) + 18);
            column.setMinWidth(minimum);
            column.setPreferredWidth(Math.max(minimum, spec.preferredWidth));
        }
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        int minimumWidth = 0;
        for (int index = 0; index < getColumnCount(); index++) {
            minimumWidth += getColumnModel().getColumn(index).getMinWidth();
        }
        return getParent() instanceof JViewport viewport && viewport.getWidth() >= minimumWidth;
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int rowIndex = rowAtPoint(event.getPoint());
        int columnIndex = columnAtPoint(event.getPoint());
        if (rowIndex < 0 || columnIndex < 0) {
            return null;
        }
        TransactionRow row = rowAt(rowIndex);
        Column column = columns.get(columnIndex);
        if (column == Column.RATE) {
            return row.quote().map(quote -> "Rate: " + quote.rate() + " · Quote date: " + quote.date()
                    + (quote.source().isEmpty() ? "" : " · " + quote.source()))
                    .orElse("Pending conversion");
        }
        String value = column.value.apply(row);
        return value.isEmpty() ? null : column.title + ": " + value;
    }

    TransactionRow rowAt(int index) {
        return index < 0 ? null : model.rows.get(index);
    }

    void setRows(List<TransactionRow> rows) {
        model.rows = rows;
        model.fireTableDataChanged();
    }

    void setHoveredRow(int index) {
        if (hoveredRow != index) {
            hoveredRow = index;
            repaint();
        }
    }

    private final class HistoryModel extends AbstractTableModel {
        private List<TransactionRow> rows = List.of();

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return columns.size();
        }

        @Override
        public String getColumnName(int column) {
            return columns.get(column).title;
        }

        @Override
        public Object getValueAt(int row, int column) {
            return columns.get(column).value.apply(rows.get(row));
        }
    }
}
