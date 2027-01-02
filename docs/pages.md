# What each page shows

In the order of the app: the tabs, with an investment's page after Accounts; the editors; what Home's
menu opens; and what Settings opens. What a page shares with another, as Budgets and Balance do a
budget's bar, is in [design.md](design.md): search that for the page's name too. Insights has a file
of its own, [insights.md](insights.md).

## Home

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

## Accounts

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

## An investment's page

- **Return by year:** under an investment's graph, once there are two rows or more, the latest
  first: a year, what it returned at the end, green or red ("+7.6%"), its bar, and in grey what it
  gained or lost. The bars are on one scale, a gain's to the right of zero and a loss's to its left;
  this year's, "2026 so far", is lightly filled. A year ends at the update nearest to its end, in
  December or January. With none, it goes with the next ("2022 and 2023"), by what they returned a
  year ("+4.8% a year"), and a grey line says so. One finished without it, and with none after, says
  up to when ("Up to Jun 14, 2025"). A return leaves cash out: what an update finds beyond the cash
  there was (Cash, below) counts as the latest money moved in, still waiting, and only the rest as
  sold; or all of it as sold, where the money left invested would have returned more than half, or
  lost more than a third, since the update before. Cash there was isn't checked so: bought with and
  sold again between two updates, it counts as having waited.
- **Cash:** where the last update has cash, what moves in after it waits as cash too, until the next
  one, and what's taken out comes from the cash first and, once it's spent, from the investments
  (`cashAfter`). The moves are taken one by one, so what's put in later is cash again, and doesn't
  pay the investments back; at one time, money in counts before money out. Where the last update
  has none, all that moves is invested.
- **Value updates:** an investment's values, a row each, the latest first. Under its day, when the
  one before was and what moved in or out since ("Since Oct 4, 300.00 EUR in"), and under the value
  how much more was gained since then, green or red with its sign, or "0.00 EUR" in grey. The first
  has the money invested by then, and all it had gained. More than five are the latest four and
  "Show all 8", as in an import's result (`shownOf`); once shown, they all stay while the page is
  open.

## Budgets

- **Left out:** what the salary's split leaves out of the statistics, on the month's Salary split
  and the range's Where the salary went, is a row each under the buckets (`LeftOutRows`): a grey
  name, as it's context, that wraps rather than being cut, and the amount at the end, as in
  "Income left out" with "10,000.00 EUR".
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

## Trends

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

## Editors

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

## Search

- **Search:** it finds a transaction by its title, its note, its amount, and the name of its
  category, its account, either account of a transfer or one of its tags, with or without the #. An
  amount is found by the digits typed, however its thousands and decimals are set apart: "24" finds
  24.00 to 24.99, "24.5" finds 24.50 to 24.59, and "24.50" that one alone. Search opens from the
  first row of Home's menu, and from the bar that pulling Home's list down shows. Before anything is
  typed, it lists nothing.

## Settings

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

## Planned payments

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

## Loans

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

## Reports

- **A report's charts:** under its totals, one panel has where the money went, By category, and its
  income and expenses By month, one at a time behind a switch (`ReportChartsPanel`). One with nothing
  to compare isn't offered, as one category's expenses or one month: the other then has no switch,
  and with neither there's no panel. Both count what the totals do (`ReportChartsUseCase`): what was
  paid and isn't left out of the statistics.
- **By category** is the flow chart Insights has (`FlowChart`): the income into the categories, the
  largest first, the transfers out, less those in while they aren't counted, and the cash flow, in
  green. Past six categories the smallest are "Others". Where more went out than came in, or more
  was transferred in than out and isn't counted, the income isn't all it came from, so the expenses
  are split instead; so they are while the income is hidden. With some amounts hidden, its own among
  them, it isn't shown, as how wide its streams are would tell.
- **By month** has a pair of bars a month and, in words, the one that cost the most and the picked
  one's income and expenses, the last's until another is tapped. The months go from the first with
  anything in it to the running one, drawn as not finished yet, or to where the period ended; one
  that the period has only some days of is outlined. Past three years it's By year.

## Exchange rates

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

## Payments from notifications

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

## Imports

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
