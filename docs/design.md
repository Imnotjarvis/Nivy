# Design

What holds for more than one page. What one page alone shows is in [pages.md](pages.md), under its
name.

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
(Home screen widgets, in [widgets.md](widgets.md)).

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
  quarter circles, all Android draws there (Home screen widgets, in [widgets.md](widgets.md)).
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
  in [pages.md](pages.md)). Only an account's balance can be below zero, with a +/- button beside
  the ×; anywhere else, a sum that comes to less than zero shows it in red, and Enter doesn't take
  it. Where whole numbers alone are allowed, there's no separator.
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
  the balance widget's, whose totals alone can get smaller (Home screen widgets, in
  [widgets.md](widgets.md)). A category's tiles and an investment's open nothing, so only their
  buttons take a tap.
- **Figures that add up:** where a page's net counts what its tiles leave out, as Reports' cash
  flow counts the transfers its totals may not, a grey line under the net says what that was
  ("Including 300.00 EUR transferred out"), so the net follows from the figures beside it. A
  panel's rows add up to its total: Buckets so far's Spending money counts the running month's
  money too, with a line saying how much of it that is ("520.80 EUR of it is this month's").
  Balance's after planned payments has, in grey under it, what's planned by the period's last day,
  with its sign ("-688.54 EUR planned by Nov 30", or "Nothing planned by Nov 30"), so it follows
  from the active balance over it.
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
- **Pages of panels:** an import's pages and those of the payments from notifications are
  `PanelPage`s: a header that stays, a grey note under it where there's something to say of the whole
  page, panels of `PanelRow`s, or of `SettingRow`s where they're settings, and the main action, if
  there's one, at the foot, as wide as the panels. What it still waits for is said over it ("Pick at
  least one").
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
  period, in [numbers.md](numbers.md)). Then Month by month: the six months that end in the one
  shown, none before the first recorded one, each a bar against its limit, the shown one's name in
  bold; the finding counts the finished ones ("Within its limit in 4 of the last 5 months"), and
  their average is in grey. Over any other period, the bars are its own months, or its years, none
  before the first recorded month either.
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
  row's name, and what's said under it, go on onto more lines beside its amount (`InfoRow`).
- **Kept together:** a count and what it counts ("3 of 5 months", "5 finished months"), and an
  amount and its code, are joined by no-break spaces, so a note breaks between facts, never in one:
  `keptAmount` writes an amount so, and `unbroken` and `amountsUnbroken` join words already written.
  A count too long for one line in large text breaks once, at its "of" ("4 of" / "the last 5
  months"), so that no word is cut.
- **Definitions and footnotes:** one a line, three lines at most.
