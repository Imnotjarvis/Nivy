package com.nivy.widget.balance

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.WidgetTextSize
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import com.nivy.widget.look.WidgetTextSize.Sp16
import com.nivy.widget.look.WidgetTextSize.Sp20
import com.nivy.widget.look.WidgetTextSize.Sp24
import com.nivy.widget.look.WidgetTextSize.Sp32
import com.nivy.widget.look.WidgetWeight
import com.nivy.widget.look.sizeOf

/**
 * What the balance widget draws in the room it has, worked out by [layOut] before anything is drawn: which
 * of its looks, each text's size and lines, and which buttons, how wide and with which words. What isn't
 * said is always the same: the gaps in the looks' own comments, and the blocks' inset ([WidgetCorners]).
 */
internal sealed interface WidgetLayout {
    /** While the app is locked: that it is, in the middle, [textScale] as [Small] has it. */
    data class Locked(val text: WidgetLines, val textScale: Float = 1f) : WidgetLayout

    /**
     * Under 240 dp wide and too short for [Column], or with no room for more: the [balance], [gap] under its
     * [label], [start] in from the side and in the middle of the height. All of it is drawn [textScale] times
     * as large as the phone's font size makes it: once, but where the widget is too small for even that.
     */
    data class Small(
        val label: WidgetLines,
        val balance: WidgetLines,
        val gap: Dp,
        val start: Dp,
        val textScale: Float = 1f,
    ) : WidgetLayout

    /**
     * From 240 dp wide, but too short for [Page]: the [balance] under its [label], and, 4 dp under it, what
     * was [spent]; at the end the [buttons], [buttonHeight] tall and 64 dp wide each, 8 dp apart.
     */
    data class Short(
        val label: WidgetLines,
        val balance: WidgetLines,
        val spent: WidgetLines?,
        val start: Dp,
        val buttons: List<ShortButton>,
        val buttonHeight: Dp,
        val end: Dp,
    ) : WidgetLayout

    data class ShortButton(val add: WidgetAdd, val form: AddForm)

    /**
     * Under 240 dp wide and tall enough: from [top] under the widget's top, the [balance] under its [label],
     * then the month's [tile], which takes the room left, and [button] across the foot, 48 dp tall, each 8 dp
     * under what's over it. Where the tile has no room, as in large text, what was [spent] takes its place, if
     * it has, 4 dp under the balance, and they're all in the middle of the room over the button.
     */
    data class Column(
        val top: Dp,
        val label: WidgetLines,
        val balance: WidgetLines,
        val start: Dp,
        val tile: MonthTile?,
        val spent: WidgetLines?,
        val button: AddForm,
    ) : WidgetLayout

    /** What [Column] says of the month, in one tile. */
    sealed interface MonthTile {
        /** Its name, then 4 dp under it its [income] and its [expenses], each 8 dp after a [glyph] so large. */
        data class Figures(
            val month: WidgetLines?,
            val income: WidgetLines,
            val expenses: WidgetLines,
            val glyph: Dp,
        ) : MonthTile

        /** Where both have no room, the one that counts most here, under a [label] that says what it is. */
        data class Spent(val label: WidgetLines, val amount: WidgetLines) : MonthTile
    }

    /**
     * From 240 dp wide and tall enough, Home in small. From [top] under the widget's top, the [balance] under
     * its [label], the month's name at the end of the label's line ([monthAtEnd]) or, where it's too long, on
     * a line over the tiles ([monthOverTiles]), 4 dp over them; [underBalance] further down the [tiles]; at
     * the foot the [buttons], 48 dp tall. Where there's room, the month's [lines] are between the two, in the
     * middle of the room the tiles leave. Where the tiles have no room, as in large text, it's as in [Column].
     */
    data class Page(
        val top: Dp,
        val start: Dp,
        val label: WidgetLines,
        val monthAtEnd: WidgetLines?,
        val balance: WidgetLines,
        val underBalance: Dp,
        val monthOverTiles: WidgetLines?,
        val tiles: Tiles?,
        val spent: WidgetLines?,
        val lines: List<WidgetLines>,
        val buttons: PageButtons,
    ) : WidgetLayout

