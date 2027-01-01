# Home screen widgets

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
  the month comes to is under the two tiles, by the rules of Home's month (in [pages.md](pages.md)).
  While the app is locked it says only that, with no buttons.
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
  change by themselves (Another day, in [design.md](design.md)). It draws what its worker last read,
  which Glance keeps as one text, through an update of the app too: a value new to it needs a
  default to go by while it's missing (`Shown`). One that hides amounts is `@Required`: without it
  nothing kept is drawn. Its look isn't kept, but read as it's drawn, like the add widget's
  (`WidgetLookSettings`).
- **The picker's pictures** (`preview_widget_*`, in `shared:ui:core`) are the widgets as they're
  drawn, in light and Nivy's accent, with corners of 16 dp and nothing outside them: four cells by
  two for the balance widget, four by one and two by one for the others. A change to how a widget
  looks changes its picture too.
