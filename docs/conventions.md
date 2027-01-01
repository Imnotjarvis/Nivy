# Conventions

How the code is laid out, and the rules the checks enforce or that keep numbers consistent.

## Modules

`app` → `feature/*` → `widget/*` → `shared:ui:components` → `shared:ui:navigation` →
`shared:ui:core` → `shared:domain` → `shared:data:core` → `shared:data:model` → `shared:base`.
A module only depends on those to its right, and features don't depend on each other, with two
exceptions:
- `feature:main` shows `feature:home` and `feature:accounts` as two of its four tabs; `app` hands
  it the other two, Budgets and Trends.
- `feature:import-data` uses `feature:onboarding`'s view model: an import made during onboarding
  finishes it, or is skipped.

The rules are in the root `build.gradle.kts`, checked by `./gradlew :assertModuleGraph`, and
allow only these two links.

`widget:look` holds what the home screen widgets share: their colors and corners, text in the app's
font, the buttons that add a transaction, what the settings choose of all that (`WidgetLook`), and
what a widget needs of the app (`widgetNeeds`). By the same rules a widget depends on no other
widget module but this one, and this one on none.

What the tests of several modules share is in modules of its own, never among the app's code:
`shared:base-testing`, `shared:data:model-testing`, `shared:data:core-testing` and
`shared:ui:testing`. Only tests depend on them, and they on each other, which the same rules check,
so none of it is in the app.

`shared:payment-reader`, which reads the notifications of the banks and wallets the person chose,
depends on no other module; the rest gets it through `shared:domain`. It runs in a process of its
own, `:reader`, which the app's manifest keeps offline, and hands over the payment alone, never a
notification's title or text (`Handover`). `StaysOfflineTest`, and `PaymentReaderProcessTest` in
`app`, hold it to that. The main process takes it in at `PaymentHandover`, which can be the first
thing that starts it: whatever that call uses reads the settings itself, as nothing a screen sets is
set then.

## Where code goes

- **Data access:** repositories in `shared:data:core` (`com.nivy.data.repository`), over Room's
  DAOs.
- **Logic:** use cases, `<Name>UseCase` classes with named suspend functions, in
  `com.nivy.domain.usecase.<area>` (shared) or in a feature's own `usecase` package. A use case
  takes `DispatchersProvider` rather than using `Dispatchers.IO` itself, so tests run it on
  `TestDispatchersProvider`. The older `*Act` classes are gone; don't bring the pattern back.
- **Writes:** a change of several rows is one database transaction, `DatabaseTransaction.run { }`,
  in the use case or repository that makes it: cut short, none of it stays.
- **Screens:** a `ComposeViewModel` per screen, its state and events next to it. One of a screen
  that isn't legacy (`isLegacy`) is cleared as the screen is left, or covered by another page,
  except where the screen says it stays (`keptWhileCovered`), as Insights does, whose answer may
  still be on its way: it's then cleared only once the page is left for good (`KeptPages`).
- **UI pieces:** a dialog or component that one feature uses lives in that feature;
  `shared:ui:components` holds what two or more use.

## Names that stay Ivy Wallet's

The code is in `com.nivy`, but what a phone stores by name keeps the name Ivy Wallet gave it, or
an update would lose it: the app ID (`com.ivy.wallet.offline`), the database, DataStore and
preferences file names, the add-transaction intent action, and the six classes the system finds by
class name (`RootActivity`, `PaymentTileService`, the three widget receivers and
`TransactionReminderWorker`). The manifest writes those classes' names in full.

`com.nivy.paymentreader.PaymentListener` is Nivy's own, and stays too: Android keeps the access to
notifications a person gave under that name, so another name or package would lose it.

## The app icon

Nivy's mark is an N drawn as one chart line that ends on a dot; every drawable that shows it uses
the same points. The launcher icon is the mark in white on `nivy_icon` (#6866D4, the accent's
lighter tone: 4.4:1 on a black wallpaper, 4.7:1 on a white one), as vectors in `app/src/main`; the
mark is its monochrome layer too, for themed icons. The debug build, which installs beside Nivy as
an app of its own, shows it on graphite (`app/src/debug`). Where the app starts, the mark stands
alone in `nivy_icon`, 96 dp tall, the size the welcome screen's logo starts at. Notifications and
the quick settings tile show it at 24 dp (`ic_nivy_mark`), in the color Android gives them. In
Insights it signs what Nivy says (`AnswerMark`), in the accent, or in grey where no answer came or
one broke off, and draws itself while one is on its way.

## Icons

The app's own icons are one set, [Lucide](https://lucide.dev): a 24 dp grid and lines 2 dp wide
with round ends. Each is a file in `shared:ui:core` that names its drawing on its first line. A new
one comes from Lucide too, never from the icons picked for accounts, categories and loans
(`ic_custom_*`, `ic_vue_*`), which are drawn in their own style. `OwnIconsTest` checks every file.

`NivyIcon` draws them at one of `IconSize`'s four sizes, never at one set by hand: 24 dp alone, as
in a round button, a tab, a menu or Settings; 20 dp beside a text, as in a button, a chip or a
field; 16 dp in a small label; and 48 dp on an empty page, whose drawing (`_l`) has thinner lines.
One that looks smaller than those around it gives way to another drawing, as
`SettingsIconsLayoutTest` asks of Settings', instead of being drawn bigger. On a home screen widget
`WidgetGlyph` draws them, at the same sizes, or smaller where the add widget has no room for that
(Home screen widgets, below).

## One rule per number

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
  copy in `FakeTransactionDao` passes the same `BalanceCases` as they do.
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
- **Transfers in a total:** a report's totals count them by its own switch, an account's by the
  setting for accounts. The page a total opens counts them when that total does, as what opens it
  says (`PieChartStatisticScreen.treatTransfersAsIncomeExpense`), and never asks the setting itself.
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

## Insights

- **An answer, resting on the figures:** the model answers in its own words, a sentence at a time,
  each with what it's for (`AnswerRole`): the answer itself, up to three reasons, and what the
  question needs that the totals don't hold. The page shows the answer first, in bold, or without
  one what's missing, then the rest, five sentences at most, then its panels. An answer or a reason
  with nothing the phone writes in it, a figure, a name, a date or a formula, is left out, so the
  model can't answer from what it knows of other people's money, and so is any sentence with a
  placeholder the phone can't work out or a number the model came up with. The phone checks the
  figures, never whether one sentence follows from another: the instructions hold the model to that,
  to sentences that make sense without each other, and to the person's own figures. It says what the
  person could do only when they ask: without a question, and in a panel always, a line with a word
  of advice ("should", "consider", "try to", "you could") is left out. Emoji, exclamation marks and
  final periods are taken out.
- **An answer or none, never both:** the page never says that something was left out. Where the
  answer itself is, the first sentence that passes leads in its place. With none that does there's
  no answer, whatever panels came: the phone asks once more by itself, and with none again the page
  says so (`NothingPassed`), or that the reply couldn't be read (`Unreadable`), and shows nothing
  else, and the question is back in its box. The model's own text is never shown.