    /**
     * [Page]'s two tiles, side by side, each its label, after a glyph where that fits both, and 4 dp under it
     * its total, both totals alike. They're [height] tall, or, where it's null, take the room left.
     */
    data class Tiles(
        val incomeLabel: WidgetLines,
        val income: WidgetLines,
        val expensesLabel: WidgetLines,
        val expenses: WidgetLines,
        val glyphs: Boolean,
        val height: Dp?,
    )

    /** [Page]'s buttons: Add expense, as [expense] has it, takes the room that the [others] leave. */
    data class PageButtons(val expense: AddForm, val others: Dp)
}

/**
 * How a widget [size] large says its [words]: the look for its room, and in it the first way that fits, by
 * the [ruler]. As room runs out, the buttons get narrower first, then what's under the balance goes, then
 * the buttons after the first. The balance and its label are always there, whole. A widget too small for
 * them even in the smallest text, as at the phone's largest font size, draws them smaller, and that's all.
 */
internal fun layOut(size: DpSize, corners: WidgetCorners, words: WidgetWords, ruler: WidgetRuler): WidgetLayout =
    when (words) {
        is WidgetWords.Locked -> locked(size, corners, words, ruler)
        is WidgetWords.Open -> WidgetRoom(size, corners, words, ruler).layout()
    }

private fun locked(
    size: DpSize,
    corners: WidgetCorners,
    words: WidgetWords.Locked,
    ruler: WidgetRuler,
): WidgetLayout.Locked {
    val ways = words.text.ways(LockedSizes, weight = WidgetWeight.Semibold)
    return (listOf(1f) + TextScales).firstNotNullOfOrNull { textScale ->
        val scaled = ruler.at(textScale)
        ways.firstOrNull { way ->
            val spare = size.height - scaled.height(way)
            spare >= 0.dp && scaled.width(way) <= size.width - max(SmallInset, corners.curveAt(spare / 2)) * 2
        }?.let { WidgetLayout.Locked(it, textScale) }
    } ?: WidgetLayout.Locked(ways.last(), TextScales.last())
}

