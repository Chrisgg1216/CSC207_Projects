package usecase.add_transaction;

public interface AddTransactionInputBoundary {
    void execute(AddTransactionInputData input);

    /** Try to obtain a quote for an existing pending transaction. */
    void retryConversion(String transactionId);

    /** Load the transaction list when the screen opens or Refresh is selected. */
    void refresh();
}
