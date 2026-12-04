# Budgeting App (CSC207 project)

A Swing desktop app for **international students who spend in more than one currency**.
Record income and spending in CAD, USD or CNY, see each amount converted to CAD with a
dated reference rate from the Bank of Canada, set monthly budgets per category, and get a
warning when spending gets close to (or goes over) a limit.

Java 17+ / Maven / Swing. Built with Clean Architecture.

## Contents

1. [Run and test](#run-and-test)
2. [Features](#features)
3. [User stories](#user-stories)
4. [Use cases and owners](#use-cases-and-owners)
5. [Architecture](#architecture)
6. [Entities](#entities)
7. [Design patterns](#design-patterns)
8. [External API](#external-api)
9. [Accessibility](#accessibility)
10. [Data storage](#data-storage)
11. [Testing](#testing)
12. [Known limitations](#known-limitations)
13. [Team and contributions](#team-and-contributions)

## Run and test

1. Open `pom.xml` as a Maven project in IntelliJ (JDK 17 or newer).
2. Run `app.Launcher`. A window with four tabs opens: Transactions, Budget, Summary, Categories.
3. Run the tests with `mvn test` (or Maven's `test` lifecycle goal in IntelliJ).

To check the live exchange-rate call separately from the unit tests, run `app.ExchangeRateSmokeCheck`.

### Quick demo

1. **Transactions:** add a spending of 2650 CAD in Rent, then 50 USD in Transport. The list shows the
   original amount, the CAD reference amount, the rate, the quote date and the source.
2. **Budget:** pick Rent, set a limit of 3000, click **Set budget**. A line such as
   `[WARNING] Rent: 2650.00 of 3000.00 CAD used (88.3%), 350.00 left. Close to the limit.` appears.
3. Go back to **Transactions** and add another 100 CAD in Rent. The Budget tab updates by itself
   (**Refresh status** also works).
4. **Summary:** select the same year and month, then select **Spending** and **Rent**. Check that
   the totals and list show Rent spending only. **Export CSV…** exports the matching transactions.
5. Close and reopen the app: your data is still there.

## Features

- **Transactions:** add positive CAD, USD or CNY income or spending; each row shows the original
  amount, the CAD reference estimate, the quote date and source for foreign currency, the note
  and the pending-conversion status. Select a pending transaction and click **Retry conversion**
  to look up its original date again. A successful retry updates that record and the spending totals.
  Hover over a row to reveal **Delete**, or select the row and press Delete. **Undo delete** next to
  the status message restores the most recently deleted transaction during the current session.
- **Exchange rates:** Bank of Canada Valet historical quotes, using the quote on or before the
  transaction date. If no quote can be found, the transaction is saved as **PENDING CONVERSION** and
  is excluded from totals instead of being counted as zero.
- **Budget:** a monthly limit per category. The status of each category is `OK`, `WARNING` (80% up to
  and including 100% of the limit) or `OVER` (above 100%). The selected month refreshes automatically
  after a transaction is saved; **Refresh status** also updates it manually. Income and pending
  conversions are excluded from spending totals.
- **Dates:** click the calendar next to a transaction date to choose a day. In Budget and Summary,
  choose the month and year directly or use the arrows to move to the adjacent period.
- **Summary:** choose a month or **All months** for the selected year, then filter by type and category.
  The totals and the transaction list use the same filters. Pending conversions remain in the list
  and are flagged as excluded from the totals. A completed transaction or conversion refreshes the
  selected period automatically. **Refresh summary** also reads the latest saved ledger from disk.
- **Categories:** choose Income or Spending when creating a category. Transactions show the choices
  for their selected type, and Budget only offers spending categories. Renaming updates existing
  transactions and budgets, and unused categories can be deleted. Category names are unique without
  regard to case.
- **Local storage:** transactions, budgets and categories are saved to
  `~/.csc207-budget/ledger.json`. Reopening the app restores them. If the file cannot be read, the app
  shows an error before opening the ledger. Existing ledgers keep their recorded transactions and
  budgets. The first save with typed categories upgrades the ledger format to version 2.
- **CSV export:** in Summary, click **Export CSV…** to save the transactions matching the period and
  filters. The UTF-8 file includes original and CAD amounts, and the quote date. Rows waiting for conversion
  have a blank CAD amount and a `PENDING` status.

Not implemented yet: editing transactions, changing the base currency (it is CAD),
importing CSV.

## User stories

- **Transactions (Kevin Li):** As an international student who spends in several currencies,
  I want each purchase saved with its original amount and a dated CAD reference amount so that I
  understand what I really spent and keep the original record.
- **Budget (Chris Guo):** As a student on a tight budget, I want to set a monthly budget for each
  spending category and be warned when my spending gets close to the limit so that I can adjust my
  spending before I go over.
- **Budget, accessibility (Chris Guo):** As a user who is color-blind or uses a screen reader, I want
  budget status shown as text and a symbol, not only as a color, so that I never miss an overspending
  warning.
- **Summary and export (Su Pu):** As a student, I want to see my income, spending and category totals
  for a month, and export them to CSV, so that I can see where my money went and open the data in Excel.
- **Categories and storage (Su Pu):** As a student, I want to manage my own categories and keep my data
  when I close the app so that the budget matches how I spend and I don't have to re-enter anything.

## Use cases and owners

| Use case | Package | Owner |
| --- | --- | --- |
| AddTransaction (with exchange-rate lookup) | `usecase.add_transaction` | Kevin Li |
| SetBudget | `usecase.set_budget` | Chris Guo |
| CheckBudgetStatus (alerts) | `usecase.check_budget` | Chris Guo |
| GetMonthlySummary | `usecase.monthly_summary` | Su Pu |
| ManageCategories (add, rename, delete) | `usecase.manage_categories` | Su Pu |
| ExportCsv | `usecase.export_csv` | Su Pu |

Each use case has an Input Boundary, Interactor, Output Boundary and (where needed) Input and Output
Data, plus a Controller, Presenter and ViewModel in `adapter` and a Swing panel in `framework`.

## Architecture

We follow Clean Architecture. Source code depends only inward:

```mermaid
flowchart LR
    F["framework<br/>Swing panels, JSON storage,<br/>CSV writer, HTTP client"] --> A["adapter<br/>Controller, Presenter, ViewModel"]
    A --> U["usecase<br/>Interactors, boundaries, ports"]
    U --> E["entity<br/>Money, Transaction, Budget, ..."]
```

- `app/ApplicationBuilder` is the one place that creates every concrete class and connects them.
- Use cases depend on **port interfaces** in `usecase.port` (`TransactionDataAccess`,
  `BudgetDataAccess`, `CategoryDataAccess`, `ExchangeRateGateway`, `SpendingDataAccess`,
  `SpendingChangeNotifier`, ...). Storage, the HTTP client and the CSV writer implement them in `framework`.
- `ArchitectureRulesTest` fails the build if `entity`, `usecase` or `adapter` import Swing/AWT,
  `java.io`, `java.sql`, `java.net` or an outer layer.

See [the architecture guide](docs/ARCHITECTURE.md) for the package table and how to add a feature.

### Sequence: adding a transaction updates the Budget tab

```mermaid
sequenceDiagram
    participant V as TransactionsPanel
    participant C as TransactionController
    participant I as AddTransactionInteractor
    participant G as ExchangeRateGateway (Bank of Canada)
    participant S as TransactionDataAccess (ledger)
    participant B as SpendingEventBus
    participant P as BudgetPanel
    participant K as CheckBudgetInteractor
    V->>C: add(date, type, category, amount, currency, note)
    C->>I: execute(AddTransactionInputData)
    I->>G: findRate(currency, date)
    G-->>I: dated quote (or none = pending)
    I->>S: save(Transaction)
    I->>B: spendingChanged(month)
    B->>P: onSpendingChanged(month)
    P->>K: checkBudget(month) via BudgetController
    K-->>P: status lines via BudgetPresenter and BudgetViewModel
```

## Entities

```mermaid
classDiagram
    class Money { BigDecimal amount; String currency; add(); subtract(); compareTo(); isPositive() }
    class Category { String name; TransactionType type }
    class ExchangeRate { String currency; BigDecimal cadPerUnit; LocalDate observedDate; String source }
    class Transaction { String id; LocalDate date; TransactionType type; String categoryName; Money originalMoney; Optional~ExchangeRate~ exchangeRate; String note; convertedMoney() }
    class Budget { Category category; YearMonth month; Money limit }
    class BudgetStatus { <<enumeration>> OK; WARNING; OVER }
    class TransactionType { <<enumeration>> INCOME; SPENDING }
    Transaction --> Money
    Transaction --> ExchangeRate
    Transaction --> TransactionType
    Category --> TransactionType
    Budget --> Category
    Budget --> Money
```

Amounts and rates use `BigDecimal`. The app keeps the quote's precision and rounds the
converted CAD amount to two decimal places.
A converted CAD amount is a **reference estimate** and may differ from what a bank charged.

## Design patterns

- **Observer:** each ViewModel is observed by its panel through `PropertyChangeSupport`, and
  `SpendingChangeNotifier` / `SpendingEventBus` tell the Budget screen when a transaction changed
  spending. `AddTransactionInteractor` does not know who is listening.
- **Strategy:** use cases depend on interfaces whose implementations can be swapped, for example
  `ExchangeRateGateway` (Bank of Canada in the app, a fake in tests) and `TransactionDataAccess`
  (in memory in tests, the JSON ledger in the app).
- **Adapter:** `TransactionSpendingDataAccess` adapts `TransactionDataAccess` to the narrower
  `SpendingDataAccess` that the Budget use cases need.

## External API

**Bank of Canada Valet** (`https://www.bankofcanada.ca/valet/`), series `FXUSDCAD` and `FXCNYCAD`.

- The gateway asks for the 14 days up to the transaction date and uses the most recent quote on or
  before that date, so weekends and holidays use the previous business day. The quote date is saved
  with the transaction.
- Quotes are cached for the session. Network calls run off the Swing event thread.
- If the service is unreachable or has no quote, the transaction is saved as pending conversion.
- The live call has been run from the app (for example USD/CAD 1.4369 and CNY/CAD 0.2145 on
  2026-11-23 and 2026-11-24). Unit tests use a fake fetcher, so they do not need the network.

## Accessibility

- Budget status is written as a word plus a symbol (`[OK]`, `[WARNING]`, `[OVER]`), never only as a color.
- Input fields, lists and messages have accessible names and labels.
- Estimates are labeled as estimates, and pending conversions are shown explicitly, not hidden.
- Not yet tested with a screen reader.

## Data storage

All data is saved to `~/.csc207-budget/ledger.json` as one JSON file. Each save writes a complete
temporary file next to it and then replaces the ledger in one step, so an interrupted save does not leave
a half-written file. A lock file next to the ledger (`ledger.json.lock`) stops two running copies of
the app from saving at the same time. See [JsonLedgerStore](src/main/java/framework/JsonLedgerStore.java).

## Testing

`mvn test` runs the JUnit 5 suite, including calendar selection, annual totals and refresh across windows.

- use case tests with fakes (AddTransaction, SetBudget, CheckBudget, MonthlySummary, notifications),
- entity tests (`Money`, `Transaction`),
- presenter and Swing wiring tests, including category and summary filters,
- integration tests for retrying pending conversions, upgrading a legacy ledger and exporting filtered CSV,
- framework tests for the exchange-rate gateway, JSON ledger, CSV writer and event bus,
- `ArchitectureRulesTest`, which enforces the dependency rule.

No test needs the internet.

## Known limitations

- Base currency is CAD only; supported transaction currencies are CAD, USD and CNY.
- Transactions cannot be edited.
- There is no CSV import.
- Single-user, single-machine storage; no sync.
- Exchange rates are daily reference rates, not the rate a card issuer actually applied.

## Team and contributions

| Member | Main work |
| --- | --- |
| Chris Guo (`Chrisgg1216`) | Project skeleton and architecture, Budget (SetBudget, CheckBudgetStatus, alerts), Swing migration, automatic budget refresh |
| Kevin Li (`Siyuan-Kevin-Li`) | Transactions, Bank of Canada exchange-rate gateway, conversion retry and quote source, typed categories and Summary filters |
| Su Pu (`pusu3450`) | Monthly summary, JSON ledger storage, category management, CSV export |

Work was done on feature branches and merged through pull requests: #1 skeleton and Budget,
#2 Transactions and exchange rates, #3 Summary, #4 Swing migration, #5 Budget auto-refresh,
#6 ledger storage, categories and CSV export.

Per-person notes: [Kevin’s Transactions implementation and demo](PERSON_A_README.md) and
[Chris’s original Budget integration notes](PERSON_B_README.md).