private class WidgetRoom(
    size: DpSize,
    private val corners: WidgetCorners,
    private val words: WidgetWords.Open,
    private val ruler: WidgetRuler,
) {
    private val width = size.width
    private val height = size.height

    // From one side's blocks to the other's.
    private val acrossBlocks = width - corners.inset * 2

    private val label = words.balanceLabel.ways(Label, Tone.Gray)

    // GTQ is the one code that ends in a letter reaching under its line, where a tile's curve could cut it.
    private val overLetters = if (words.expenses.code.endsWith('Q')) OverDeepLetters else OverLetters

    // Each way to draw the balance, largest first, with each to draw its label.
    private fun tops(sizes: List<WidgetTextSize>): Sequence<Top> =
        words.balance.ways(sizes).asSequence().flatMap { balance -> label.map { Top(it, balance) } }

    private inner class Top(val label: WidgetLines, val balance: WidgetLines) {
        val width: Dp = max(ruler.width(label), ruler.width(balance))
        val height: Dp = ruler.height(label) + ruler.height(balance)
    }

    fun layout(): WidgetLayout {
        val wide = width >= WideFrom
        val withTiles = when {
            height < TilesFrom -> null
            wide -> pageWithTiles()
            else -> column(withTile = true)
        }
        val overButtons = withTiles ?: when {
            height < (if (wide) TallFrom else ColumnFrom) -> null
            wide -> pageWithoutTiles()
            else -> column(withTile = false)
        }
        return overButtons ?: (if (wide) short() else null) ?: small() ?: smaller()
    }

    // Glyphs and buttons keep their sizes, so with its text smaller than the font size the widget has none.
    private fun smaller(): WidgetLayout.Small = TextScales.firstNotNullOfOrNull { small(it) }
        ?: WidgetLayout.Small(
            label = label.first(),
            balance = words.balance.ways(Label).last(),
            gap = 0.dp,
            start = SmallInset,
            textScale = TextScales.last(),
        )

    private fun small(textScale: Float = 1f): WidgetLayout.Small? {
        val scaled = ruler.at(textScale)
        return tops(SmallSizes).flatMap { top -> listOf(LineGap, 0.dp).map { top to it } }
            .firstNotNullOfOrNull { (top, gap) ->
                val spare = height - scaled.height(top.label) - gap - scaled.height(top.balance)
                if (spare < 0.dp) return@firstNotNullOfOrNull null
                val curve = corners.curveAt(spare / 2)
                val start = max(SmallInset, curve)
                val room = width - start - max(corners.inset, curve)
                WidgetLayout.Small(top.label, top.balance, gap, start, textScale)
                    .takeIf { max(scaled.width(top.label), scaled.width(top.balance)) <= room }
            }
    }

    private fun short(): WidgetLayout.Short? {
        val buttonHeight = min(ShortButtonWidth, height - corners.inset * 2)
        return listOf(listOf(WidgetAdd.EXPENSE, WidgetAdd.INCOME), listOf(WidgetAdd.EXPENSE), emptyList())
            .filter { it.isEmpty() || buttonHeight >= ButtonHeight }
            .firstNotNullOfOrNull { shortBeside(it, buttonHeight) }
    }

    private fun shortBeside(buttons: List<WidgetAdd>, buttonHeight: Dp): WidgetLayout.Short? {
        val taken = (ShortButtonWidth + Gap) * buttons.size
        val smallest = when (buttons.size) {
            0 -> Sp12
            1 -> Sp20
            else -> Sp24
        }
        val beside = width - corners.textInset - corners.inset - taken
        // A button isn't there to make the balance much smaller, or to push it onto a second line, whose room
        // what was spent may need.
        val leavesBalance = buttons.isEmpty() || words.balance.ways(ShortSizes)
            .any { it.lines.size == 1 && it.size.size >= smallest.size && ruler.width(it) <= beside }
        if (!leavesBalance) return null

        return tops(ShortSizes).filter { buttons.isEmpty() || it.balance.lines.size == 1 }
            .flatMap { top -> (spentWays() + null).map { top to it } }
            .firstNotNullOfOrNull { (top, spent) ->
                val spare = height - top.height - (spent?.let { LineGap + ruler.height(it) } ?: 0.dp)
                // What's extra keeps off the widget's edges.
                if (spare < (if (spent != null) LineGap * 2 else 0.dp)) return@firstNotNullOfOrNull null
                val start = corners.textInsetAt(spare / 2)
                val end = if (buttons.isEmpty()) max(corners.inset, corners.curveAt(spare / 2)) else corners.inset
                val room = width - start - end - taken
                val widest = max(top.width, spent?.let(ruler::width) ?: 0.dp)
                if (widest > room) return@firstNotNullOfOrNull null
                WidgetLayout.Short(
                    label = top.label,
                    balance = top.balance,
                    spent = spent,
                    start = start,
                    buttons = shortButtons(buttons, buttonHeight),
                    buttonHeight = buttonHeight,
                    // Further in than blocks are elsewhere, as far as the text leaves room.
                    end = max(end, min(ShortEnd, end + room - widest)),
                )
            }
    }

    // Both with their words, or neither.
    private fun shortButtons(buttons: List<WidgetAdd>, height: Dp): List<WidgetLayout.ShortButton> {
        val named = buttons.map { add ->
            AddForm.Over(if (add == WidgetAdd.INCOME) words.incomeButton else words.expense, Sp12)
        }
        val fit = named.all {
            val room = ruler.sizeOf(it)
            room.width <= ShortButtonWidth - LineGap * 2 && room.height <= height - LineGap * 2
        }
        return buttons.mapIndexed { index, add ->
            WidgetLayout.ShortButton(add, if (fit) named[index] else AddForm.Glyph)
        }
    }

    // On one line with the month short, then on two with its whole name.
    private fun spentWays(): List<WidgetLines> = words.spent?.let { spent ->
        listOf(WidgetLines(Sp12, listOf(spent.onOneLine)), WidgetLines(Sp12, spent.onTwoLines))
    }.orEmpty()

    private fun column(withTile: Boolean): WidgetLayout.Column? {
        val start = corners.textInsetAt(ColumnTop)
        val room = width - start - corners.inset
        val left = height - ColumnTop - Gap - ButtonHeight - corners.inset
        val tops = topsOverButtons(ColumnSizes, room)
        fun column(over: Top, top: Dp = ColumnTop, tile: WidgetLayout.MonthTile? = null, spent: WidgetLines? = null) =
            WidgetLayout.Column(
                top = top,
                label = over.label,
                balance = over.balance,
                start = start,
                tile = tile,
                spent = spent,
                button = mainButton(acrossBlocks),
            )
        return if (withTile) {
            tops.firstNotNullOfOrNull { over ->
                monthTile(left - over.height - Gap)?.let { column(over, tile = it) }
            }
        } else {
            tops.firstOrNull { it.height <= left }?.let { over ->
                val spent = spentUnder(over, room, left)
                column(over, top = middleOverButtons(over, spent, least = ColumnTop), spent = spent)
            }
        }
    }

    // The ways to draw the balance in this [room] across, over the buttons at the foot. Neither they nor the
    // month's tiles make it smaller than 16 sp: only its own width does.
    private fun topsOverButtons(sizes: List<WidgetTextSize>, room: Dp): Sequence<Top> {
        val across = tops(sizes).filter { it.width <= room }
        val least = minOf(LeastOverButtons.size, across.firstOrNull()?.balance?.size?.size ?: 0)
        return across.filter { it.balance.size.size >= least }
    }

    // What was spent, where the month's tiles have no room under the balance: what fits in [height] with it.
    private fun spentUnder(top: Top, room: Dp, height: Dp): WidgetLines? = (spentWays() + spentInTwo())
        .firstOrNull { ruler.width(it) <= room && top.height + LineGap + ruler.height(it) <= height }

    // As in a tile, "Spent in Dec" over the amount: the narrowest way to say it.
    private fun spentInTwo(): List<WidgetLines> = words.spent?.let { spent ->
        val label = spent.shortLabel.ways(Label, Tone.Gray).first()
        listOf(WidgetLines(Sp12, label.lines + figure(words.expenses, Tone.Text, Sp12).lines))
    }.orEmpty()

    // How far down the balance is where it has no tiles under it, only what was [spent] at the most.
    private fun middleOverButtons(over: Top, spent: WidgetLines?, least: Dp): Dp {
        val text = over.height + (spent?.let { LineGap + ruler.height(it) } ?: 0.dp)
        return max(least, (height - corners.inset - ButtonHeight - text) / 2)
    }

    private fun monthTile(height: Dp): WidgetLayout.MonthTile? {
        val size = DpSize(acrossBlocks, height)
        return figureTiles().firstOrNull { tile ->
            val month = tile.month?.let { ruler.lines(it) + LineOfGap }.orEmpty()
            val figures = listOf(tile.income, tile.expenses).flatMap { ruler.lines(it).beside(tile.glyph) }
            size.holds(month + figures, around = MonthTileAround)
        } ?: spentTiles().firstOrNull { tile ->
            size.holds(ruler.lines(tile.label) + ruler.lines(tile.amount), around = MonthTileAround)
        }
    }

    // Whether a tile this large has room for [lines], one under another in its middle, with [around] left over
    // and under them together. A low tile's ends are nearly half circles, so each line is clear of the curve
    // where it is, and of the end of the tile.
    private fun DpSize.holds(lines: List<DpSize>, around: Dp): Boolean {
        val spare = height - lines.fold(0.dp) { sum, line -> sum + line.height }
        if (spare < around) return false
        val tile = WidgetCorners(corners.block, this)
        var top = spare / 2
        return lines.all { line ->
            val curve = tile.curveAt(min(top, height - top - line.height) + line.height * overLetters) - BesideLetters
            top += line.height
            curve <= corners.textInBlock && corners.textInBlock + line.width <= width - max(TileEnd, curve)
        }
    }

    // The first of these lines with a glyph before it, which can be the taller of the two.
    private fun List<DpSize>.beside(glyph: Dp): List<DpSize> =
        listOf(DpSize(glyph + Gap + first().width, max(glyph, first().height))) + drop(1)

    private fun figureTiles(): List<WidgetLayout.MonthTile.Figures> =
        listOf(Sp14 to GlyphBesideText, Sp12 to SmallGlyph).flatMap { (size, glyph) ->
            monthWays().ifEmpty { listOf(null) }.map { month ->
                WidgetLayout.MonthTile.Figures(
                    month = month,
                    income = figure(words.income, Tone.Income, size),
                    expenses = figure(words.expenses, Tone.Text, size),
                    glyph = glyph,
                )
            }
        }

    // Each amount on its line, then, for one too wide for that, with its code on the next.
    private fun spentTiles(): List<WidgetLayout.MonthTile.Spent> {
        val spent = words.spent ?: return emptyList()
        val labels = (spent.label.ways(Label, Tone.Gray) + spent.shortLabel.ways(Label, Tone.Gray))
            .sortedBy { it.lines.size }
        val (label, shortLabel) = labels
        val (onOneLine, onTwo) = words.expenses
            .ways(listOf(Sp14, Sp12), weight = WidgetWeight.Medium, codeWeight = WidgetWeight.Medium)
            .partition { it.lines.size == 1 }
        val named = listOf(label to onOneLine.first()) + onOneLine.map { shortLabel to it }
        val anyWay = (onOneLine + onTwo).sortedByDescending { it.size.size }
            .flatMap { amount -> labels.map { it to amount } }
        return (named + anyWay).map { (label, amount) -> WidgetLayout.MonthTile.Spent(label, amount) }
    }

    private fun figure(money: WidgetMoney, tone: Tone, size: WidgetTextSize) =
        WidgetLines(size, listOf(listOf(Piece(money.whole, tone, WidgetWeight.Medium))))

    private fun monthWays(): List<WidgetLines> =
        if (words.month.isEmpty()) emptyList() else words.month.ways(Label, Tone.Gray)

    // Tall enough, with what the month comes to under its tiles, unless that would make the balance smaller.
    private fun pageWithTiles(): WidgetLayout.Page? {
        val page = pageWithTiles(tall = false)
        val tall = if (height >= TallPageFrom) pageWithTiles(tall = true) else null
        return tall?.takeIf { page == null || it.balance.size.size >= page.balance.size.size } ?: page
    }

    private val pageSizes = if (width >= LargeBalanceFrom) PageSizes else PageSizes - Sp32

    private fun pageWithTiles(tall: Boolean): WidgetLayout.Page? {
        val top = if (tall) TallPageTop else PageTop
        val start = corners.textInsetAt(top)
        val underBalance = if (tall) TallPageTop else Gap
        val lines = if (tall) monthLines(width - start * 2) ?: return null else emptyList()
        return topsOverButtons(pageSizes, room = width - start - corners.inset)
            .flatMap { over -> months(over, width - start * 2).map { over to it } }
            .firstNotNullOfOrNull { (over, month) ->
                val overTiles = top + over.height + underBalance +
                    (month.overTiles?.let { ruler.height(it) + LineGap } ?: 0.dp)
                val left = height - overTiles - Gap - ButtonHeight - corners.inset
                tiles(left, tall, lines)?.let { tiles ->
                    WidgetLayout.Page(
                        top = top,
                        start = start,
                        label = over.label,
                        monthAtEnd = month.atEnd,
                        balance = over.balance,
                        underBalance = underBalance,
                        monthOverTiles = month.overTiles,
                        tiles = tiles,
                        spent = null,
                        lines = lines,
                        buttons = pageButtons(),
                    )
                }
            }
    }

    private class Month(val atEnd: WidgetLines? = null, val overTiles: WidgetLines? = null)

    // At the end of the label's line, or on its own: never left out, as the tiles are of that month.
    private fun months(over: Top, room: Dp): List<Month> {
        val ways = monthWays()
        if (ways.isEmpty()) return listOf(Month())
        val atEnd = ways.first().takeIf { ruler.width(over.label) + Gap + ruler.width(it) <= room }
        return if (atEnd != null) {
            listOf(Month(atEnd = atEnd))
        } else {
            ways.filter { ruler.width(it) <= room }.map { Month(overTiles = it) }
        }
    }

    // Null where one of them doesn't fit.
    private fun monthLines(room: Dp): List<WidgetLines>? = words.monthLines
        .map { line ->
            line.text.ways(listOf(Sp14), line.tone, WidgetWeight.Medium).firstOrNull { ruler.width(it) <= room }
        }
        .takeIf { null !in it }
        ?.filterNotNull()

    // The two totals in one size, the first that both fit in, over what's [left] from the tiles' top to the
    // buttons.
    private fun tiles(left: Dp, tall: Boolean, lines: List<WidgetLines>): WidgetLayout.Tiles? {
        val width = (acrossBlocks - Gap) / 2
        val room = width - corners.textInBlock - TileEnd
        val incomeLabel = words.incomeLabel.ways(Label, Tone.Gray).first()
        val expensesLabel = words.expensesLabel.ways(Label, Tone.Gray).first()
        val glyphs = GlyphBesideText + Gap + max(ruler.width(incomeLabel), ruler.width(expensesLabel)) <= room
        val underTiles = if (lines.isEmpty()) 0.dp else linesHeight(lines) + LeastAroundLines * 2 - Gap

        // What one of them says: its label, after its glyph, and its total.
        fun said(label: WidgetLines, total: WidgetLines): List<DpSize> {
            val labelLines = ruler.lines(label).let { if (glyphs) it.beside(GlyphBesideText) else it }
            return labelLines + LineOfGap + ruler.lines(total)
        }

        val sizes = if (tall) TallPageTotals else PageTotals
        return words.income.ways(sizes, Tone.Income).zip(words.expenses.ways(sizes))
            .firstNotNullOfOrNull { (income, expenses) ->
                val said = listOf(said(incomeLabel, income), said(expensesLabel, expenses))
                val content = said.maxOf { lines -> lines.fold(0.dp) { sum, line -> sum + line.height } }
                val tile = max(content + TallTileAround, TallTile).takeIf { tall } ?: (content + TileAround)
                if (tile + underTiles > left) return@firstNotNullOfOrNull null
                // Where nothing is under them, they take all that's left.
                val size = DpSize(width, if (lines.isEmpty()) left else tile)
                WidgetLayout.Tiles(
                    incomeLabel = incomeLabel,
                    income = income,
                    expensesLabel = expensesLabel,
                    expenses = expenses,
                    glyphs = glyphs,
                    height = tile.takeIf { lines.isNotEmpty() },
                ).takeIf { said.all { size.holds(it, around = TileAround) } }
            }
    }

    private fun linesHeight(lines: List<WidgetLines>): Dp =
        lines.fold(LineGap * (lines.size - 1)) { height, line -> height + ruler.height(line) }

    private fun pageWithoutTiles(): WidgetLayout.Page? {
        val start = corners.textInsetAt(PageTop)
        val room = width - start - corners.inset
        val left = height - PageTop - Gap - ButtonHeight - corners.inset
        return topsOverButtons(pageSizes, room).firstOrNull { it.height <= left }?.let { over ->
            val spent = spentUnder(over, room, left)
            WidgetLayout.Page(
                top = middleOverButtons(over, spent, least = PageTop),
                start = start,
                label = over.label,
                monthAtEnd = null,
                balance = over.balance,
                underBalance = Gap,
                monthOverTiles = null,
                tiles = null,
                spent = spent,
                lines = emptyList(),
                buttons = pageButtons(),
            )
        }
    }

    // "Add expense" beside the others at 64 dp, then at 48, then "Expense" so, then its glyph alone.
    private fun pageButtons(): WidgetLayout.PageButtons {
        fun main(others: Dp) = acrossBlocks - (others + Gap) * 2
        val named = listOf(words.addExpense, words.expense).flatMap { word ->
            listOf(OtherButton, ButtonHeight).map { WidgetLayout.PageButtons(AddForm.Beside(word, Sp14), it) }
        }
        return named.firstOrNull { holds(main(it.others), it.expense) }
            ?: WidgetLayout.PageButtons(AddForm.Glyph, OtherButton)
    }

    private fun mainButton(width: Dp): AddForm = listOf(words.addExpense, words.expense)
        .map { AddForm.Beside(it, Sp14) }
        .firstOrNull { holds(width, it) }
        ?: AddForm.Glyph

    // A button this wide, its words 12 dp from each side at least.
    private fun holds(width: Dp, form: AddForm): Boolean = ruler.sizeOf(form).let {
        it.width + ButtonSide * 2 <= width && it.height <= ButtonHeight
    }
}

