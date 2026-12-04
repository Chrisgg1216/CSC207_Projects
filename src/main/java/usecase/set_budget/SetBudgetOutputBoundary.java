package usecase.set_budget;

public interface SetBudgetOutputBoundary {

    void prepareSuccessView(SetBudgetOutputData outputData);

    void prepareChangeView(String message, String undoLabel);

    void prepareFailView(String errorMessage);
}
