# Insights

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

## Adding a panel to answers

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
