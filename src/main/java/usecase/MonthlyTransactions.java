package usecase;

import entity.Transaction;
import entity.TransactionType;
import usecase.port.TransactionDataAccess;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

/** One selection and ordering rule for the summary and its CSV export. */
public final class MonthlyTransactions {
    private MonthlyTransactions() { }

    public record Query(YearMonth month, TransactionType type, String category, boolean wholeYear) {
        public Query(YearMonth month, TransactionType type, String category) {
            this(month, type, category, false);
        }

        public Query {
            category = category == null || category.isBlank() ? null : category.trim();
        }

        public static Query forDate(LocalDate date, TransactionType type, String category) {
            return new Query(date == null ? null : YearMonth.from(date), type, category);
        }

        public boolean isFiltered() {
            return type != null || category != null;
        }

        public boolean includes(YearMonth candidate) {
            return wholeYear ? candidate.getYear() == month.getYear() : candidate.equals(month);
        }

        public String periodKey() {
            return wholeYear ? Integer.toString(month.getYear()) : month.toString();
        }
    }

    public static List<Transaction> select(TransactionDataAccess transactions, Query query) {
        return transactions.findAll().stream()
                .filter(transaction -> query.includes(YearMonth.from(transaction.date())))
                .filter(transaction -> query.type() == null || transaction.type() == query.type())
                .filter(transaction -> query.category() == null
                        || transaction.categoryName().equalsIgnoreCase(query.category()))
                .sorted(Comparator.comparing(Transaction::date).reversed().thenComparing(Transaction::id))
                .toList();
    }
}
