package adapter;

import entity.BudgetStatus;
import entity.Money;

import java.time.YearMonth;

/** A displayed budget and the limit the user saw when choosing an action. */
public record BudgetRow(String categoryName, YearMonth month, Money limit, BudgetStatus status, String text) {
    @Override
    public String toString() {
        return text;
    }
}