- **The phone writes every number:** a sentence points at the payload's figures, by id
  (`{spending.total}`) or by a formula of ids: `{calc:...}` for an amount, `{calcPct:...}` for a
  share and `{calcCount:...}` for how many. The phone works each one out (`calc`, a parser of + - *
  / and brackets, never an evaluator of code) and writes it as the app writes numbers, an amount
  with `keptAmount`, on a line with its code. A number in a sentence's words is allowed only when a
  question of the chat holds it, however it was typed (`TypedNumbers`: "5,000", "5.000", "5 000",
  "5k" and "five thousand" are one), or as part of a name or a date in the payload ("Car 2", "Nov
  28"). One in words is checked from a hundred up, but where it's the whole that shares are of ("one
  hundred percent", "every hundred"). A number may be a percent only when it was typed as one, or
  bare beside one or right after it, as "And 30?" after "What if I set aside 20%?", and never when
  it was money. One spelled otherwise than the person typed it has the app's separators.
- **An answer comes as A2UI:** messages of version 0.9, one JSON object a line, that say which of
  Nivy's own parts to put together, never how they look: `Answer`, `Sentence`, `Panel`, `Figures`,
  `Flow`, `Bridge`, `Course`, `Hundred`, `Compare`, `Slider`, `Choice`, `Link` and `NivyPanel`, one
  of Nivy's whole panels. `InsightsPrompt.kt` teaches them, `scene/` reads them and `scene/draw/`
  draws them. Models get a bracket or a quote wrong now and then, so a reply is read part by part
  (`replyIn`), and one that doesn't read costs only itself. An answer is a sentence at least and
  four panels at most, one or two most of the time. A panel shows whole or not at all: with a value
  the phone can't work out, a chart whose parts don't come to their whole, or a name in it that
  doesn't pass, it's left out. Of the words a `Panel` has around its parts, a legend, a finding or a
  note that doesn't pass is dropped alone, and a title is left empty.
- **As it's written:** the answer comes as a stream. The page waits for the first sentence that
  passes, then shows each sentence and each panel once it's whole (`SceneReading`), never half of
  one, read by the rules the whole answer is read by. The question leaves its box as it's sent, for
  a bubble over the answer. A reply the model finished that comes to no answer is asked for once
  more by itself, the page still waiting (`Answering`). When no answer comes, or it breaks off, the
  question is back in its box, unless another was typed meanwhile, and the page says what happened,
  with Try again. Only whole answers are kept, and only they go with the next question. The model
  has 16,000 tokens, and may think for 3,200 of them, as one that thinks for longer may never write;
  one that takes no such limit is asked once more without it.
- **One question after another:** a question goes with those before it (`GoesAlong`): the chat's
  last 20, those over the same totals, by `totalsId`, with their answers, written again as the model
  wrote them, their sliders where they started (`writtenAgain`), and those over others, as of
  another period or another day, only in words, as their figures are gone. An answer can change a
  panel of one before it: the panel shows again, changed, under the new answer, and the earlier one
  stays as it was. The chat is kept as parts, formulas and the figures they point at (`SavedChat`),
  never as numbers already written, but for the words of Nivy's own panels in it, so a slider still
  works a month later, on the same totals. Clear, in the page's header, takes the chat off the page
  and the phone, with an Undo (`KeptChat`).
- **Formulas check what they measure:** each value in one is an amount, a share or a count
  (`Measure`). Only two of a kind add up or take away; a share scales an amount or a share, and a
  plain number any value; two of a kind divide into a share, or into how many times one goes in the
  other (5,000 at 600 a month is 8.3 months); and an amount over a count is an amount each. A `calc`
  has to come out as an amount, a `calcPct` as a share and a `calcCount` as a count. The plain
  numbers are those the chat's questions hold, and the amounts their sliders were left at: each
  scales a value, or is an amount or a count itself, and a percent is a share, as its fraction (0.4
  for 40%), or what that much more or less scales by (1.4 and 0.6), never an amount. Besides those,
  only 12, 52, 365 and 7, the calendar's, which scale an amount or a count; 1, the whole of a share;
  and, for the average of a sum, how many values it adds up. A count added to money, or a number the
  model came up with, can't be worked out, and its sentence is left out; so is one whose formula
  comes out below zero, as the words around it go the other way.
- **Sliders are worked out on the phone:** a `Slider` sets an amount the answer's formulas read
  (`{set.shopping}`), and everything that follows from it, sentences and charts, is worked out again
  at each stop, with nothing asked. It stops only where all that the answer shows can still be
  worked out, and nothing said in words turns below zero (`SliderStops`). With the slider not on the
  page, as its panel was left out, its amount is one the model came up with, and what reads it is
  left out. Where it's left is kept with the chat and goes with the next question, which says so
  under it: "Last 12 months, shopping a month at 120.00 EUR".
- **Sample answers are read, never typed:** the pictures' answers go through the reader from
  sentences and panels as a model writes them, over a sample payload, and a test checks their
  figures against ones worked out by hand, so a calculation that goes wrong can't move its own
  expected result.
- **Panels:** beside those a model puts together from parts, an answer can hold Nivy's own
  (`NivyPanel`), charts and rows, each of a kind in `PanelKind`: first those the model fills, by
  references to the payload that was sent, then those Nivy fills, from what's on the phone. Every
  kind has the same slots (a title, a finding and notes, then series, items, a highlight, a value
  set against, a month, a rate and a change), and those its kind doesn't use aren't read. A panel
  the model fills is left out for a kind not offered, a reference the payload sent doesn't hold, a
  value of the wrong measure, a bucket that isn't one, a rate no question of the chat holds, or more
  than its kind allows. Its words are held to a sentence's rules, 200 characters at most as shown
  and 600 as the model typed them, formulas and all, and a note that doesn't pass is dropped alone.
  Each value is one placeholder. A split with a share asked holds no words of the model's, whatever
  it wrote, as Nivy writes all of them. An answer keeps one `finding` at most. Kept, one of Nivy's
  panels has its names and its values, never an id, and one of parts has its ids with the totals
  they were written over (`SavedTotals`), so both read the same after categories change rank. Of
  Nivy's panels only the words stay as they were written; all else in the chat is written as it's
  drawn, in the number format chosen by then.
- **Panels Nivy fills:** a screen lends its own (`ScreenPanels`, in `shared:ui:components`, bound
  into Hilt's set): Trends, the Balance page, What if, Budgets and the account page. Each says,
  before the model is asked, which of its panels have something to show (`ReadyPanel`), and only
  those are offered. The model gives the kind and at most a month, or the change, the price and the
  floor to try; whatever else it writes there isn't read. The screen works the panel out from the
  phone's own rows with its page's code, and draws it with its page's chart, key and words, standing
  still, saying what it's of without the page around it. The answer keeps all it shows, as the
  screen's own data (`SavedPanel.data`), so it reads the same later, with "Today" as a date from the
  next day on; data that doesn't read, as another version's may not, leaves only that panel out. A
  panel with nothing to show for what the model gave, or the same as one before it, is dropped, and
  a screen that fails lends nothing: the answer, paid for by then, shows without it. The account
  page's panels are of one account each, never an archived one. An investment's value is the one an
  answer draws in its own way, by the month (`ValueLines`): its page has every update.
- **What the page draws:** a request offers a kind only with the data for it: a finding, tiles and
  rows always; bars over 2 to 37 buckets, or over 2 categories or more; shares when the period's
  spending is above zero, with 2 categories or more or with habits; budgets with a budget; the split
  and progress only with this month's split, which holds progress's goals; income beside spending,
  and what was saved, over 2 to 37 months or years with some of either, and the share of it saved
  with 3 whole ones that have a share; stacked spending over 2 to 37 buckets, with fixed or chosen
  spending or 2 categories or more; a budget's months over 2 to 37 of them; and income and spending
  added up over 2 buckets or more. The answer in words comes first, then each panel, in the answer's
  order: its title, its chart, its finding, its notes. The model is asked for 1 or 2. Tiles sit
  under their panel, as Budgets has them. A month cut short or still running is drawn as Budgets
  draws it, with its key, and is never a point of a line: a tile's, or the saved share's. A budget's
  month cut short is set against the share of its amount for its days, and this month against all of
  it, as on Budgets. Only what was saved, and its share, go below zero: a bars panel with a value
  below it is left out, and so is one with fewer than 2 values. Rows never cut a name, an amount or
  a note, at any text size: a value too wide to sit beside its name goes under it. The split with a
  share asked has a slider, which starts at that share and stops every 5% from 0% to 50%, or to the
  next 10% up from a share asked or today's above that, and at those two; the second bar, the rows
  and the sentence under them follow it, all in the phone's words. It changes only what the panel
  shows: nothing is asked, and it stays as it's left only while the page is open, where a `Slider`
  is kept with the chat.
- **The page is a chat:** what's asked and answered, over the box the next question is typed in,
  which stays at the foot, on the keyboard while it's typed. A question is in a bubble at the page's
  end, as wide as its longest line, in a tint of the accent, as what the person did: when it was
  asked over it, in grey, and under it what it was asked of, and where the sliders of the answer
  before were. Its answer has no bubble or panel: its words are on the page at the text's edge, then
  its panels, then Nivy's mark with the model that gave it, or in grey with what went wrong. While
  the model works the mark draws itself, beside what it's doing, and each sentence and panel comes
  in as a page does; with animations off nothing moves. A question sent comes to the top of the
  page, those before it scrolled away, and its answer is written under it, the page staying where it
  is. The chat is there again as the page opens, at its last question, and a line under the last
  answer says when it goes on from those before it. Of a long chat the page has the last 10 turns,
  and 10 more each time it's scrolled to their top. A link in an answer, there only where something
  was spent, opens another page over it, and the question goes on under that: Back finds it as it
  was, or answered. What the chat cost so far, every try counted, is by the arrow, in grey, as "This
  chat" over "0.003 USD": where larger text leaves it no room it goes under the period, and where
  the keyboard leaves no room for it there, it goes. With nothing asked yet the page has the mark,
  what it's for, and three questions to start from: a tap puts one in the box, and only the arrow
  sends.
- **What never leaves the phone:** transactions' titles, notes and tags, their exact times, and the
  names of accounts, loans and budgets (a budget goes by its categories' names, or as All spending).
  Categories go by their names. Nothing from before tracking started is sent. What's sent, which the
  question mark in the page's header opens, lists exactly what goes, built from the same payload
  object that's sent, and from the same `GoesAlong` for the questions before and the sliders. Of a
  panel Nivy fills, the request says only that there's something to show, never what: the kinds it
  offers are in its instructions, beside the payload. The key, the payload, the question and the
  answer are never logged; the OpenRouter client is its own `HttpClient`, with no logging.
- **The key:** the person's own OpenRouter key, kept on the phone only, sealed by a Keystore key
  (AES/GCM) in the app's DataStore. Backups leave it out, with the model and the chat, and Delete
  everything removes all three. Settings says whether a key is added, never any part of it, and
  under it what OpenRouter charged the key this month; a key that no longer opens, as on a new
  phone, is removed, to be added again.

### Adding a panel to answers

- **Its kind:** an entry in `PanelKind`, with its key, who fills it and the slots it uses, after the
  others of the same filler; and a line in `kindRules` (`InsightsPrompt.kt`) that tells the model
  what it shows and how to write its slots. The reader's checks of its slots follow from these.
- **One Nivy fills, from what's on the phone:** a `ScreenPanel` in its screen's `ScreenPanels`, made
  of a serializable class of all it draws and the composable that draws it; and, in `ready`, the
  function that takes that class from the page's own figures, null with nothing to show. The page
  and the answer share the chart, so a change to one is a change to both, an investment's value
  apart (`ValueLines`, `ValueGraphPanel`). A screen that lends none
  yet binds its `ScreenPanels` into the set, and joins `ScreenPanelsTest`, in `app`, which holds
  that each kind Nivy fills is lent by one screen.
- **One the model fills, from what's sent:** when it's offered (`hasDataFor`), how it's read into a
  `SavedPanel` (`PanelReader`, or `BucketPanelReader` for one over the buckets), and how it's drawn
  (`AnswerPanels.kt`, or `BucketPanels.kt`). A chart that a screen has already moves to
  `shared:ui:components`, for both.
- **A part the model puts together:** a line in the parts' rules (`InsightsPrompt.kt`), how it's read
  (`scene/`, into a `ScenePart`, whole or not at all), and how it's drawn (`scene/draw/`).
- **Its tests:** what it shows against the page's own figures or ones worked out by hand, when it's
  offered and when it's left out, what's kept read back, and its pictures in light, dark and minimal
  colors.

## Layout and copy

- **Edges:** blocks (cards, list rows, bars, the number keys) keep 16 dp from the screen's sides.
  Page text and the round buttons at a header's ends keep 24 dp, and so does everything else in a
  dialog: its title, labels, fields and controls, and what's chosen from in it, with the search bar
  over that; only currencies, as in Add rate, and the search over them keep a panel's 16. The pill
  bar is the exception: centered and 282 dp wide, so it's narrower than the panels around it, and
  its add menu ends where it does. A window too narrow for that leaves it 8 dp from each side, its
  tabs sharing what's left.
- **Spacing:** on the 4 dp grid, except a value that centers or aligns something exactly, and the
  pill bar's own sizes. A button has 18 dp before its icon, 10 to its words and 24 after them, or, with
  a × at its end, 18 after that; in one wider, as one across a page, they're in its middle. Under its
  last row, a page leaves 24 dp above the phone's navigation bar (`PageEnd`), or 96 where the tabs'
  bar or a main action floats over its foot (`BarRoom`).
- **Touch:** whatever can be tapped answers across 48 by 48 dp. Compose stretches a smaller
  control's reach to that on its own, as long as nothing else to tap is within it; a control with
  something to tap that close, or in a row that takes taps itself, is made 48 dp itself
  (`heightIn(min = 48.dp)`), as the add menu's Edit and a chosen category's Remove are. A link, on
  its own or in a sentence, is underlined, in the text's color, so it doesn't lean on the accent,
  which minimal colors don't have; an editor's amount, its one figure, has no line under it, and a
  tap on it brings up the number keys. A control that would do nothing, like search's × with nothing
  typed, isn't shown.
- **Corners:** one radius, the corner radius setting (`AppCornerRadius`), which every shape reads,
  on one curve, an iPhone's (`smoothCorners`): a side starts to bend a little before a quarter
  circle would, so a square block goes through a rounded square to a circle as its corners grow. A
  pill's ends stay half circles. A new shape comes from `NivyShapes.kt` or `smoothCorners`, never
  from a `RoundedCornerShape` or a `drawRoundRect` on the app's radius; a chart's marks, a few dp
  across, where the two are the same to the eye, are drawn as they come. A block close inside another
  one's corners, 8 dp in like a switch's selected half, the + in the pill bar or what's in the box
  of Insights' question, takes `nestedShape(inset)`: the radius less the gap, so the corners stay
  concentric. Further in, like a card's chips and buttons, it keeps the whole radius: less a wider
  gap, its corners would come out nearly square. Where the corners are too round for its arrow to
  follow, 48 dp across, the last row of Insights' box is further in: as far from their curve as from
  the sides. The home screen widgets take the radius too, from Android 12 (`WidgetCornerRadius`), on
  quarter circles, all Android draws there (Home screen widgets, below).
- **Outlines:** one, `SoftOutline`, 2 dp in the panels' color, around whatever can be tapped and
  isn't filled: a button, a chip, a choice that isn't chosen, a search bar, the month bar. It's
  faint on purpose: the words or the icon in it say what it is, and only what's chosen stands out.
  On a panel or a colored header, where it wouldn't show, a button is filled with the page's color
  (`surface`) instead, with no outline (`EditorChip` with `onPanel`); the second of two there is
  outlined in that color, as Budgets' Add a budget is. A stronger line is only for what can't be
  told without one: a box not ticked, a switch that's off, today in the calendar, a chart's marks,
  and, in the accent, a field while it's typed in or what it opens is open. The number keys have
  none. They're drawn with `Modifier.outline`, not Compose's `border`, which makes a bitmap of the
  whole block each time it draws the app's corners.
- **Chosen:** a chosen item is filled with the accent and has a tick, its content readable on it
  (`readableOn`); one not chosen is outlined. A choice of words alone, like a tag or All time, is a
  `ChoiceChip`. An option holding a picture keeps the picture on its own colors, beside or under its
  name on the accent; an icon, a month or a unit in a grid takes the accent without a tick, as
  there's no room for one. Another chosen, the change is seen on its way: a track's fill
  (`SegmentedTrack`) glides from one to the other, each label in the color that reads on it only
  where it is, and turns without a stop where a third is picked meanwhile; a choice that lies alone
  takes its fill, and its tick's room, as the one before gives them up, in 200 ms, what's on it in
  whichever of its two colors reads on the fill so far (`chosenShare`, `choiceFrame`, `choiceColor`,
  `ChoiceTick`).
- **Current tab:** a bar's current tab shows by its color alone, with no mark or pill around it. A
  press on a tab shows a circle around its icon. Both hold in either style of the bottom bar, which
  stays in its place as the page scrolls.
- **A press on a track:** in a track (`SegmentedTrack`), a press shows where the option's fill would be,
  8 dp inside the track, about as far from its edge as the bar's circle is from the pill's. All of
  the option still takes the tap.
- **Words in a track:** a word has 8 dp of its fill on each side at least. Where one wouldn't, as
  "Financing" on a phone 360 dp wide, the options go one under the other; a label of two words can
  take two lines, and the options beside it are then as tall.
- **Choices in sight:** in a dialog, chips to choose from wrap onto as many lines as they need
  (`ListItemFlowRow`) rather than scroll, so the chosen ones are always in sight. A list of choices
  is made of `ChoiceRow`s, on a page as wide as its panels; the account sheet's rows, which hold
  an icon and a balance too, share their frame (`ChoiceFrame`). A few short ones, like the days,
  weeks, months and years a payment repeats after, are a grid (`ChoiceGrid`), as many a line as
  fit whole and fill every line, never one at a time behind arrows. Where every one can be chosen
  at once, as the report filter's accounts, an outlined "Select all" sits at the end of the list's
  title, and becomes "Clear all" once every one is chosen.
- **Months to pick:** a month is picked one way everywhere, with `MonthPicker`: the year, between
  the arrows that change it, over its twelve months, three a line, the one picked filled. They go by
  their whole names or, where one doesn't fit, all by their short ones ("Sep"), TalkBack still
  saying each whole. A month that can't be picked is its name alone, in grey.
- **Sliders:** one slider everywhere, `NivySlider`: a round thumb on a thin track, in the accent up
  to the thumb, over what its two ends stand for, in grey. What it's set to is said in words over
  it, never by where the thumb is alone, and TalkBack reads the same words. The thumb glides from
  stop to stop, and on a track without stops it's where the finger is.
- **Fields:** a field isn't a choice, so it's never filled with the accent; at most the accent
  outlines it while it's typed in. Until then it's filled with grey, or has the soft outline, as a
  search bar has. Only the box of Insights' question stands out from its page, with the pill bar's
  edge and, in light, a menu's shadow: its hint, its period and its arrow say what it is.
- **Main actions:** a screen's or a dialog's main action is filled with the accent
  (`ModalPositiveButton`, or `NivyButton` on `Nivy`), never with green, black or a color of its own.
  Of two buttons side by side, only the one used most is: Add expense on an account's or a
  category's page and an investment's Update value, the other outlined. Its verb says what it does:
  Add creates, Save keeps a change, Done closes a picker or a setting's dialog with what's chosen
  (`ModalAdd`, `ModalSave`, `ModalDone`; `ModalAddSave` picks Add or Save); Pay, Get and Transfer
  say what happens to the money. A list of settings applies a tap and closes; a slider or a wheel
  applies with Done, and × leaves the setting as it was. A page's sits alone at its foot, at the
  end, floating over the page (`MainActionBar`); only Insights' is in its question's box, an arrow
  up, as in any chat, which TalkBack reads as "Get insights", or Try again. At the end, it's 24 dp
  from the screen's edge on a page and on a sheet alike, Enter under the number keys too; only a
  page of panels' is as wide as they are (`PanelPage`). Where it sits at the foot with a sheet's ×,
  the two stand apart, with no line drawn through them.
- **Opening in one piece:** a page that reads what it shows draws nothing, or only its title, until all
  of it is read, then all of it at once. Read and drawn a part at a time, what comes late pushes down
  what's already there. Its view model writes it as one value (`PageContent`). One that serves every page
  of a kind keeps each open page's apart (`OpenPage`): one just opened never shows another's, or what it
  showed when it was last open. Back finds a page as it was left from the first frame; read again, it
  changes at once, or in place to a month picked meanwhile. An editor is there to type in before its item
  is read (`EditorReading`).
- **Where a page was left:** Back finds a page as far down as it was left, with what was folded or picked
  on it, and one opened anew starts at its top. A page keeps that with `rememberLazyListState`,
  `rememberScrollState` and `rememberSaveable`, and nothing of its own: it stays for as long as the page
  is open, whatever covers it, while the app is locked and as Android recreates the page
  (`NavigationRoot`). Its scroll state is made only once what it shows is there: drawn without that, it
  would go to its top. After another tab, Home and Accounts are where they were left too; Budget and
  Trends start at their top (`TabPages`). How far a sheet or a menu is scrolled is `remember`ed or
  `retain`ed, never saved, so that it opens at its top each time.
- **Changes in place:** another month, another range or the same money split another way takes the
  place of what's shown where it is: one picture turns into the other in 200 ms
  (`rememberChangeInPlace`, `InPlace`), with no slide and nothing blank between, so that all that's
  seen to change is what differs. What it's picked with stays out of it: a month's bar, a selector's
  track, whose fill glides. It moves only once the new content is loaded, and built, so a page many
  screens long, as Trends, is a lazy list, which builds what's on screen. A list's rows change
  with it (`RowsMotion.InPlace`); they slide to a new place only within the same content, as when
  one above them is deleted. Only another page, as a main tab, fades out before the next fades in
  (`FadeThrough`), and a page's title as its total takes its place.
- **Clicks and ticks:** the phone answers a few moments by touch, each feel with one meaning
  (`Haptics.kt`). One click: what a button adds, saves or pays is saved, once it really is, not at
  the tap. Two quick ones: it's refused, and a message says why. A light tick: a slider passes a
  stop, or a row being moved passes another or is let go; a firm click, it's picked up. The softest
  tick: another day, month or amount along a chart or a wheel, where something is seen to change,
  not where the finger is put down. The rest is silent: taps, typing, scrolling, switching tabs,
  closing, deleting, and whatever the app saves by itself. They're the phone's own touch feedback
  (`LocalHapticFeedback`), which its setting turns off, never its vibrator. A save's comes from
  `UserWrites.save`, or from `SaveHaptics` where it isn't one write, and the app's activity plays
  it (`SaveClicks`), as the page that saved may be gone by then.
- **Undo:** a tap that takes something off a page, or adds it, without asking first says what it did
  in a message with Undo, over whatever page is on screen: Skip, Pay, Get and Transfer, a quick add,
  a transaction's Duplicate, "Add it" for a payment from a notification, the automatic payments
  added as the app opens, and Delete of one thing (`DeleteWithUndoUseCase`): a transaction, a
  planned payment, a quick add, a budget, a loan's payment, an investment's value, a simulation or
  one of its items; and Clear of Insights' chat (`KeptChat`). What does it offers it (`UndoOffers`),
  its use case most of the time, with what puts everything back as it was, and the app's root shows it
  (`UndoViewModel`, `UndoMessage`), one at a time, the latest. It says what, how much and, for a payment
  that doesn't count today, the day it does: "Paid Rent, 650.00 EUR, on Nov 1". It stays 5 seconds, 8
  for what the app added by itself, and goes with the person from page to page, but not into an editor.
  It sits above the bottom bar, in the same place on a page without one, above the keyboard, and 12 dp
  over what a page keeps at its foot (`PageFoot`), as Insights does its box. A page that loads as it
  opens takes `LocalOutsideChanges` as its key, so Undo loads it again, or loads in
  `PageLoadEffect`, which says whether it's opening, where a month, a row or a search would
  otherwise be lost. One given its transactions as it opens reads them again (`asTheyAreNow`). A
  second tap, before the page shows the first one's change, does nothing: what the use case takes
  away is read again first. An editor that saves as it changes deletes once its saves are done, and
  saves nothing after. What takes away much at once asks first (`DeleteModal`), and its button says
  which it does: Skip all, which can be undone too, or Delete, for an account, a category, a credit
  card, a loan with its payments, a tag, all the data, or what was imported at the first start, as Back
  leaves it, which can't. Skip all asks the same wherever it is, and says how many it skips
  (`SkipAllModal`). A first question that only leads to a second, as an account's, a category's or all
  the data's, says Continue, without a bin. A question that deletes nothing, as before an account's
  currency changes, or a loan's with its account, is a `QuestionModal`: the same, with its title in the
  text's color and its button, which says what it does, in the accent. In its first half second a
  question takes no touches, as a second tap on what opened it could land on its button. Clear alone
  doesn't ask: a chat is no record of money, and it's all back with Undo. An account, a category or a
  loan deleted ends the Undo there was (`UndoOffers.withdraw`): what it would bring back may have
  nothing left to go into.
- **Dark:** there's one dark theme, on true black (`TrueBlack`): the pages, and the sheets and menus
  over them, are off on an OLED screen, and the panels a step lighter (`CardDark`). Black doesn't
  show where it starts over black, so what opens over a page has an edge in the panels' grey: a
  sheet along its top and round its corners (`topOutline`), a menu all round (`NivyDropdown`,
  `MenuPanel`), as the pill bar has. In light, a sheet has the dimmed page behind it and a dropdown
  its shadow, and neither an edge. A color's tint starts a shade above the black (`tintOver`), or it
  would be too dark to tell the color.
- **Fades:** what scrolls under a bar fades into the color it's on: a page's into the page's
  (`background`), a sheet's into the sheet's (`surface`). In dark both are black, but in light they
  differ by a shade, and a page fading into the sheets' color has a band of it there. A page with
  the pill bar or a main action at its foot fades out there as far and as much as at its top, 1.4
  times the status bar's height from the screen's edge (`bottomFade`); with three navigation
  buttons, which stand taller, 1.4 times theirs. Beside what floats there, the page stays whole.
  Insights, between a header that stays and the question's box, fades out whole over 24 dp at each,
  and only where there's more to scroll. A list ends clear of its fade, so once there's nothing more
  to scroll the fade covers nothing, and doesn't show.
- **Sheets:** a dialog, and a page's filter, is a sheet (`NivyModal`): it rises from the bottom over
  the dimmed page and sinks as it closes, and a swipe down or Back closes it. As it sinks, it takes
  no touches, as a menu that's closing doesn't (`MenuPanel`), and stays as it was left: it keeps its
  data, which its page has cleared or changed by then (`dialogData`), and what's typed or chosen in
  it, which starts anew each time it opens (`dialogOpening`). One held open by a view model that
  outlives the page, or by the page with `retainState`, is still there once the app is unlocked, or
  Android has recreated the page, with what was typed or chosen in it, kept the same way, on the
  number keys of a budget or of the reports' filter too, and the keyboard doesn't come up again by
  itself; any other is closed by then, an account's too. A sheet that can outgrow the screen
  scrolls, all of it over the keyboard too, and a field at its end, as a loan's note, is brought
  over the keyboard once that's open (`ScrollToEndAsTyped`). Its × and its main action sit at its
  foot, clear of the navigation bar, on the sheet's color, and × leaves things as they were. A
  choice a sheet's row opens, as the buckets' Carry over month, unfolds in place under the row, the
  sheet scrolling to show it, never as a second sheet over it. What a choice in it swaps for
  something taller or shorter, as a planned payment's One time for Multiple times, fades from one to
  the other as the sheet goes to its new height (`SwapInPlace`), rather than jump there.
- **Coming, going and Back:** a page, a sheet or a `MenuPanel` menu comes in 200 ms and goes in 150
  (`appearTween`, `leaveTween`). While Back is held, a page or a sheet draws back with the finger
  (`BackPreview`) and shows what's behind it, dimmed: a page shrinks to 90% over the one it was opened
  from, in dark with the sheets' edge all round, and a sheet comes in 24 dp from each side and 24 dp
  down. Swiped down, a page shows the one behind it too; with a dialog open, only the dialog comes
  down. Let go, it closes from there; carried back, it settles into its place. A page over another of
  its kind draws back with nothing behind it, and a menu, a tab or a page's own step
  (`PageStepBackHandler`) only goes once Back is let go.
- **A page behind isn't there yet:** its own `BackHandler`s are off, and what waits for a page to be
  shown, as opening the keyboard does, waits for its lifecycle to start (`LocalLifecycleOwner`). The
  status bar's icons are those of the page under it (`LocalPageHasStatusBar`). A page that finds it
  has nothing to show goes with `Navigation.backFrom`, which waits too. Take Back only while there's
  something to close or go back to (`BackHandler(enabled = …)`): with nothing that takes it, Android
  shows its own way out of the app.
- **Add new:** a list that can grow offers a new item once, after its last one, as an outlined chip
  with a + (in dialogs `EditorChip`), never in a bar or before the list. After chips that wrap, it's
  the last of them, centered beside the others on its line. What was added, like a filter's words
  and tags, is a filled chip with a × of its own, 48 dp wide, in the text's color; a bound that was
  set ("At least 50.00 EUR") is a chip of two parts, a tap that changes it and the × that takes it
  away.
- **Amounts:** the currency code after the number, everywhere: `amountAndCode` writes both, and
  `formatAmount` the number alone. In a page's figure and a totals tile's, the number is bold and
  the code in regular weight, a space between them (`figureAndCode`), so the number leads; in a row
  or a sentence both have the text's weight. A small label over an amount is in regular weight and
  the secondary grey, so the amount leads: "Spent" over Expenses' total, "Received" over Income's,
  "Active balance" over Home's, Accounts' and Balance's, "Net worth" over Trends'. What a model's
  answers cost is in US dollars, with 3 decimals under 0.10 USD (`costInDollars`).
- **Number format:** one setting, "Number format", for every number the app writes, or reads as it's
  typed: "Like my phone", as it starts, "1.234,56" or "1,234.56", the thousands set apart to match.
  "Like my phone" goes by the phone's first language, not by the one Android words the app in, which
  is English on any phone that lists it (`AppNumberFormat`). The number keys write a number and read
  it back, so one written with other separators than it's read with would be saved wrong: every
  number goes through the functions in `AmountFormatting.kt`, or `numberFormat` for a pattern of its
  own, and `NumbersWrittenOneWayTest`, in `app`, finds one that doesn't. The balance widget and the
  notification of a payment added read the setting themselves, as they do Hide amounts. Amounts
  stored, backed up, exported or sent to a model are never written this way: those are plain
  numbers, with a dot. What Insights' chat keeps is written again as it's drawn; only the words of
  Nivy's own panels in it stay as they were written.
- **Hidden amounts:** one switch, Privacy's "Hide amounts", hides the amounts in the app, in the
  balance widget and in the notification of a payment added; the eye beside Home's balance does the
  same (`AmountPrivacy`). "What it hides", under the switch, chooses which: balances, income and
  spending (`AmountGroup`), all three until then, and never none. An amount reads `****`, with its
  sign and its code: "-**** EUR". What isn't an amount stays, but for what would tell a hidden one
  from one that shows (below): colors, percentages, counts, a chart's shape, exchange rates, and the
  fixed sizes purchases are sorted by ("under 15 EUR"). An amount written on a chart is left out,
  its room kept, so that the chart stays as it is. What's being typed shows, on the number keys and
  in its form; the amount a form opened with stays hidden until another is typed (`hiddenInForm`),
  as does one worked out from it, which would tell it, and a tap shows it on the number keys. A text
  kept with an amount in it, as the questions asked in Insights and their answers are, keeps the
  real one and is masked where it's drawn. An import shows what the picked file holds, its amounts
  too, so that how it's read can be checked. The shared formatters do all this, while the page is
  composed: an amount written ahead, in a view model or in `remember`, wouldn't follow the switch,
  and one compared or searched by its text would be the same as any other. `formatAlways` writes one
  that's never hidden, for what's typed, kept, compared or searched.
- **What an amount is, to hide it by:** the formatters, and the parts that write amounts, take its
  `AmountKind`, the groups it's worked out from, and hide it while any of those is hidden. One whose
  kind isn't said is `Mixed` and hides with any, so a new amount is never left showing. A balance is
  only what's held or owed now. One at another time, a change between two, what a loan started as
  and an "Adjust balance" are `Mixed`: two balances and what went out between them tell what came
  in. So are the income, the expenses and what they come to since the first transaction, as over All
  time, on a page that shows them all: they'd tell the balance (`TimePeriod.totalKind`). So is a
  total on a page with balances where all it counts is such amounts, as in the month an account was
  added with what it held (`totalKind`), but for what Budgets counts, which reads as on its tab.
  Transfers, budgets, what a card used and a loan's payments that go out are spending, and those
  that come in are income; cash flow, what's saved, set aside or left a day are income and spending
  (`Flow`); what was put in an investment and its gain, balances and spending (`Invested`).
- **What would tell a hidden amount:** while some amounts hide and some show, what isn't an amount
  but comes from both hides too (`hidesHint`), and with all of them hidden it stays: a percentage of
  another group's amount, how long the money lasts, an account's share of what's owned, the plus or
  minus and the color of what's worked out from several (`hidesSign`). It reads `****`, or is left
  out where nothing else in its place needs it. A line or bars hidden beside others that show, on
  one scale, are left out (`hidesBeside`), and a panel with nothing else to say goes with them.
  So are the round amounts a chart is over (`AmountAxis`): its last one can show as the balance.
  An investment's graph is then its value's line alone, straight from update to update, and nothing
  under it says what moved in or out, or what was gained, by year or since an update.
  Insights and the simulator mix everything: they hide all their amounts, and the percentages of
  them, once any is hidden. It keeps a glance or a screenshot from telling them, not someone with
  the phone in hand, who can add up an account's transactions, or take a page's rows from their
  total; and while balances show, how they change tells what comes in and goes out, as Settings says
  under the choice.
- **One name for a total:** "Active balance" is what the accounts in the balance hold: Home's figure,
  the Balance page it opens, the widget, Accounts' total and what Insights sends. "Net worth" is
  every account's, on Accounts and Trends. Neither has another name, nor goes by the other's.
- **Number keys:** an amount is typed on the same keys everywhere (`NumberKeys`, under an
  `AmountFigure`): flat digits, with ÷ × − + beside them on a panel of their own. A sum is typed
  straight in ("12.50+30"), × and ÷ worked out before + and −, and a line under it says what it
  comes to ("= 42.50 EUR"), which is what Enter takes. The first digit replaces the amount there
  was, and a sign goes on from it (`TypedAmount`). Backspace takes the last thing away and, held,
  everything. The amount is never cut or made smaller: its code, or the rest of a long sum, goes
  onto the next line, and the keys stay where they are. The keys come on a sheet, whose title says
  what the amount is ("Credit limit", "Minimum"), or, in an editor, in its page (An editor's amount,
  below). Only an account's balance can be below zero, with a +/- button beside the ×; anywhere
  else, a sum that comes to less than zero shows it in red, and Enter doesn't take it. Where whole
  numbers alone are allowed, there's no separator.
- **Amounts that open:** an amount underlined, as a link is, opens the transactions it counts: on
  its own under a chart (`AmountLink`), or in a row, all of which takes the tap (`InfoRow` with
  `onOpen`, 48 dp tall at least). The room such rows have over the first's text and under the
  last's, only there to be tapped, adds nothing to the panel's own (`TallRows`): 16 dp under the
  title and 20 at the foot, as in the panels beside it. On Trends they're the income and the
  expenses, and the categories of Where it goes and Biggest changes; on Balance, Spent each day, Out
  of the ordinary, Fixed and flexible, and the categories. One of these with nothing behind it has
  no line, in a row as tall as the others; nor have tiles, budgets, what's coming up or left out, a
  share, a forecast, or a total whose rows right under it open its parts. The page that opens
  (`FigureScreen`) is titled as the row was, its dates in grey under the title; "Spent" or
  "Received" over what they come to, the biggest of them, how many they are, those still planned,
  and the rest by day. Back, the page is where it was left, with the month or the day still picked.
- **Periods:** a page whose month can change has one control, the month bar (`PeriodSelector`), 16
  dp from the screen's sides under the page's header: ‹ and › step a month, and the label, the
  month's whole name ("November"; another year's "Jan 2023"), opens the choice of another period.
  Away from this month, a × after the label goes back to it, as on Home's month chip, so nothing
  under the bar moves; TalkBack reads it as "This month". The arrows and the × always keep their
  room: a month whose name doesn't fit beside them, as in larger text on a narrow phone, is written
  short ("Sep"), and days too long for a line go on onto the next, broken between the two dates
  (`periodLabel`), with 8 dp over and under them. Where a date only fits a line without the bar's
  calendar, as another year's do beside the × on a phone 360 dp wide, the calendar gives way. The
  bar scrolls with its page. Home uses a month chip instead, which also scrolls with the page, and
  grows with days on two lines, the first level with the menu button; and Insights a chip in its
  question's box, with the same ×, as the period is part of what's asked. The bar alone names the
  period: nothing under the page's title repeats it, and a month that starts on another day than the
  1st is named by its first and last days ("Oct 25 - Nov 24"). A range of days has its year at both
  ends whenever its first day has one ("Jan 1, 2017 - Dec 31, 2026"; this year's "Jun 1 - Nov 30"),
  the balance widget's too, and a range of a single day is that day, once ("Nov 3"). A month of
  another year written whole has no comma ("November 2025"). All time is "All time", and "all time"
  in a sentence, never the day it runs to; only a page opened from a budget's goes by the days that
  one covers. Until another period is picked, a page is on this month, whichever it is as the page
  loads (`PeriodState`, and `BudgetsPeriod` for Budgets'); a period picked stays. How far back an
  investment's value is drawn is the graph's own, whatever the bar says: a track under it has 3M,
  1Y, All and Dates, the ranges the account is too young for left out, and Dates opens the bar's
  choice of a period, with the last one picked there. It's kept while its page is open
  (`ValueRange`).
- **Another day:** the app can stay open for days. Back on screen on another day than its pages
  loaded on, they load again (`UndoViewModel.onAppShown`), as after Undo: "Today", what's due and
  this month are the new day's, and a period picked, a search or what's typed stays. The balance
  widget draws itself again as the next month starts, as a transaction paid ahead of its date comes
  into the balance, and, while Home says what's left a day, as each day starts.
- **Opened from outside:** Nivy's icon and its notifications open it where it was left
  (`AppStarter.openIntent`); its widgets, shortcuts and tile open it anew, on their page. An editor
  opened so has no page under it: its × and its Save lead to the main page (`backOrMain`), and a
  swipe down only closes what the page itself has open, such as the number keys.
- **A shared period:** where a list's figures are all of one period, as the account and category
  cards' this month, the period is said once, in a small grey label over the list at the page
  text's edge, not on each row. A figure then has a glyph for what it is, as Home's income and
  expenses have, and TalkBack still says it in words ("Income this month, 3,045.00 USD").
- **Totals tiles:** income and expenses each have a tile, as on Home: a grey glyph and label, the
  total with its code (`numberTitleLarge`, the number bold), a grey count, then its Add button
  where the page has one. The total is never made smaller: its code goes onto the next line, and
  two tiles too narrow for it go one above the other. On a colored header the tiles are in the
  page's color, which the header stands off; on the page they're panels. Without Add buttons, as
  in Search and Reports, a side with nothing in it is left out and the other takes the whole
  width; with neither, there are no tiles. An investment's tiles have no glyph, and their second
  figure says what it is in grey ("+11.7% return"). Where the totals count transfers, as Reports'
  can, so do the counts: one into the report's accounts is income, one out of them an expense.
  Home's tiles have no count, and shorten a total from 100k on (`IncomeExpensesTotals`); nor have
  the balance widget's, whose totals alone can get smaller (Home screen widgets, below).
  A category's tiles and an investment's open nothing, so only their buttons take a tap.
- **Figures that add up:** where a page's net counts what its tiles leave out, as Reports' cash
  flow counts the transfers its totals may not, a grey line under the net says what that was
  ("Including 300.00 EUR transferred out"), so the net follows from the figures beside it. A
  panel's rows add up to its total: Buckets so far's Spending money counts the running month's
  money too, with a line saying how much of it that is ("520.80 EUR of it is this month's").
  Balance's after planned payments has, in grey under it, what's planned by the period's last day,
  with its sign ("-688.54 EUR planned by Nov 30", or "Nothing planned by Nov 30"), so it follows
  from the active balance over it.
- **How the net worth changed:** under Trends' net worth, two changes side by side: over the range,
  and "Adjusted for inflation". Each is a small grey label over its amount and, under that, its share
  of what the net worth was, both in green or in red, a line each. The range is said as its panel's
  title says it ("Over the year"), but its first month short ("Since Sep 2025"), so that both changes
  fit a 360 dp phone. In larger text, or with amounts too wide for that, the second goes under the
  first: nothing is cut or made smaller. A range of 3, 6 or 12 months is measured from the end of the
  month before its first (`RangeStart`), once the app was in use by then, so that it's as long as it
  says; the chart starts there, at a point that can't be picked. All is from its first month's end.
- **Adjusted for inflation:** only over a year or all, as over a few months prices move with the
  season, and only in euros, by Italy's consumer prices. An amount adjusted says which month's prices
  it's at, those of the month the change is measured from: in grey under the two changes ("Adjusted
  with prices as in November 2025"), and in the chart's bubble with the month short. Never "in 2025
  euros". Each balance goes by the prices of the month it's dated in, so with months from the 25th,
  October's, which ends on November 24, goes by November's.
- **A change over a range,** in a sentence, is said by the range's length ("in a year") only when
  its first month is a full one. Else it's counted from the first full month, or with none yet from
  the first finished one the app was used in, and says so, as over All ("since October 2026";
  `changeSince`).
- **Return by year:** under an investment's graph, once there are two rows or more, the latest
  first: a year, what it returned at the end, green or red ("+7.6%"), its bar, and in grey what it
  gained or lost. The bars are on one scale, a gain's to the right of zero and a loss's to its left;
  this year's, "2026 so far", is lightly filled. A year ends at the update nearest to its end, in
  December or January. With none, it goes with the next ("2022 and 2023"), by what they returned a
  year ("+4.8% a year"), and a grey line says so. One finished without it, and with none after, says
  up to when ("Up to Jun 14, 2025"). A return leaves cash out: what an update finds for the first
  time counts as the latest money moved in, still waiting, and only the rest as sold; or all of it as
  sold, where the money left invested would have returned more than half, or lost more than a third,
  since the update before.
- **Value updates:** an investment's values, a row each, the latest first. Under its day, when the
  one before was and what moved in or out since ("Since Oct 4, 300.00 EUR in"), and under the value
  how much more was gained since then, green or red with its sign, or "0.00 EUR" in grey. The first
  has the money invested by then, and all it had gained. More than five are the latest four and
  "Show all 8", as in an import's result (`shownOf`); once shown, they all stay while the page is
  open.
- **Left out:** what the salary's split leaves out of the statistics, on the month's Salary split
  and the range's Where the salary went, is a row each under the buckets (`LeftOutRows`): a grey
  name, as it's context, that wraps rather than being cut, and the amount at the end, as in
  "Income left out" with "10,000.00 EUR".
- **Stat tiles:** the figures a page sums up under a chart are tiles, two a row and as tall as each
  other (`StatTiles`). Budgets' tiles, and Balance's habits, fill their rows (`fillsRows`): an odd
  last tile spans both columns, and two whose words can't all stay whole side by side take a row
  each, as Bills a month and Budgets kept do on a 360 dp phone. A tile's label is never cut: too
  long for a line, it goes on onto another, and the tile beside it keeps as many lines for its own,
  so that their values are level. A tile doesn't repeat what a panel says: a month's pace is its
  panel's finding, so a running month's tiles are Left a day, Spent so far, Spent a day (on average
  over the days gone) and Put away. Balance's habit tiles are what no panel shows (Saved, Purchases,
  Typical purchase, Weekends, No-spend days, Top place, Most used account): the average a day is
  Spent each day's finding, the busiest weekday When you spend's, and the small purchases Purchase
  sizes'.
- **Transaction rows:** one layout wherever transactions are listed (`TransactionCard`): the title,
  two lines at most, with the signed amount at the end, or the chips in the title's place when
  there's none. Where a word of either has no room beside the amount, as in large text, the amount
  goes under, still at the end. Then a grey line each for the due date, orange while it's ahead, the
  purchase date and the description, two lines at most; the chips, 8 dp apart on as many lines as
  they take; the tags ("#Holiday #Family"); and, while it's due, Skip and Pay or Get. No glyph for
  the type: the sign and the color say it. A transfer into another currency has what it arrives as
  in grey under its amount.
- **Day panels:** a day's rows are pieces of one panel (`PanelPiece`), 16 dp from the screen's sides
  and rounded only at its ends, with neither a gap nor a line between rows. Upcoming and Overdue are
  a panel each, their header, which folds them, the first piece and Overdue's Skip all the next.
  Overdue has everything still to pay from before today, however long ago, up to the end of the
  period shown, on Home and on an account's and a category's page alike. The header's totals are on
  one line, a dot between them, or, where they don't fit, the income under the expenses. A date is
  24 dp under the panel before it, and its panel 12 dp under it. Compact rows make panels the same
  way.
- **Planned payments:** the plans' list is made as Upcoming is: One-time payments, then Recurring
  payments, a panel each, its folding header the first piece, the plan due soonest first; those due
  on the same day go by amount, the largest first. Under a section's title is what its plans come
  to, out and in, in the text's color ("486.20 EUR out, 312.00 EUR in"); a recurring plan's amount
  counts spread over a month, and the line says so ("750.00 EUR out, 2,100.00 EUR in each month"). A
  plan's row is laid out as a transaction's: its title and signed amount, then a line for when it's
  due next, in orange, and how often, in grey ("Next on Dec 1, every month"), or "Planned for Dec
  12" for a one-time one; then its chips. Next is the first payment still to pay from today on, or,
  with none planned ahead, the next one by the plan's schedule; never the day the plan started. A
  payment whose day has passed, neither paid nor skipped, puts its plan first, with a line over the
  next one in red ("Overdue since Nov 3"). A plan that isn't monthly has what it comes to a month at
  the line's end, in grey ("40.52 EUR a month"), so the rows add up to the section's line; one that
  ends has a grey line under it ("Ends Nov 30, 2027"). A plan whose account is gone says "Deleted
  account" on its chip, and its row opens nothing.
- **Editors' pages:** a transaction's, a planned payment's and a quick add's editor are one page,
  made of the same parts (`EditorPage`). From its top: the toolbar, as far down as a page's header,
  its type button under the others where larger text leaves it no room between them; the amount, 40
  sp at the page text's edge, and under it what a transfer arrives as in another currency; the title
  and the description, which a quick add doesn't have, at the same edge; then one flat panel with a
  row for everything else. The main action is alone at the foot, over the phone's keyboard while the
  title is typed, and the last row scrolls clear of it. The page can be tapped from its first frame:
  what's tapped before its item is read waits for it (`EditorReading`).
- **An editor drawn anew:** what's being filled in stays while the app is locked, and as Android
  recreates the page for dark mode, another text size or language, or as the phone is turned. The
  item is the one its view model holds for as long as it's the same screen (`EditorReading`), and
  what the page has of its own, like the number keys and what's typed on them, it keeps with
  `retain`, not `remember`: `RootActivity` holds that while the app is locked and has no page. Only
  a number half typed goes, once the new language writes numbers otherwise. A sheet that was open is
  closed, and nothing is asked for again by itself. A saved transaction that isn't stored any more
  as the editor last read or saved it, as once another notification of its payment changed it, is
  read again, but for a title typed and not saved yet; one that's gone, as with that notification's
  Undo, closes the editor. Nothing changes a planned payment or a quick add behind its editor. Once
  the app's process ends, nothing of it is left: Nivy opens on Home.
- **An editor's rows:** each names what it holds (`EditorRow`), always in the same order. A
  transaction's are "Pay with" ("Add money to" for an income, "From" for a transfer), a transfer's
  "To" and "Rate", "Loan", "Category", "Planned for", "Date", "Tags" and "Leave out of statistics";
  a planned payment's, the accounts and "Category" as there, then "Repeats", or "Planned for" when
  it's paid once, and "Add automatically"; a quick add's, the accounts and "Category". A row is 56
  dp tall at least: an icon, an account's, a card's or a category's in a circle tinted in its color;
  the name, over a grey note where there's more to say ("Charged to Bank on Dec 5", "From Dec 1 to
  Nov 30, 2027"); and at the end what's set, in bold, or an offer to set it, in grey ("Add",
  "Choose"). A value too wide to sit beside its name goes under it, never cut. A tap anywhere on a
  row opens what changes it, or turns its switch; Date has a tap for its day and one for its time,
  on a chip each, and Loan has none. A row that comes and goes, as a transfer's "To", opens and
  closes in place (`EditorFold`).
- **An editor's amount:** a tap on it brings the number keys up, docked at the page's foot as the
  phone's keyboard is, and a new item without an amount starts with them, a planned payment or a
  quick add once its type is chosen. The page isn't dimmed: it scrolls under them, and keeps the
  amount in sight. Enter takes the amount and asks for what's next; what isn't an amount isn't
  taken, and the keys stay. Only a quick add's can be left empty, and says "Any amount" then.
  Whatever else is tapped closes them first, and so does Back, before it leaves the page: what's
  typed is kept if it's an amount, and dropped if it isn't. Only the toolbar's × leaves without
  taking it. The keys are never up with the phone's keyboard, or under a sheet.
- **What an editor asks for:** once a transaction's amount is in, its title, then its category; a
  transfer's title isn't asked for. A new one whose category is chosen first goes on to its title,
  once, or to its amount (`EditorSteps`). A title passed over with Enter isn't asked for again, nor
  is a saved one's as its category changes. A new planned payment or quick add is asked for what it
  lacks, one thing after the other: its type, the amount, the category, a plan's schedule, the title
  (`NewItemSteps`). What it's opened with isn't asked for, as when it's made from a transaction, nor
  again what's left empty on purpose, with Enter or Done. A saved one is asked for nothing.
- **Accounts to pick:** an editor's row of an account opens the account sheet (`AccountSheet`),
  titled as the row. It lists every account with what it holds, in grey, as Accounts shows it
  (`ShownBalancesUseCase`), and under an account its credit cards, further in, with the day they're
  charged ("Charged on day 5"). Only what's chosen, an account or a card, is filled and ticked, and
  it's in sight as the sheet opens. A tap picks and closes; on a credit card account it picks the
  account's own card, as a new expense does. Under the card a transaction is paid with, "A month
  earlier" and "A month later" move its charge ("Charged Dec 5"), the sheet staying open. An income
  isn't paid with a card and a transfer doesn't go to one, so theirs list none. "Add account" comes
  last.
- **Accounts and cards:** an account's credit cards are added, changed and deleted in its dialog, and
  saved with it: × leaves the account and its cards as they were. The bin of a saved card asks first,
  and says that what was bought with it stays, and that it goes once the account is saved. One added in
  the same dialog goes at once, as nothing was bought with it. An account being edited closes its
  dialog once it's saved: refused, for want of a rate, or not written, it stays open as typed, the
  message over it. A new one's closes at once. Open as its page leaves the screen, as while the app is
  locked, a dialog closes, and nothing opens it again by itself. Saved in another currency, an account
  asks first (`AccountCurrencyQuestion`), the number keys that save its balance too: its amounts keep
  their numbers, as the balance the dialog opened with shows, and what's counted at today's rate is
  said. Closed, it leaves the dialog as it was typed. One with no transactions and a balance of 0
  doesn't ask, nor does the first start.
- **Loans:** the list has "+ Add loan" at its foot, as Categories has its own. Under its title, "You
  owe" and "You're owed" tiles (`TotalsTiles`) say what's left of the open loans borrowed and lent,
  in the base currency, each counting its loans; a side with none open is left out. The open loans
  are rows of one panel: the icon on a tint of the loan's color, the name over "Borrowed" or "Lent"
  in grey, and what's left at the end over a grey "left"; then, under the name, the bar and "X of Y
  paid back" in grey. The loans paid back come last, in a panel that folds: the same rows without a
  bar, each with what it came to. A name wraps rather than being cut, and where one of its words has
  no room beside the amount, the amount goes under it. The reorder
  button orders the open loans, and shows only with two or more. A loan's page has what's left as
  its figure, then a panel with what's been paid back and its share of the total, the interest paid
  ("Not counted as paid back"), and Add payment, the main action. Its payments are rows: what
  happened in words ("Paid back", "Borrowed more"), a grey line each for the date, the account and
  the note, and the amount in the text's color, with "Counts as" under one in another currency. The
  dialogs start with the amount; the account is "Paid into" or "Paid from", as the money goes, with
  "Also add it to X's transactions" under it; a payment back can be ticked "This is interest"; the
  color is a row that opens the picker. A loan with no date, as older backups have, reads "No date"
  there and keeps none, nor does its transaction's date move, until a day is picked. A loan or a
  payment saved with an account in another currency than it had asks first, here and in the
  transaction editor (`LoanAccountQuestion`): the amount keeps its number, and what counts at today's
  rate is said. Closed, it puts back the account there was, with its currency. A new one doesn't ask. A
  dialog closes once what's in it is saved: refused, for want of a rate, or not written, it stays open
  as typed, the message over it. The transaction editor, which saves as it changes, goes back to the
  account it had instead. Open as the app locks, or as Android recreates the page, a loan's or a
  payment's dialog comes back as it was filled in, the date picked too, as an editor does; the number
  keys, open over it, are closed. A delete names what it deletes, and a wait has no close button.
- **Search:** it finds a transaction by its title, its note, its amount, and the name of its
  category, its account, either account of a transfer or one of its tags, with or without the #. An
  amount is found by the digits typed, however its thousands and decimals are set apart: "24" finds
  24.00 to 24.99, "24.5" finds 24.50 to 24.59, and "24.50" that one alone. Search opens from the
  first row of Home's menu, and from the bar that pulling Home's list down shows. Before anything is
  typed, it lists nothing.
- **Exchange rates:** a rate is what 1 of the base currency buys, which a grey line under the page's
  title says once ("What 1 EUR buys"). The search, by code or by name, stays over the list. "Set by
  you" and "Automatic" are a panel each, the title its first piece, left out with no rate in it. A
  rate is a row: the currency's code over its name, and the rate at the end, whole: a downloaded one
  to 5 significant digits, with 2 decimals at least, and one set by hand as it was typed
  (`rateText`). A tap opens it on the amount keypad, where one set by hand can go "Back to the
  market rate", an outlined chip that says what comes instead, not a bin. Add rate asks for the
  currency first, of all those Nivy knows but the base, then opens the same keypad. A transfer's
  rate, in its editor, reads as a downloaded one does, however small, opens on that keypad too, and
  can always go back to the market's (`RateHeader`).
- **Pages of panels:** an import's pages and those of the payments from notifications are
  `PanelPage`s: a header that stays, a grey note under it where there's something to say of the whole
  page, panels of `PanelRow`s, or of `SettingRow`s where they're settings, and the main action, if
  there's one, at the foot, as wide as the panels. What it still waits for is said over it ("Pick at
  least one").
- **Imports:** every page of an import is an `ImportPage`: a `PanelPage`, in onboarding with Skip at
  its header's end. What
  to import from is a row each of one panel, and so are the steps to a file, each with its number. A
  CSV file's page has the file's first rows, then a row a field, in a panel each for the columns
  Nivy needs, those a file can have, and transfers': the field over what its column reads as, in
  grey ("41.20 · 2,400.00 · 3.20"), or, in the text's color, that it can't be read, and the column
  at the end. A line over the main action names the fields still without one ("Choose a column for
  Date and Type"). A tap on a field opens the file's columns, each with its first value in grey
  (`ChoiceRow`'s `sample`): a field read in one way applies a tap; an amount, a date and a type also
  say how they're read, and wait for Done. The wait says how much is done. A result's title counts
  what came in ("41 of 48 rows imported"), never as a percentage, in green or in red. Under it are
  the counts of what was added, without those of none, then what stayed out, each with why first and
  what it holds in grey: up to five of them, else four and "Show all 7".
- **Settings:** one page holds every option, in titled panels: Money and dates, Appearance, Adding
  transactions, Privacy, Insights, Notifications and Your data. A section's title is over its panel
  as a day's date is over its rows, and the rows are pieces of the panel. A row has its icon in the
  text's color, its name, a grey line under it where the name alone doesn't say what changes, and at
  its end the value set, in the text's color, or a switch that the whole row turns. A value too wide
  to sit beside its name, as a model's can be, goes under it, never cut. A row that only says
  something, as what Insights' key was charged this month, takes no tap. A setting with a few values
  opens a sheet of `ChoiceRow`s that applies a tap and closes; one where several hold at once, as
  "What it hides", a sheet of switches that stays and saves each as it's turned, the last one on
  taking no tap where one has to be. Values are said in words, never units ("Round", not "16 dp"),
  and "Like my phone" where Nivy follows the phone's setting. A switch is named for what it shows or
  turns on ("Total above accounts"), except where hiding is the point, as Privacy's "Hide amounts".
  When what a switch turns on has failed, its grey line says so instead, and what to do, in the
  text's color, as the weekly backup's does when it can't get to its folder. When the phone keeps it
  from working, the line says why and the row under it asks for what's missing, or opens the phone's
  page for it: "Set a screen lock" in place of "Lock after leaving", for Lock app on a phone without
  one, and "Allow notifications" for a Daily reminder that Android blocks; turning that one on asks
  for them too. What the phone allows is read again each time Settings is back at the front. Deleting
  everything is a panel of its own under Your data's, away from what's tapped more often, in the
  text's color, behind two confirmations: no red, and no Danger zone.
- **Payments from notifications:** before any app is chosen, the page says what Nivy reads and what
  leaves the phone, and leads to the apps. After that its first panel says how it's going: while it
  can't listen, the switch's line says why in the text's color, and the row under it does something
  about it. What Android allows can change on its own pages: it's read again each time the page is
  back at the front. The account of an app or a card is a guess until one is picked, the one shown
  too. A payment that wasn't added has why as its name, what's known of it in grey ("25.00 EUR at
  Esselunga", but "from Mario Rossi" for money received and "to" for money sent), and "Add it" at its
  end, except where nothing was paid.
- **The notification of a payment added:** silent, one a payment, with Undo: "12.50 EUR at
  Esselunga" over "Added to Intesa Sanpaolo", or "Payment at Esselunga" while spending is hidden or
  Nivy has its lock on. Once either is turned on, those there with an amount go. It shows on the
  unlocked phone alone, never on the lock screen, on a watch or in a car (`PaymentsOnPhone`), and
  goes with its payment, once the app is left if it's undone there.
- **The page you're on:** on an account's or a category's page, a row leaves out that account's or
  category's chip, which every row there would repeat; a transfer keeps its two accounts, which say
  which way the money went, one over the other where both names don't fit on a line. A compact row
  leaves out its account line on that account's page.
- **Day totals:** a day's total is what came in less what went out: green with a + when more came
  in, otherwise in the text's color. A day where nothing came in or went out, only transfers or
  rows left out, shows none.
- **A chart's parts:** what a total splits into is one panel (`SharesPanel`), as Expenses, Income
  and a budget's page have it by category or by account: a donut with a slice for each part,
  clockwise from the top, the largest first, over a row for each: a dot in its slice's color, its
  name, its amount and its share. In minimal colors a part's grey goes by its place, not by its own
  color, two of which can come out alike: from the largest, which stands most off the panel, on to
  the smallest, at 3:1 (`partGreys`), its dot the same. Two slices that are greys, or of the same
  color, have a gap in the panel's color between them. A part picked on the donut is chosen on its
  row (the accent, a tick in the dot's place) and comes first, gliding there as the other slices
  fade; the other rows stay plain rather than outlined, as they're the donut's key first. "Show all"
  under the donut lets go of the pick, and so does a tap in the donut's hole. Rows that open
  something are 48 dp tall, so all of a row answers a tap. A long name goes on onto more lines, the
  dot beside its first, never cut. The title says how they split it ("Where it went", "Where it came
  from"; by account, "Paid from", "Paid into") and the legend counts them ("4 categories"). The
  finding is the part that took the most and its share ("Groceries took the most, 41.6%"), left out
  when it's the only one or another took as much. Under it, in grey, Expenses and Income say how a
  month compares with the one before: a finished one with all of it ("86.00 EUR more than in
  October"), the one running with the same days of it ("86.00 EUR more than by Oct 9"). Budgets'
  Where it went is one bar split into its parts, round at its two ends alone with 2 dp of the
  panel's color between two parts, as the Salary split's is (`SplitBar`), over a row for each with a
  dot in its color; in minimal colors each keeps its own grey as a mark (`asMark`).
- **Type sizes:** a page's title is 24 sp (`headlineSmall`, ExtraBold), and so is a name typed as a
  title (`NivyTitleTextField`). A page's figure is 32 sp, `BalanceRow`'s own size, and whole: Home's
  balance isn't shortened. A figure that follows from it, like Balance's after planned payments, is
  24 sp, so the first leads. An amount being entered, at the top of an editor or a dialog, is 40 sp.
  Text of 12, 14 and 16 sp has lines of 16, 20 and 24 sp, so rows sit on the 4 dp grid; a bigger
  one keeps the font's own line. A size comes with its line, so take a style of that size rather
  than another's with a `fontSize` set over it. The font would join characters typed one after the
  other into a symbol, as it's made for code: that's off (`NivyTypography`), so "->" and "--" in a
  note stay as typed.
- **Section titles:** a section of a sheet or a panel, like the account dialog's "Account type" or
  the icon picker's groups, is titled in `SectionTitle`: 16 sp (`titleMedium`), ExtraBold, in the
  text's color, at the edge of what it heads, with no line beside it. Sections stand apart by room
  alone, never a line between them. A line 4 dp under the title can say what the section holds, in
  grey ("2 of 3 accounts", "Any amount"), or what it needs before the main action works, in the
  text's color ("Pick at least one"). A title is never red, and never says "(optional)".
- **Dates to pick:** in a dialog, a date is on one line, in `titleLarge` and regular weight, its
  weekday short ("Tue, Nov 30, 2027"); today, tomorrow and yesterday are named, with the date in
  grey under the name. At the row's end, the neutral round button (`CircleButton`, 48 dp) with the
  calendar opens the picker, as a tap on the date does (`DateRow`). A time to pick, as a loan's,
  is a row of its own under the date's, made the same way, with a clock (`PickRow`). The picker is
  one panel, in the panels' grey, as the one for a time is, its Select 24 dp from the edge. Its own
  date, at its top, is 24 sp, so that its year fits at any text size.
- **The accent:** the one color of the app's own that the Colors setting changes, from Nivy's to one
  of a few others, or the wallpaper's, offered only where Android gives it. Each choice shows the
  one color it gives, two a row, the tick in its place once chosen. Minimal is one of the choices,
  not a switch beside them, and has no accent. A color that means something is the same whatever the
  accent: the green of money in and the red of a warning (`IncomeExpenseColors.kt`), the orange of
  what's upcoming, a tag's blue (`MeaningColors.kt`). Nivy's own accents don't look like any of them,
  so a payment to come never looks like an action; the wallpaper's is the phone's, and can. What
  outlives its drawing keeps where a color comes from, not the color, as the accent can change while
  the app is open: the home screen widgets name the wallpaper's, so the launcher draws a new one
  without the app.
- **Money's colors:** one meaning a color. An amount is in the text's color, with its minus sign
  when it's money out; green is only for money in, orange only for what's upcoming, red only for
  what's over a limit or below zero, short or overdue; green and red stay so in minimal colors. An
  amount is never in an account's or category's color, nor in the accent, which means an action, a
  choice or a state. A chart's marks for money out are in the text's color too. A finding is in the
  text's color; an adverse one is red, with words that say so. A level, like the simulator's
  pressure, is a word in the text's color, never a traffic light, and progress, like a loan paid
  back, is in the accent at every level.
- **Buckets:** Budgets' four buckets are shades of the accent (`BucketShade`), each 3:1 or
  more against the panel. Spending money is the accent and Bills the shade farthest from it in
  lightness, so fixed and flexible spending on Balance and Trends, which take Bills' and Spending
  money's shades, differ by lightness; Set aside, the lighter, and Investments, the darker, go
  between them or beyond. In minimal colors they keep their grays.
- **Budgets' bars:** a budget shows as `BudgetRow` lays it out on Balance and the Budgets tab: its
  name and limit, its bar (`BudgetBar`), then what was spent, in grey, at the start and what's left,
  in the text's color, or how much it's over, in red, at the end; when the two don't fit side by
  side, the end one goes under the other, never cut. Within the limit the bar is the accent on a
  track that stands for the limit; over it, the bar stands for what was spent, all red, with a gap
  where the limit falls, as a range's bars draw a part over what it had. A budget's page has Edit at
  its header's end and the month bar, on the period Budgets shows: changed on one, it's changed on
  the other. It starts the same way: "Spent", the figure, the bar, and "Of 400.00 EUR" with what's
  left or over; over more than a month, "Of" is what it allows over all of them (A budget over a
  period, above). Then Month by month: the six months that end in the one shown, none before the
  first recorded one, each a bar against its limit, the shown one's name in bold; the finding counts
  the finished ones ("Within its limit in 4 of the last 5 months"), and their average is in grey.
  Over any other period, the bars are its own months, or its years, none before the first recorded
  month either.
- **Budgets:** a month's Spending money left ends in its finding: while the month runs, how it keeps
  to an even pace; before it starts, what's left a day ("20.65 EUR a day"); once it's finished,
  "440.00 EUR not spent" or, in red, "280.00 EUR over". A month that isn't this one is named
  ("Of 740.00 EUR in December"). The Salary split is one stacked bar over a row a bucket, the
  amounts plain, as the title says they split the salary. A share worked out is to a tenth of a
  percent on the tab, the sheet and the range alike ("29.6%"), and a split's come to 100.0%
  (`tenthsOfWhole`). In the buckets' sheet a row has its amount level with its name and its share
  with the note under that, a field around either or not, and under the bar the spending money is
  "42.72 EUR a day", or "440.00 EUR left today" on the month's last day, with what it was, while the
  draft changes it, in grey after a small tick like the bar's mark. Over a range, the finding counts
  finished months ("in the 5 finished months") and names the ones that went over ("Over in Jul and
  Sep"); Budgets kept counts times, a budget in a month each ("11 of 15 times", "3 budgets in 5
  months").
- **Marks:** a chart's essential marks (lines, bars, points, limits and their keys) are drawn at
  full strength, 3:1 at least against the panel in light, dark and minimal colors. What isn't final
  shows by its shape, never by fading: a dashed line for what's planned or charged later, a dotted
  one for a likely course or a pace, a light fill inside a full-strength edge (`lightFilled`) for an
  amount that can still change (a month not finished yet, a planned split, the usual pace), and an
  outline (`outlined`) for a month or year a range only partly covers. The fill under a balance's or
  a value's line is light and even, down to its chart's foot (`lineOverArea`). A limit is a grey
  tick; a bar gone past its limit is red, with a gap where the limit falls. A key is drawn like its
  mark (`LegendMark`), and a legend lists only what its chart draws. A category's or an account's
  own color is drawn as everywhere, only softened (`asItemColor`), its name and its figure beside
  it, or in its row, whose dot has the same color; in minimal colors its grey keeps 3:1 against the
  panel (`asMark`), and a donut's parts take theirs by their place (`partGreys`). On an investment's
  page a value's line has no fill: what's between it and the money put in is lightly shaded
  (`ShadeAlpha`), green for a gain and red for a loss, and the cash that isn't invested grey. It's
  dotted where no update came for more than 6 months, as a note says, and its updates' dots get
  smaller as they crowd, or go.
- **Legends:** a panel's legend is at the end of its title's row or, where the two would meet, under
  the title, its keys side by side, on as many lines as they need. Where the title changes with the
  range, as over Trends' net worth, it's under the title over all of them (`legendUnder`), so the
  chart stays where it is. Where a day held is read in the legend's place, as Day by day's, Next 30
  days' and an investment's updates are, there's room from the start for the longest it can read
  (`widestLegend`), under the title where that doesn't fit beside it, so nothing moves under the
  finger.
- **Dates under a chart:** over more than a year, Trends' charts name each January and the first month
  there is. No two touch (`MonthLabels`): the first month's gives way to a January near it, and where
  the Januaries themselves have no room, every other one is left out, or more. Where a narrow phone
  or larger text leaves the months' short names no room, in the simulator too, they turn into
  initials with a month picked, and with none, as in an answer, every other one is left out, or
  more. Initials with no room are left out the same way, never the picked month's. An investment's
  graph goes by the day, so a month's name is under the middle of the part of it there is and, where
  every month is named, one with less than half its days there has none. Two dates of one's own are
  at the graph's ends (`GraphDates`), by their day for three months or less and by their month for
  more, with the 1sts or the Januaries between them where they all have room.
- **Names along a chart:** Pressure's 80% and 100% are named at the end of their lines, in a strip no
  bar comes into, so that the names read over any bars. So are the round amounts an investment's value
  is drawn over (`AmountAxis`), on the right, next to the latest one: four parts at most, fewer in
  large text, from a line under the least amount, as what it's worth changes little beside what it
  is. They're whole where they all can be, and from 100k on shortened together, unless that would
  round one. The amounts under Three months ahead are left out as the dates are where they have no
  room beside each other (`LabelsWithRoom`). When you spend's parts of the day, too few to leave one
  out, are on two lines instead, every other one lower.
- **Page headers:** every page has the same header (`PageHeader`), so nothing jumps from one to the
  next: its title in 24 sp, centered on a row 48 dp tall, 20 dp below the status bar. A page opened
  from another has the arrow that leaves it at the row's start, where Home has its menu button, and
  its title 16 dp after it, as far from the button as the arrow is from the button's edge; a tab has
  its title there. At the end are the page's own round buttons, 48 dp each and 8 dp apart, whose
  names TalkBack reads, Delete last and red; before Insights' is a pill as tall, Clear, once
  something was asked. What's under the row starts 16 dp below it, or 8 dp for a grey line that goes
  with the title. A title is never cut or made smaller: too long for its room, it goes on onto a
  second line, and where one of its words has no room beside the buttons, it goes under them. Where
  12 dp after the arrow saves it a line, as it does Categories' on a phone 360 dp wide, it starts
  there. The header scrolls away with its page; where it stays, as in Reports, Expenses, Insights
  and a budget's page, it's solid, and on Expenses, Income and a budget's page, once the total under
  it has scrolled away, the total takes the title's place ("Expenses 1,480.00 EUR",
  `TotalPageHeader`). An account's, a category's or a loan's page has its arrow in the same place,
  on its color, and its name under it, whole: "(excluded)", "Borrowed" or "Lent" goes under a name
  that leaves it no room. Each of onboarding's steps has its arrow there too, its title under it, 24
  dp from the screen's side, and Skip at the row's end where the step can be skipped. The arrow
  leaves a page; a × closes what lies over one, an editor or a sheet. The page that only searches
  has the arrow in its field.
- **Headers:** an account's, a category's or a loan's colored header stands 1.15:1 or more off the
  page, in light, dark and minimal colors (`headerTintOver`): a tint fainter than that takes as
  much more of its color as it needs, and a color itself too near the page goes on toward the
  page's text color.
- **Home's header:** the menu button, three lines, at the start and the month at the end, each 24 dp
  from the screen's edge, on the row every page's header is on. Both scroll away
  with the list and return at the top. The button opens quick access in the add
  menu's panel (`MenuPanel`), grown down out of the button's corner: its start the button's, its
  top 8 dp under it, as wide as its widest row but stopping 24 dp from the end edge, and 16 dp above
  the navigation bar, past which its rows scroll. As the + turns into an x, the button turns a
  quarter turn toward the panel, clockwise or, right to left, counterclockwise, and back as it
  closes. A row closes the menu as its page opens, and no page keeps it open under it: Back always
  finds Home with it closed. TalkBack reads the button as "Quick access", or "Close" while the menu
  is open, as the + reads "Add transaction" or "Close". At the end of the balance's row, the eye
  hides every amount or shows them again: a neutral round button, open while they show and crossed
  out while they're hidden. TalkBack reads what a tap does, "Hide amounts" or "Show amounts".
- **Home's month:** under its two totals, what they come to, a line each in the same size, with no
  line drawn under them. First the cash flow, green with a + or in red, left out when it's 0. Then,
  in the month running today and with a salary to split, what's left a day, in the text's color:
  "Left a day: 34.72 EUR", "Left today: 84.60 EUR" on the month's last day, and "nothing", in red,
  once it's below zero. While amounts are hidden both lines stay, without their amounts, and
  Settings' "Left a day on Home" takes the second one away, on the balance widget too.
- **Copy:** sentence case, no emoji or exclamation marks, and no final period on a label, a
  caption or a one-sentence hint. Time is "finished" ("the 5 finished months", "Not finished yet"),
  never "over", which is only for spending past what it had ("90.00 EUR over", "Over in Jul and
  Sep").
- **Empty screens:** a grey icon that isn't a button, a title in the text's color, then a line each
  on what goes there and how to add it, naming the button as it looks ("the + button", "the buttons
  above"), never one that isn't on screen. A list that's empty only for now says so, as Loans does
  with every loan paid back ("All paid back"), never that there are none. Insights, a chat, has
  Nivy's mark and questions to start from instead. A page that can start two ways has one empty
  state: Budgets, with neither a salary nor a budget, shows Split your salary and its filled Set up
  buckets, then a grey line that brings in the other way ("Or add a budget for a category") and its
  outlined Add a budget.

### Text in panels

- **One fact a line:** a second figure, a reason or a date range starts a new line, never after
  ", " or ". " in the same note. Out of the ordinary is the exception, kept as it is: each row's
  note is one sentence, its day first ("Nov 5, your biggest Shopping purchase since March").
- **A finding names what it's of** where a panel beside it could read the same ("Balance heading
  for 6,950 EUR by Nov 30", "Spending heading for 1,240 EUR by Nov 30"). A chart has one finding;
  with nothing for it to compare, as on March 30th after February, the next fact up is the finding.
  Return by year has none: its rows say it all.
- **An average** is a dashed grey line over the bars, named in the legend ("Average") and said as
  the finding ("42.10 EUR a day on average"), never written on the chart.
- **Left out under a chart** says of what ("10,000.00 EUR of spending left out"), and what the
  income leaves out goes under the tile that counts it, Saved, at the page text's edge.
- **One measure** for a chart's bars and the numbers under them, named over them ("Share of
  spending"); a bar with nothing in it says "None", never 0%.
- **Hours** are in the phone's clock, an en dash between them ("6:00 AM–12:00 PM", "06:00–12:00"),
  as `dayPartHours` writes them.
- **Grey is context:** dates, counts, sources, units, in `ContextNote`. The figure a panel answers,
  or that's acted on (left, over, can cost, to spend), is in the text's color, or green or red.
- **Two grey lines at most** under a finding: a third fact becomes a row, its name at the start and
  its figure at the end in the text's color, or a note of its own.
- **Gesture hints** ("Tap…", "Drag…", "Hold…") only where nothing on screen shows the gesture, alone
  on their line, never in a sentence with a figure.
- **Spacing:** 4 dp between the lines of one note, 12 dp between notes; no 2 or 6 dp.
- **Say what a number is** beside it: no bare "Between X and Y", no "Label:" openers ("Now:", "So
  far:"). Likelihood as a whole percentage, never 0% or 100% ("under 1%", "over 99%", as
  `likelihood` writes it): "risk" for something bad ("13% risk of dipping below it by then"),
  "likely" for a range ("80% likely between …"); simulations named only where their count shows.
- **Names whole:** a label never cuts a name to make room for a suffix; the suffix moves or wraps. A
  row's name, and what's said under it, go on onto more lines beside its amount (`InfoRow` with
  `wrapsTitle` and `wholeNote`).
- **Kept together:** a count and what it counts ("3 of 5 months", "5 finished months"), and an
  amount and its code, are joined by no-break spaces, so a note breaks between facts, never in one:
  `keptAmount` writes an amount so, and `unbroken` and `amountsUnbroken` join words already written.
  A count too long for one line in large text breaks once, at its "of" ("4 of" / "the last 5
  months"), so that no word is cut.
- **Definitions and footnotes:** one a line, three lines at most.

### Home screen widgets

- **Two widgets:** the balance widget (`widget:balance`) is Home in small. The add widget
  (`widget:add-transaction`) is three buttons that add a transaction. The launcher offers it at two
  sizes, and how large it's made says what it shows, not which of the two it is. Both are in the
  app's theme, accent, minimal colors and corner radius, read from what's stored, as they're drawn
  without the app too.
- **The app's font:** a launcher can't load it, so a widget's text is drawn as pictures of it,
  white, which the launcher tints (`WidgetText`), in the app's text sizes with their lines
  (`WidgetTextSize`), never in Glance's own `Text`. TalkBack reads a text once, whole, however many
  lines or colors it's in, and the balance with its label, before the month's name beside the label.
- **By its room:** a widget is drawn for the very size it has (`SizeMode.Exact`), never by how many
  cells that is, as a cell is wider on one phone than on another. One function works out all that's
  drawn before any of it is, by a ruler for the text (`WidgetRuler`): `layOut` for the balance
  widget, `addThirds` for the other. So nothing is cut, at any font size: `WidgetLayoutTest` and
  `AddThirdsTest` hold it from the smallest widget to one across a tablet. A new look or a new line
  goes there, not into the composable, which only draws what it's told.
- **From right to left:** on a phone set to Arabic, say, the launcher lays a widget out from the
  right, its words still English. Padding that differs between start and end goes through
  `paddingBySide`, never through Glance's own or `absolutePadding`, and `WidgetText` keeps the parts
  of a line from left to right.
- **What the balance widget shows:** "Active balance" over the balance, always. A low one has, from
  240 dp wide, what was spent under it, and Expense and Income beside it; a narrower one has the
  balance alone. A tall one has the month's income and expenses in tiles, over Add expense: under
  240 dp wide in one tile, or only what was spent; from there on in a tile each, with the month's
  name at the end of the label's line, or over the tiles where it's too long, and the other two's
  buttons beside Add expense. It's tall from 186 dp where the tiles fit. Where they don't, it has
  its buttons at the foot from 198 dp, or from 140 under 240 dp wide: the balance is then in the
  middle of the room over them, with what was spent under it if that fits. From 298 dp tall, what
  the month comes to is under the two tiles, by the rules of Home's month. While the app is locked
  it says only that, with no buttons.
- **What gives way:** as the room gets less, the other buttons get narrower, then Add expense loses
  a word, then what's under the balance goes, then the buttons after the first. Beside the balance a
  button is there only while the balance fits next to it on one line, at 24 sp with two of them and
  at 20 with one. What the month comes to never makes the balance smaller, and neither the tiles nor
  the buttons under it make it smaller than 16 sp: they go instead, the tiles first. The balance and
  its label stay, whole.
- **An amount on a widget** is never cut, nor its number broken: its code goes onto the next line,
  and only where that has no room either is it a size smaller, 12 sp at the least. Only beside a
  button, and in the one tile of a narrow widget, which have no line to spare, does it get smaller
  first. The two totals are always alike, in size and in lines. Where even 12 sp has no room, as in
  the smallest widget at the phone's largest font size, the balance and its label, or the words that
  the app is locked, are drawn smaller, by as little as it takes. From 100k on an amount is short,
  the balance too, which Home has in full, but not what the month comes to.
- **The month in a sentence:** "Spent 1,187.65 EUR in Dec", or "in December" on a line of its own,
  or, in the one tile and where that's too wide, "Spent in Dec" over the amount; "since Nov 25"
  where months start on another day than the 1st. Elsewhere the widget names it as Home's month chip
  does. A date is never broken: days on two lines are broken between the two.
- **Its corners:** the widget's own are the app's radius, half circles at the most. Its tiles and
  buttons are 8 dp in from its edges, or, in corners too round for a button 48 dp tall to follow,
  further in, as far from the curve as from the sides; their radius is the widget's less that, 4 dp
  at the least (`WidgetCorners`). Buttons beside the balance are in the middle of the height, and 12
  dp from the end where the text leaves room. Text on the page lines up with the text in the tiles,
  12 dp further in than they are, or 8 in a widget under 240 dp wide, where a balance alone, with
  nothing to line up with, starts 12 dp in. No text is under a curve, the widget's or a tile's.
  Before Android 12 a widget can't round anything from code: it has its drawables' corners, 16 dp,
  and 8 for its tiles and buttons.
- **Its buttons:** expense, income, transfer, in that order everywhere. Expense is the main one, in
  the accent. On the balance widget the others have the outline, as filled they'd look like the
  tiles; on the add widget, which is all buttons, they're filled with the panels' grey. Income's
  glyph is green, or in the text's color in minimal colors. TalkBack reads what a button adds, "Add
  expense", whatever is drawn on it. Anywhere else on the balance widget a tap opens Home.
- **Whole thirds tapped:** the add widget is three equal thirds with nothing between them, and a tap
  anywhere in one adds what it names, on the gaps and the edges too: two cells wide, a block can be
  narrower than a finger needs, while a third is 48 dp from 144 dp wide on. A press shows on the
  block alone, as in a track. The three show the same, the first that fits all of them: the glyph
  over the word, beside it, or alone, and smaller, not cut, where a block has no room for it, as one
  cell wide.
- **Drawn again:** as the app is left, and at once as a setting changes that both draw with, or that
  hides amounts, locks the app, writes numbers or names the month (`balanceWidgetChanges`). The
  base currency and what's left a day wait until the app is left, and so can the corner radius. What
  changes on the phone shows once the widget is next drawn: its font size, and before Android 12 its
  light or dark, which the launcher follows by itself from there on. The balance widget is drawn
  again without the app too, as a payment from a notification is added or undone, and as its figures
  change by themselves (Another day, above). It draws what its worker last read, which Glance keeps
  as one text, through an update of the app too: a value new to it needs a default to go by while
  it's missing (`Shown`). One that hides amounts is `@Required`: without it nothing kept is drawn.
  Its look isn't kept, but read as it's drawn, like the add widget's (`WidgetLookSettings`).
- **The picker's pictures** (`preview_widget_*`, in `shared:ui:core`) are the widgets as they're
  drawn, in light and Nivy's accent, with corners of 16 dp and nothing outside them: four cells by
  two for the balance widget, four by one and two by one for the others. A change to how a widget
  looks changes its picture too.

## Files

Keep a file under about 600 lines; none of the app's own is over 800, only a few tests are. Split a
screen by part, in the same package: the entry point and layout, its sections and its dialogs. What
another file of the split uses becomes `internal`.

## Errors

- Detekt flags a swallowed exception and a catch of `Exception` or `Throwable`. Catch what can
  be thrown. Where any failure has to end the same way (a result, a message), keep the catch-all
  with the reason beside it, and rethrow `CancellationException` in coroutines.
- A failure of something the user did (a save, an import, a download) is shown, not only
  logged. A view model writes what the person asked for through `UserWrites.save(message) { }`
  where a button adds, saves or pays, as the phone clicks for it, and through
  `UserWrites.run(message) { }` for the rest: when the database, or the settings' file, refuses, they
  show the message, and the screen stays as it was. `UserWrites.refuse(message)` says why a save
  isn't tried.
- A write the phone has no room for never closes the app. A setting shown before it's written goes
  back to what's kept when `UserWrites` says it wasn't; what the app notes by itself, that nobody
  asked for (the account last chosen, when a backup was saved), is only logged; and exchange rates
  or consumer prices that can't be stored end as a failed download. What the rates are downloaded for,
  a new base currency or "Back to the market rate", isn't saved then either, and its message says so.
- Android can close the app while its file picker is open, and what waited for the file goes with
  it. `RootViewModel` then says that the file wasn't saved, or that nothing was imported, and to
  start again, and deletes the empty file just made; only the weekly backup's folder goes on by
  itself.
- Time in the file picker counts for the app lock, which gives it a minute at least. The file picked
  is still saved or read once the app is locked; what then shows over the app, as a share sheet,
  waits for the unlock (`RootViewModel.onceUnlocked`).
- Nothing of a payment read from a notification is ever logged, nor the message of a failure on its
  way in, which can hold it: `orLogged` logs only its kind and where it was.

## Checks

- Kotlin compiler warnings fail the build, its extra ones too, detekt allows no issue, and lint
  fails on errors and on any security finding, its own or from Google's further rules.
- The text fields call `BasicTextField` with a value and its changes, which Compose 1.13 deprecates
  for a field that holds its text itself (`TextFieldState`). Until they move to it, each says so with
  `@Suppress("DEPRECATION")`.
- zizmor allows no finding in the workflows. An action is pinned to a commit with its release beside
  it (`@3d3c42e5… # v7.0.1`), as a version can be moved to other code; Dependabot raises both, once
  a release is a week old. A checkout doesn't keep the run's token (`persist-credentials: false`).
  `uvx zizmor .` runs it on your machine.
- CodeQL fails on a critical or high finding. A false alarm passes once
  `config/codeql/false-alarms.txt` says why it is one.
- Unit tests: JUnit 4 with kotest matchers and MockK, named in backticks, with `// given`, `// when`
  and `// then`. A clock stopped at a time (`FixedTimeProvider`), times in UTC (`TestTimeConverter`)
  and dispatchers that run at once (`TestDispatchersProvider`) live in `shared:base-testing`, which
  the next two hand on. Fake DAOs, and settings kept in memory (`InMemoryPreferencesDataStore`),
  live in `shared:data:core-testing`, and what the screens' tests share in `shared:ui:testing`:
  `NivyPreview` gives a page the app's theme, state and clock, `wordsOn` reads what a text says on a
  day, `phoneAt2x` is the phone for a picture that keeps its pixels, `PhoneWindow` gives a page the
  phone's bars and its keyboard, `PanelsFrame` puts panels in it as an answer has them,
  `PageTapTest` taps a page and its sheets by what they read, `HiddenAmountsTest` finds the amounts
  still read on a page and its sheets while the app hides them, `LaidOutTest` finds what's level
  with what and what's cut, at any width and text size, `onWallpaper` gives the phone a picture for
  wallpaper, `FingerTest` moves a finger over a page, for what the page does and what the phone
  clicks or ticks meanwhile, `TestLock` locks and unlocks the app over a page, `SplitNumbers` splits
  a month's salary over the transactions a test gives it, and `HomeScreenWidget.kt` inflates a
  widget, lays it out and reads it as a launcher does, on a phone set to Arabic too (`inArabic`).
- Screenshot tests (Paparazzi) cover light, dark and minimal colors. After a UI change, record
  their reference images on CI (Actions > Build > Run workflow > `record-screenshots`, on your
  branch). The run's `screenshots` artifact holds the changes as a patch: apply it at the
  repository root with `git apply screenshots.patch`, then commit and push. CI never pushes
  itself: a pull request only counts the checks of a push like yours.
- What a screenshot test draws, a page with sample data, lives with the tests (`...Sample.kt`), never
  in the app's code, and there are no `@Preview` functions: the pictures show more, and are checked.
- To see a UI change before recording anything, `scripts/previewScreenshots.sh AccountsPanel`
  runs only the screenshot tests whose class matches, in seconds once the build is warm. It
  records nothing, and writes a sheet a test to `build/screenshots/`: each picture beside its
  reference image, in each of the test's colors. `--as A`, then `--as B` after changing the code,
  puts the versions side by side.
- On CI two machines share the unit and screenshot tests (`scripts/testTasks.sh`), and a module that
  didn't change takes its results from the cache. At night all of them run again on `main`, as some
  use random data.
- CI's jobs start from saved Gradle caches. The test job completes them with the libraries of every
  module (`downloadLibraries`), so a new library or module needs no change to the workflows.
- Instrumented tests (`src/androidTest` in `shared:data:core` and `shared:domain`) cover what
  needs a real database or real files: migrations, balances, backups.
- `main` takes changes through pull requests only, squash-merged, once these checks pass:
  `checks`, `build`, `test`, `demo`, `device`, `lint`, `Analyze (java-kotlin)`, `submit` and
  `review`.
