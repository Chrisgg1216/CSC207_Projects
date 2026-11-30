# Person A — Transactions (Kevin Li)

## User story and use case

As a user spending in multiple currencies, I want to record income and spending
with a dated CAD reference amount so I can see each transaction and track my
monthly category budgets.

Use case: AddTransaction. Input: transaction date, income/spending type, existing
category for the selected type, positive amount (at most 2 decimal places), CAD/USD/CNY, optional note.
Preconditions: the app is running; a category is available. Main flow: validate,
obtain a quote if needed, save one transaction, present the updated list. CAD
uses identity conversion. Unsupported currency/invalid input is rejected without
saving. Missing or failed foreign quotes save a pending transaction; pending
amounts are not included in budget spending. Postcondition: a successful record
is saved in the shared JSON ledger. To retry a pending conversion, select the
original transaction and click **Retry conversion**. A successful retry attaches
a quote to the same record and notifies Budget. If a quote is still unavailable,
the pending record stays in the ledger and the view explains why the retry failed.

## Implementation / interfaces

`TransactionsPanel → TransactionController → AddTransactionInteractor →
TransactionDataAccess / ExchangeRateGateway → TransactionPresenter →
TransactionViewModel → TransactionsPanel`.

- `entity`: Transaction, TransactionType, ExchangeRate; reuses existing Money.
- `usecase/add_transaction`: boundaries, input/output data and Interactor.
- `usecase/port/TransactionDataAccess`: save, list and attach a quote to a pending transaction.
- `framework/JsonLedgerStore`: persists transactions and historical quotes.
- `framework/TransactionSpendingDataAccess`: implements the existing Budget
  port, filtering month, category, spending type and completed conversion.
- `framework/BankOfCanadaExchangeRateGateway`: bounded HTTP timeouts, JSON
  parsing, in-session successful-quote cache, latest valid observation within
  the 14 calendar days ending on the requested date (never a future quote).
- `app/ApplicationBuilder`: one ledger instance used by Transactions, Budget,
  Summary and Categories.

The UI captures inputs on the Swing event thread, performs saving/HTTP on a background
Task, disables duplicate submission while working and updates controls on the
Swing event thread. Inner packages do not import Swing/HTTP/file libraries.

## API evidence

Official docs: https://www.bankofcanada.ca/valet/docs/
Rate information: https://www.bankofcanada.ca/rates/exchange/daily-exchange-rates-/

Live Java calls verified on 2026-11-19 using `app.ExchangeRateSmokeCheck 2026-11-19`:

```text
USD → CAD | requested 2026-11-19 | observed 2026-11-19 | rate 1.4317 | Bank of Canada
CNY → CAD | requested 2026-11-19 | observed 2026-11-19 | rate 0.2148 | Bank of Canada
```

These are reference estimates, not card settlement rates. No API key is needed.
The check makes real network calls and exits unsuccessfully if either currency
has no quote or cannot be retrieved. Ordinary unit tests use injected fake
responses and do not rely on the service being online.

## Tests

`mvn test`: 74 tests passed, 0 failures/errors/skips on 2026-11-19, including the
original 46 tests and 28 added cases. Coverage includes full controller →
Interactor → repository → Presenter flow, Budget integration, decimal rounding,
invalid inputs, month/category/type filtering, pending conversions, weekend and
out-of-range quotes, caching, empty/malformed responses and network failures.

## TA demo

1. Run `app.Launcher`; select Food, SPENDING, CAD, amount 30, today's date; Add.
2. Switch to INCOME, select Salary and add CAD 100 in the same month.
3. Open Budget; set Food limit 100 for the same month. Spending should be 30,
   remaining 70; income must not inflate spending.
4. Return to Transactions and add a 50 USD SPENDING transaction in Food for the
   same month. Show the original amount, CAD estimate, quote date and source.
5. Return to Budget. The Food total should be 30 CAD plus the displayed CAD
   estimate. If that takes the total above 100 CAD, the status shows OVER.
6. Submit invalid amount text: show validation and no extra transaction.
7. For a reproducible failed-API case, show `apiFailureSavesPendingInsteadOfFakeZero`
   in AddTransactionInteractorTest. This is fake-response evidence, separate from
   the real successful API demonstration above.

## Limits and handoff

Transactions support adding and retrying a pending conversion. Editing and
deleting transactions and changing the CAD base currency remain future work.
Transactions, budgets and categories are saved by the shared JSON ledger.

GitHub evidence:
- Transactions PR: https://github.com/Chrisgg1216/CSC207_Projects/pull/2
- Teammate PR review (with reproduced validation issue):
  https://github.com/Chrisgg1216/CSC207_Projects/pull/1#pullrequestreview-5985399978

The remaining personal step is to understand and demonstrate this use case to
your TA. Team members must supply their own code/PR/review evidence; this work
does not establish their individual milestone completion.
