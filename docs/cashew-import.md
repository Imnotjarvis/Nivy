# Importing from Cashew

Cashew keeps everything in one SQLite database. Its Settings > Backups > "Export Cashew Data File"
writes that database as `cashew-<date>.sql`, and Import > Cashew reads it. Its CSV export holds
far less (no transfers' pairs, nothing planned, no loans or budgets): Import > CSV file reads it,
as any CSV.

The code is in `feature/import-data`: `CashewReader.kt` reads the tables, `CashewPlanner.kt` (with
`CashewLoans.kt` and `CashewBudgets.kt`) decides what comes over, `CashewAgain.kt` takes out of it
what's in Nivy already, and `ImportCashewUseCase` writes the rest in one database transaction: an
import that fails leaves the wallet as it was.

## What comes over

| Cashew | Nivy |
|---|---|
| Wallets | Accounts, with their currency, color and order. One named as an account of the same currency lands on it. |
| Categories | Categories, one per name: Cashew's income and expense categories of the same name become one. |
| Subcategories | A tag named after the subcategory, on the main category's transactions. |
| Paid transactions | Incomes and expenses, with their time, title and note. |
| Transfers (two balance corrections, paired) | One transfer, with what left and what arrived, so between currencies too. One still to come is a planned transfer. |
| Balance corrections, starting balances | Incomes and expenses titled "Adjust balance", as the app's own adjustment. |
| Subscriptions and repeating payments | A planned payment from the next occurrence to pay; the paid ones stay linked to it. |
| Upcoming payments | One-time planned payments; paid ones stay linked as a paid planned payment's. |
| Lent and borrowed amounts | Loans, with the transaction that moved the money. Collected or settled in full: a loan paid back by a record with no transaction, as Cashew keeps neither when nor where. |
| Long-term loans | Loans: the first amount lent or borrowed, then records for more, and for what was paid back. What's still to come of one is a planned payment, as any other. |
| Goals | A tag named after the goal, on its transactions. |
| Monthly spending budgets | Budgets, with their categories and wallets, in the base currency at Cashew's rates. |
| Exchange rates set by hand | Rates entered by hand, for the accounts' currencies, unless one is there already. |

Into a wallet without accounts, the import also takes Cashew's main currency as the base currency,
as restoring a backup takes the backup's: a budget, a salary or a loan the wallet has all the same
is converted.

## What doesn't, and is listed on the result page

- Transactions without an amount, not paid and not planned either, or of a wallet that isn't in the
  file.
- Planned payments with a custom repeat.
- Budgets other than monthly spending ones, their limits per category, and budgets in a currency
  without a rate. A loan payment in such a currency comes over, counted without a rate.
- What's in Nivy already (below).

Not imported, and not listed: shared budgets, scanner templates, the titles Cashew links to
categories, and its settings. Icons come over when Nivy has one of the same name or for the same
thing (`CashewLooks.kt`); emoji don't.

## Importing again

The same file again, or a newer one, brings only what's new in it. What's in Nivy already stays as
it is there, whatever changed in it since, in Nivy or in Cashew.

- Each row's id is made of Cashew's own key for it (`cashewId`), so the next import knows it. An
  account's and a category's is made of when Cashew made it too: the first ones have the same key in
  every Cashew. Renamed in Nivy, they still get what's new.
- Rows with other ids, as imports gave them at first, are known by what they hold: a transaction by
  its kind, time, amounts, accounts and title, a planned payment, a loan and a budget likewise. Each
  stands for one of Cashew's: two coffees alike are two. One edited in Nivy since comes over again.
- A planned payment paid in Cashew since is paid in Nivy, in the place of the one due there. One
  paid in Nivy isn't paid again.
- What was paid back since of a loan in Nivy is a record of it. An amount lent or borrowed that was
  collected or settled in full since stays open in Nivy, as its loan is there: it's closed by hand.
- What was deleted in Nivy comes over again: nothing is kept of it.

## Tests

The tests build real SQLite files with Cashew's tables (`CashewFile`, from the table definitions
in `src/test/resources/cashew/schema-*.sql`, written from Cashew's own schema dumps) and read them
with JDBC, as the app reads them with Android's SQLite. A file from an older Cashew reads without
the columns it didn't have yet. The files write rows as Cashew does: its `skip_paid` is set on every
ordinary transaction, and only means skipped on a planned one that isn't paid.

When Cashew's schema changes, add its tables as `schema-<version>.sql` and read a file of it in
`CashewReaderTest`.