// The looks by their room: a line or a page from about three of a phone's cells wide, tall from about two of
// them.
private val WideFrom = 240.dp

// From here on the month's tiles are under the balance and buttons at the foot, where both have room, as they
// can at the usual font size.
private val TilesFrom = 186.dp

// From here on a page has its buttons at the foot without the tiles too.
private val TallFrom = 198.dp

// And a narrow widget, which has none beside the balance, has one there from here on.
private val ColumnFrom = 140.dp

// From here on what the month comes to is under a page's tiles, where it has room.
private val TallPageFrom = 298.dp

// From here on the balance is as large as on Home.
private val LargeBalanceFrom = 312.dp

private val Label = listOf(Sp12)
private val LockedSizes = listOf(Sp20, Sp16, Sp14, Sp12)
private val SmallSizes = listOf(Sp20, Sp16, Sp14, Sp12)
private val ColumnSizes = SmallSizes
private val LeastOverButtons = Sp16
private val ShortSizes = listOf(Sp24) + SmallSizes
private val PageSizes = listOf(Sp32) + ShortSizes
private val PageTotals = listOf(Sp16, Sp14, Sp12)
private val TallPageTotals = listOf(Sp20) + PageTotals

// How much smaller than the phone's font size the text gets where it's all too large: 19 twentieths, and on.
private val TextScales = (19 downTo 8).map { it / 20f }

