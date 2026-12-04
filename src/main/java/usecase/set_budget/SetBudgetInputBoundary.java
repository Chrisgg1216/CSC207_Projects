package usecase.set_budget;

import entity.Money;

import java.math.BigDecimal;
import java.time.YearMonth;

public interface SetBudgetInputBoundary {

    void execute(SetBudgetInputData inputData);

    void edit(String categoryName, YearMonth month, Money currentLimit, BigDecimal amount);

    void delete(String categoryName, YearMonth month, Money currentLimit);

    void undo();
}
