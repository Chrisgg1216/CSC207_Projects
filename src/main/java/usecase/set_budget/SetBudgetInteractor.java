package usecase.set_budget;

import entity.Budget;
import entity.Money;
import entity.TransactionType;
import usecase.port.BudgetDataAccess;
import usecase.port.CategoryDataAccess;
import usecase.port.LedgerAccessException;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Sets, edits, and deletes monthly category limits. Remembers the last reversible change. */
public class SetBudgetInteractor implements SetBudgetInputBoundary {

    private final BudgetDataAccess budgets;
    private final CategoryDataAccess categories;
    private final SetBudgetOutputBoundary presenter;
    private Change lastChange;

    private record Change(String category, YearMonth month, Money before, Money after) {
        String description() {
            return category + " for " + month;
        }
    }

    public SetBudgetInteractor(BudgetDataAccess budgets,
                               CategoryDataAccess categories,
                               SetBudgetOutputBoundary presenter) {
        this.budgets = budgets;
        this.categories = categories;
        this.presenter = presenter;
    }

    @Override
    public void execute(SetBudgetInputData input) {
        String categoryName = input.getCategoryName();
        if (categoryName == null || categoryName.isBlank()) {
            presenter.prepareFailView("Please choose a category.");
            return;
        }
        if (!categories.exists(categoryName.trim(), TransactionType.SPENDING)) {
            presenter.prepareFailView("Category \"" + categoryName.trim() + "\" does not exist.");
            return;
        }
        if (input.getMonth() == null) {
            presenter.prepareFailView("Please choose a month.");
            return;
        }
        Money limit = validateLimit(input.getLimit(), input.getCurrency());
        if (limit == null) {
            return;
        }

        String name = categoryName.trim();
        Money previous = budgets.find(name, input.getMonth()).map(Budget::getLimit).orElse(null);
        Change change = new Change(name, input.getMonth(), previous, limit);
        if (apply(change)) {
            if (previous != null && !previous.equals(limit)) {
                lastChange = change;
            } else if (previous == null && lastChange != null && lastChange.after() == null
                    && lastChange.month().equals(change.month()) && lastChange.category().equalsIgnoreCase(name)) {
                lastChange = null;
            }
            presenter.prepareSuccessView(new SetBudgetOutputData(
                    name, input.getMonth(), limit, previous != null, undoLabel()));
        }
    }

    @Override
    public void edit(String categoryName, YearMonth month, Money currentLimit, BigDecimal amount) {
        Money limit = validateLimit(amount, currentLimit.getCurrency());
        if (limit == null) {
            return;
        }
        Change change = new Change(categoryName, month, currentLimit, limit);
        if (apply(change)) {
            if (!limit.equals(currentLimit)) {
                lastChange = change;
            }
            presenter.prepareChangeView("Budget limit for " + change.description() + " is " + limit + ".", undoLabel());
        }
    }

    @Override
    public void delete(String categoryName, YearMonth month, Money currentLimit) {
        Change change = new Change(categoryName, month, currentLimit, null);
        if (apply(change)) {
            lastChange = change;
            presenter.prepareChangeView("Budget deleted: " + change.description() + ".", undoLabel());
        }
    }

    @Override
    public void undo() {
        if (lastChange == null) {
            return;
        }
        Change undo = new Change(lastChange.category(), lastChange.month(), lastChange.after(), lastChange.before());
        if (apply(undo)) {
            String message = lastChange.after() == null ? "Budget restored: " : "Budget edit undone: ";
            lastChange = null;
            presenter.prepareChangeView(message + undo.description() + ".", "");
        }
    }

    private String undoLabel() {
        if (lastChange == null) {
            return "";
        }
        return lastChange.after() == null ? "Undo delete" : "Undo edit";
    }

    private boolean apply(Change change) {
        try {
            if (budgets.changeLimit(change.category(), change.month(), change.before(), change.after())) {
                return true;
            }
            presenter.prepareFailView("The budget changed. Refresh status and try again.");
        } catch (LedgerAccessException ex) {
            presenter.prepareFailView(ex.getMessage());
        }
        return false;
    }

    private Money validateLimit(BigDecimal amount, String currency) {
        if (amount == null || amount.signum() <= 0) {
            presenter.prepareFailView("The limit must be a number greater than zero.");
            return null;
        }
        if (currency == null || currency.isBlank()) {
            presenter.prepareFailView("No base currency is set.");
            return null;
        }
        Money limit = new Money(amount, currency);
        if (!limit.isPositive()) {
            presenter.prepareFailView("The limit must be at least 0.01.");
            return null;
        }
        return limit;
    }
}
