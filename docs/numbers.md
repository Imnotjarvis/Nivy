# One rule per number

- **No exchange rate:** a total leaves out an amount it can't convert, counting it as 0. Never
  add amounts in different currencies (`ExchangeUseCase`'s documentation). Once rates have been
  downloaded, whatever started it, a page with totals on screen loads again
  (`DataWriteEvent.ExchangeRatesChanged`), and keeps what's typed or picked on it, and its place.
- **An amount with no currency of its own** is in the base currency: a budget's, the salary, what's
  set aside, and a loan's or its record's without an account. `BaseCurrencyAmountsUseCase` converts
  them when that currency changes, in Settings, at the first start or with an import that brings
  another, and a loan's when its account is deleted; a new one goes there. What the import brings is
  in its currency already, and stays as it is. With no rate kept for a change of currency it
  downloads them first; with none to be had the numbers stay as they are, and a message says so,
  with the two currencies. At the first start another currency chosen meanwhile takes its place: the
  last one is the wallet's. After an import, Back stops the change there, and asks before it deletes
  what came in.
- **An exchange rate set by hand** stays until a person changes or removes it: a download never
  replaces it (`SyncExchangeRatesUseCase`). When the base currency changes, all of them carry over
  to the new one, worth the same and still set by hand, and leave the old one
  (`BaseCurrencyAmountsUseCase`); with no rate between the two they stay where they are, for when that
  one is back. One going "Back to the market rate" is there until the market's rates are downloaded:
  with none to be had, its currency would be without.
- **An account nobody chose a currency for** at the first start, a starter one or one of a CSV file
  that doesn't say, takes the base currency chosen on the next page, and again if it's changed
  there, until the account is edited (`OnboardingViewModel`), whatever import fails in between. Its
  amounts stay: it's a correction, not a conversion.
- **The day a planned payment counts on:** its due day, however late it's paid, by a tap or by
  itself, so that it counts in the month it was planned for; paid before then, the day it's paid.
  With a credit card, it's the day the card charges that purchase
  (`DueTransactionsUseCase.settle`). It holds before it's paid too: what sums what's due by month or
  by day asks `CountedDueUseCase`, or `CreditCardChargeUseCase.oncePaid` for an account's next days,
  which date each payment as it will be once paid on its due day. A transfer into investments counts
  in the month it's made or due. A list of what's due, as Upcoming or Coming up, keeps the due day;
  Bills still due, in Budgets, has each bill where its total counts it.
- **What a repeating plan has planned:** its payments up to the date it remembers (`plannedUntil`).
  One gone from before then was paid, skipped, deleted or moved to another day, which leaves no trace
  of it, so it isn't planned again (`PlannedPaymentsGenerator`). Paid, skipped, deleted from its page,
  or gone with an account it was moved to, one is the same to its plan (`DueTransactionsUseCase`): the
  next is planned after it, and a plan with nothing left to pay, as one paid once, goes. One changed
  to one time has a payment on its day, unless that day's is paid. An end brought forward takes the
  payments after it away and forgets their dates, so that they come back if it moves on again: one
  moved to another day is taken for the nearest date with none. A day with a payment made isn't
  planned again, whatever the hour: a start picked again is at noon. Nor does one paid or skipped
  come back as the start moves, or the plan repeats more or less often: the next is more than half
  the shorter interval after the last. With November's paid on the 1st, a start moved from June 1 to
  June 5 has December 5 next, and one moved to May 28 November 28. A plan moved to a later day and
  repeating as often has nothing due that wasn't, as an automatic one would pay it at once, unless
  the start picked is itself after that half; one made weekly on November 15 goes on from the 16th.
  A start still to come has its payment even if the one before it was skipped, and a month after the
  last one paid is enough for it: an insurance paid on July 10 can start again on January 5. With
  none of its dates handled, as after a start moved ahead or a plan made one-time, it goes on after
  the last payment made, and one skipped since then comes back, as it left no trace.
- **A planned payment changed by hand:** what was changed on its page stays when its plan is saved,
  and the rest follows the plan: each field is compared with what the plan gave it, the account and
  its card as one (`PlannedPaymentsGenerator`). So a plan and its payments change in one database
  transaction. A plan saved as it was changes none of them. A backup restored over the wallet
  changes the payments planned since it was made the same way (`onBackupPlan`).
- **What a planned transfer into another currency brings:** the planned amount is an estimate, at
  the rate of the day it was planned. Paid, from a list or by itself, it brings what the day's rate
  makes of it (`DueTransactionsUseCase`), so its page opens at that rate too (`RateCard`) and saves
  what it shows: paid there, a rate typed since it opened wins. With no rate to be had, the estimate
  shows but nothing is paid at it, nor copied: it stays due, one that adds itself waits, and a tap
  says that it needs a rate (`UserWrites.pay`), which its page takes. Between accounts by now in one
  currency, one still to pay brings what leaves (`TransactionMapper`).
- **A payment read from a notification:** it's added once, whatever tells of it: the same
  notification again, a wallet's and the bank's, one entered by hand or a planned one. The rules are
  `NotificationDecisions` (`shared:domain`), and what they keep out is listed with why, to be added by
  a tap: so is what can be another payment or the same. One transaction and what's kept of its
  notification change together, one payment at a time (`DatabaseTransaction`). What it's paid from is
  what the surest of those that told of it says, whichever told first (`Sources`): a card that a
  person gave an account, then the bank's own app, then the wallet, whose account is only where its
  payments start. A wallet's card starts on the account of the bank that told of its last payment
  too. When a wallet calls the card a credit card, as its owner named it, it's the account's credit
  card, if it has only one; a debit one is the account itself. A payment that a person moved, or put
  on a credit card, stays there: where Nivy put it is kept with it. A payment gets the title and
  category that the last one from its shop has by then, however the person changed them
  (`KnownShops`). What comes in from there is kept apart from what's paid, and PayPal's own name is
  no shop's. What's still to be paid and what was spent in all, over a month or a day, are no
  payment, but what a bank says of either after a payment leaves it one, and so does a word that it
  was made ("approved and will be taken"). "Payment of 12.50 € at Lidl" tells of one too, whatever
  offer comes after it; when what comes after says that it's still to be charged, or due, it's
  listed, not added. One cancelled, refused or expired is no payment, nor is a request or a bill
  that someone sent. The cashback a purchase brought is money in, of its own amount, and a purchase
  that only mentions it stays one. A payment's own code, "authorisation code 123456", isn't one to
  type, unless the text says so. An amount in a shop's name ("TUTTO A 1 EURO") isn't what was paid
  there, when the notification says that too. A sign or a code that says whose dollars they are
  counts (`HK$500.00`, `$20.00 CAD`): only a `$` alone can be the account's.
- **Loan progress:** `Loan.progress(records)`, for the loans list and the loan's page alike.
  Interest records stay out of the loan's total.
- **A loan's account given another currency:** what its payments count for is worked out again at the
  rate, in the account's own database transaction (`LoanTransactionsUseCase.saveAccount`); with none
  to be had the account stays as it was, and a message names the currency to add a rate for, never the
  main one, which needs none (`NoLoanExchangeRate.sayWhy`). A loan's own transaction can be made a
  transfer: it then stays one, and the loan stays borrowed or lent.
- **An account's balance:** the database sums it (`TransactionDao.balance`). For balances at many
  times, as Balance's month and Trends draw, `AccountBalanceUseCase.balances` adds up what moved
  them, read once (`TransactionDao.balanceChanges`): both queries count by the same SQL, and their
  copy in `FakeTransactionDao` passes the same `BalanceCases` as they do. An investment's, once a
  value was entered, is that value and what moved since, always from `balanceChanges`, so that the
  balance and the cash count the same moves.
- **What's planned in the balance:** what `CountedDueUseCase.balanceMoves` says it moves the balance
  by, as the balance counts it once it's paid: the incomes and expenses of the accounts in it, and
  the transfers that leave them for another account, at what's sent, or reach them from one, at what
  arrives. A transfer on a card leaves on the day the card charges it and arrives on its due day;
  one due before the month and charged in it arrives as the month starts, so that between two
  accounts in the balance it comes to nothing. By the end of a period that's over, nothing is
  planned. Balance's after planned payments, its month's days ahead, outlook and Fixed, the page
  Fixed opens, Insights' balance ahead and the simulator all ask there; Coming up lists every
  account's.
- **What a card has charged:** a card's new charge or closing day leaves it on its day, and dates
  again only what the card is still to charge, as those days have it, a day gone by too, in the
  card's own database transaction (`AccountCardsUseCase`). A purchase edited after that keeps its
  day too, which its page shows, until the person changes the day it was made, its card, its type or
  the month it's charged in: it's then dated by the card's days as they are, and so is a copy of it.
  One saved again with its loan keeps it too (`LoanTransactionsUseCase`).
  A card removed leaves what it paid on the day it's charged, and a transfer keeps when it was made
  too, from when the account it went to has the money (`CreditCardDao`), until the person
  changes its day, its card or its type.
- **A category's page opened from a total:** it counts the accounts that total counts, in the
  month before and in what's due too: from Expenses those in the balance, from a budget the
  budget's own, however few of them paid. The page that opens it hands them over
  (`TransactionsScreen.accountIdFilterList`), or none where it counts every account, as Categories.
  A search's or a report's transactions are of no one period: Expenses and Income opened from them
  have no month bar and no month before. A category's page opened from those has no month bar, no
  chart and nothing due (`TransactionsScreen.withoutPeriod`): only its total, its tiles and its
  list, which says "They were changed or deleted" once none is left.
- **The usual pay in What if:** each income counts once, whether it was entered by hand or planned
  (`usualMonths`). Beside what's planned comes the past's median month of what was entered by hand,
  without the incomes that are planned by now. In a month its plan didn't pay it in, a planned
  income is the one nearest to what it brings, on any account and in any currency, if the smaller
  of the two is at least three quarters of the other in the median month; or all that was entered
  by hand, if that's nearer and what it brings, or all the plans do, is the same within a twentieth
  (a pay that came in parts). Plans that find none are tried together (one pay planned as two),
  then, each alone or else all of them, against all that's left, which they are if they bring three
  quarters of it or more but not twice as much (a better job). Any other is new, as a side job, a
  rent received or a yearly income, and adds to the rest. One that comes every other month is looked
  for only in the months that have one like it. A plan takes its income's place for good, from the
  month it starts in; until the second of two that are one pay starts, the first takes its own
  part's. What a repeating plan brought before it ended isn't usual pay beside a planned income, so
  a lower pay planned after another comes in alone, unless as much has come in by hand since, for
  three months or more. The rest of the running month goes by it too, and so do Trends' What if and
  an answer's.
- **What a simulation comes to:** how much more or less there is without it, by a month, is what its
  items pay and bring until then (`withoutRow`), never the distance to the likely end, which moves
  with each day's draws.
- **The month before a page's:** `monthBefore` (`shared:ui:components`) has it for Expenses, Income,
  a category's page and Balance's Compared with and categories alike: that month's own days, from
  the day months start on, a day past a month's end being its last. All of them count once the
  page's month is finished, however many days each has, and while it runs those up to the day as far
  into them as today, or all of them where it has no such day: Balance then says where the spending
  is heading instead, while it can. What Balance lends an answer is compared as its page says
  (`Pace.comparedTo`). A range of days, as a budget's page gives a category's its month, has the one
  before it (`periodBefore`): as many months, each its own days, where it's whole months, else as
  many days, up to the day as far into them, finished or not.
- **Transfers in a total:** a report's totals count them by its own switch, and its months as they
  do, an account's by the setting for accounts. The page a total opens counts them when that total
  does, as what opens it says (`PieChartStatisticScreen.treatTransfersAsIncomeExpense`), and never
  asks the setting itself.
- **Many amounts in the base currency:** `BaseCurrencyRates`, which reads each currency's rate
  once and leaves out what has no rate, as above.
- **Spending stats:** which purchases a habit tile counts, what's fixed, and which days are
  tracked or without spending are in `Spending.kt` (`shared:domain`). The Balance page's month
  and Trends both count by them; `MonthAndTrendsAgreeTest`, in `app`, puts one month through both.
  Balance's averages a day, of what's spent and of purchases, and its weekends against weekdays
  count the tracked days alone: those before the first paid transaction say nothing.
- **How long the balance lasts:** `runway` (`shared:domain`), for Balance's Your money lasts and
  Insights alike, at the average spending of the last 3 months (`monthlySpending`). A month that
  began before the first paid transaction isn't one of them (`trackedWhole`), so there's no figure
  until a month is tracked whole. Under a month it says "Less than a month".
- **What's paid but dated later in the month,** as a card's purchases are until it charges them,
  isn't spent yet: on Balance, what was spent, the categories and Flexible leave it out until its
  day. Where the spending is heading and the balances ahead have it on that day, and expect of what
  cards usually charge only what's beyond it. A card charges once a month, so what one charged in
  the month up to a day isn't expected again by then: a usual bill counts once, before it's charged
  and after. Fixed, and the page it opens, has its bills with those still due, so paying one changes
  neither.
- **A range with only a first day** ends today, or on that day when it's still to come, in Balance's
  header as in its panels (`lastMoment`).
- **The transactions behind a figure:** a tap on an amount of Trends or Balance lists what it counts,
  and they come to it: the amount says it as a `Figure` (its kind, its dates, its categories), which
  counts by `Spending.kt`'s rules, and `FigureTransactionsUseCase` finds them. A new amount to tap is
  a `Figure` too, never a filter of its own; `MonthDetailLinksTest` and `TrendsUseCaseTest` hold
  each page's amounts against the transactions they open.
- **A budget over a period:** it allows its amount for each of the period's months, counted from
  the day months start on, a month the period only partly covers for the share of its days in it
  (`monthsIn`, `shared:domain`): 600.00 EUR for a 100.00 EUR budget from June to November. Budgets'
  range splits a period into the same months (`periodMonths`), but for those before the first
  recorded one, which nothing is known of: they're left out, on the tab and in a budget's page's
  chart. The last N and all time run to the running month's end, and all time starts on the first
  recorded one's first day, so that both months count whole.
- **A range's month that waits for its income,** as its own page says (`awaitsIncome`), has nothing
  left and isn't over until it comes in. Until then the tiles and the rows of Where the salary went
  don't count it, so that the rows and their shares still come to the salary, and a line under them
  says that nothing has come in yet. What it invested and set aside so far is in Buckets so far, and
  what it spent in Where it went.
- **Left a day:** a month's spending money still left, for each day still to come
  (`MonthSplit.leftADayWith`), for Budgets' tile, Home's line and the balance widget's, Balance's
  Spending money left and Insights alike. Where Budgets carries earlier months over, what they went
  over takes from it in full, and what they saved adds nothing: it's a cushion, not more to spend
  each day. Balance's panel counts what they went over in what's left, its bar and its forecast too,
  and says so in grey: "Counting 100.00 EUR over in Oct". An answer's salary split does the same, in
  the same words, at every share its slider stops at; the spending money left that Budgets lends an
  answer is drawn as its tab draws it. All but Budgets' own tab take it from `RunningMonthUseCase`:
  `LeftADayAgreesTest`, in `feature:budgets`, puts the same months through it and Budgets,
  `MonthDetailCarriedOverTest`, in `feature:balance`, through it and Balance, and
  `InsightsAndMonthAgreeTest`, in `app`, through Balance and what Insights sends.
- **What Insights sends:** `InsightsPayloadUseCase` (`shared:domain`) counts with the screens'
  shared code, never its own: the stats screens' paid transactions (`paidBetween`), amounts through
  `BaseCurrencyRates`, habits by `Spending.kt`, over the period and a bucket at a time as Trends
  counts a month's, budgets by `monthsIn`, and each one's spending a bucket at a time as Budgets
  counts it, the salary split by `RunningMonthUseCase`, with what's spent of its spending money,
  what earlier months went over, where they did, and what's left less both, loans by `openLoans`, as
  Loans' tiles are, how long the balance lasts by `runway`, the balance ahead to the month's last
  day as the Balance page's month counts it, with its lowest by Balance's `lowestAhead`, and the
  categories that changed the most over the 6 full months before this one by Trends'
  `categoryShifts`. What came in and went out is what the Balance page's month counts for Saved, a
  bucket's spending its fixed and chosen spending and a loan's money, and this month so far is its
  pace, against the month before by the same day;
  `InsightsAndMonthAgreeTest`, in `app`, puts the same months through Insights, the Balance page
  and Trends. It takes a range of days and a grouping, never a `TimePeriod`: the page turns its
  period into days with the app's range code, as every screen does. The period's figures go under
  `figures`, with each category's change from the second to last finished bucket to the last as a
  share of the change in spending; this month so far, the categories' changes over the months before
  it, the split, planned payments, the balance ahead, loans and the balance, the same whatever the
  period, go under `now`, with the day they're as of. A series says when its values are shares or
  counts, and a point is of its series' kind. It says how many accounts the totals count, and which
  currencies had no rate and counted as nothing (`BaseCurrencyRates.missing`).
- **A share of the salary set aside:** `setAsideAt` (`shared:domain`), for an answer's split and
  its slider alike: what it sets aside, the spending money it leaves, and what's left of that after
  what was spent and what earlier months went over, each to the cent.
