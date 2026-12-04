package usecase.port;

import entity.Budget;
import entity.Money;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** Storage port for monthly budgets. */
public interface BudgetDataAccess {

    /** Saves the budget, replacing any budget for the same category and month. */
    void save(Budget budget);

    /** Changes a budget only if the stored limit matches expected. A null limit denotes absence. */
    boolean changeLimit(String categoryName, YearMonth month, Money expected, Money replacement);

    Optional<Budget> find(String categoryName, YearMonth month);

    List<Budget> findByMonth(YearMonth month);
}