// Between blocks, a glyph and its text, and other things side by side; and between the lines of one text.
internal val Gap = 8.dp
internal val LineGap = 4.dp
private val LineOfGap = DpSize(0.dp, LineGap)

// With no blocks beside it, the text is a little nearer to the side than it would be over them.
private val SmallInset = 12.dp

private val ColumnTop = 12.dp
private val PageTop = 12.dp
private val TallPageTop = 16.dp

internal val ButtonHeight = 48.dp
internal val ShortButtonWidth = 64.dp
private val OtherButton = 64.dp
private val ButtonSide = 12.dp
private val ShortEnd = 12.dp

internal val GlyphBesideText = 20.dp
private val SmallGlyph = 16.dp

// How near a tile's end an amount comes before its code goes on the next line, as in Home's.
private val TileEnd = 4.dp

// Over and under what a tile says, together: in a column's one tile and in a page's two.
private val MonthTileAround = 12.dp
private val TileAround = 8.dp

// How far a line's letters are from its corners, at the least: what's outside them can be under a tile's curve.
// Over them, and under them, it's this much of the line, and under a Q's tail only so much.
private const val OverLetters = 0.2f
private const val OverDeepLetters = 0.08f
private val BesideLetters = 0.5.dp

// A tile where the page is tall: at least so tall, with so much over and under what it says, together.
private val TallTile = 84.dp
private val TallTileAround = 28.dp

private val LeastAroundLines = 12.dp
