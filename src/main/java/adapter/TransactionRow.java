package adapter;

import entity.Transaction;

import java.util.Optional;

/** Display fields shared by the Transactions and Summary screens. */
public record TransactionRow(String id, String date, String type, String category, String amount,
                             String currency, Optional<Quote> quote, String note) {
    public record Quote(String cadAmount, String rate, String date, String source) { }

    static TransactionRow from(Transaction transaction) {
        var quote = transaction.exchangeRate().map(rate -> new Quote(
                transaction.convertedMoney().orElseThrow().getAmount().toPlainString(),
                rate.cadPerUnit().toPlainString(), rate.observedDate().toString(),
                rate.currency().equals("CAD") ? "" : rate.source()));
        return new TransactionRow(transaction.id(), transaction.date().toString(), transaction.type().name(),
                transaction.categoryName(), transaction.originalMoney().getAmount().toPlainString(),
                transaction.originalMoney().getCurrency(), quote, transaction.note());
    }

    public boolean pending() {
        return quote.isEmpty();
    }

    public String text() {
        String conversion = quote.map(value -> value.cadAmount() + " CAD (reference; rate "
                + value.rate() + ", " + value.date()
                + (value.source().isEmpty() ? "" : "; " + value.source()) + ")")
                .orElse("[PENDING CONVERSION]");
        return date + " | " + type + " | " + category + " | " + amount + " " + currency
                + " → " + conversion + (note.isEmpty() ? "" : " | " + note);
    }
}
