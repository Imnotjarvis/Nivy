package com.nivy.widget.balance

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.sizeOf
import kotlin.math.hypot

/**
 * What a [layout] comes to once it's drawn, by the measures its looks say they have: each text with the
 * room it's in, what a tile's own corners cut, the buttons, and how tall it all is, without what takes the
 * room left.
 */
internal class DrawnLayout(
    layout: WidgetLayout,
    private val size: DpSize,
    private val corners: WidgetCorners,
    private val ruler: WidgetRuler,
) {
    val texts = mutableListOf<Text>()
    val cutByATile = mutableListOf<String>()
    val buttons = mutableListOf<Button>()
    lateinit var label: WidgetLines
    lateinit var balance: WidgetLines
    val height: Dp

    init {
        height = when (layout) {
            is WidgetLayout.Locked -> error("There's no balance on it")
            is WidgetLayout.Small -> small(layout)
            is WidgetLayout.Short -> short(layout)
            is WidgetLayout.Column -> column(layout)
            is WidgetLayout.Page -> page(layout)
        }
    }

    /** Whether all of it is on the widget, each text in the room it has. */
    val fits: Boolean get() = height <= size.height + Rounding && texts.none { it.width > it.room + Rounding }

    class Text(val width: Dp, val room: Dp)

    /** What a tile says, after a glyph so large, and with so much under it. */
    private class Said(val text: WidgetLines, val glyph: Dp = 0.dp, val gap: Dp = 0.dp)

    class Button(val form: AddForm, val width: Dp, val height: Dp) {
        val isFingerSized = width >= 48.dp - Rounding && height >= 48.dp

        fun holdsItsWords(ruler: WidgetRuler): Boolean = ruler.sizeOf(form).let {
            it.width + 8.dp <= width + Rounding && it.height <= height
        }
    }

    private fun top(label: WidgetLines, balance: WidgetLines) {
        this.label = label
        this.balance = balance
    }

    // Its height, once it's put in what it's in.
    private fun WidgetLines?.within(room: Dp, over: Dp = 0.dp, ruler: WidgetRuler = this@DrawnLayout.ruler): Dp {
        if (this == null) return 0.dp
        texts += Text(ruler.width(this), room)
        return over + ruler.height(this)
    }

    private fun small(layout: WidgetLayout.Small): Dp {
        top(layout.label, layout.balance)
        val scaled = ruler.at(layout.textScale)
        // The way that's left once none fits even so has only the widget's sides to keep to.
        val room = size.width - layout.start - corners.inset
        return layout.label.within(room, ruler = scaled) + layout.gap + layout.balance.within(room, ruler = scaled)
    }

    private fun short(layout: WidgetLayout.Short): Dp {
        top(layout.label, layout.balance)
        layout.buttons.forEach { buttons += Button(it.form, 64.dp, layout.buttonHeight) }
        val room = size.width - layout.start - layout.end - (64 + 8).dp * layout.buttons.size
        val text = layout.label.within(room) + layout.balance.within(room) + layout.spent.within(room, over = 4.dp)
        return if (layout.buttons.isEmpty()) text else max(text, layout.buttonHeight + corners.inset * 2)
    }

    // How tall all of [said] is, one under another in the middle of a tile this large.
    private fun DpSize.holding(said: List<Said>): Dp {
        val rows = said.map { max(it.glyph, ruler.height(it.text)) }
        val tall = (rows + said.map { it.gap }).fold(0.dp, Dp::plus)
        var top = (height - tall) / 2
        said.zip(rows).forEach { (part, row) ->
            val start = corners.textInBlock + if (part.glyph > 0.dp) part.glyph + 8.dp else 0.dp
            part.text.within(width - start)
            cutByATile += part.text.linesAt(start, top + (row - ruler.height(part.text)) / 2)
                .filterNot { (_, letters) -> isClearOfCorners(letters) }
                .map { (line, _) -> line }
            top += row + part.gap
        }
        return tall
    }

    // Each line with where its letters are, in a tile where the first line begins [start] in and [top] down. In
    // the app's font they're 0.76 of the text's size tall, in the middle of the line, and a hair in from its ends;
    // a Q's tail is 0.17 of the size further down.
    private fun WidgetLines.linesAt(start: Dp, top: Dp): List<Pair<String, DpRect>> {
        val line = ruler.lineHeight(size)
        val letter = line * (size.size.toFloat() / size.line)
        val over = (line - letter * 0.76f) / 2
        return lines.mapIndexed { index, pieces ->
            val width = ruler.width(WidgetLines(size, listOf(pieces)))
            val text = pieces.joinToString("") { it.text }
            text to DpRect(
                left = start + letter * 0.045f,
                top = top + line * index + over,
                right = start + width - letter * 0.045f,
                bottom = top + line * (index + 1) - over + if (text.endsWith('Q')) letter * 0.17f else 0.dp,
            )
        }
    }

    private fun DpSize.isClearOfCorners(letters: DpRect): Boolean {
        val radius = minOf(corners.block, width / 2, height / 2)
        // From the middle of the corner's circle.
        val across = max(radius - letters.left, letters.right - (width - radius))
        val down = max(radius - letters.top, letters.bottom - (height - radius))
        return across <= 0.dp || down <= 0.dp || hypot(across.value, down.value) <= (radius + Rounding).value
    }

    private fun column(layout: WidgetLayout.Column): Dp {
        top(layout.label, layout.balance)
        val blocks = size.width - corners.inset * 2
        buttons += Button(layout.button, blocks, 48.dp)
        val room = size.width - layout.start - corners.inset
        val over = layout.top + layout.label.within(room) + layout.balance.within(room) +
            layout.spent.within(room, over = 4.dp)
        val foot = 8.dp + 48.dp + corners.inset
        val said = when (val tile = layout.tile) {
            null -> return over + foot
            is WidgetLayout.MonthTile.Spent -> listOf(Said(tile.label), Said(tile.amount))
            is WidgetLayout.MonthTile.Figures -> listOfNotNull(tile.month?.let { Said(it, gap = 4.dp) }) +
                listOf(tile.income, tile.expenses).map { Said(it, tile.glyph) }
        }
        return over + 8.dp + DpSize(blocks, size.height - over - 8.dp - foot).holding(said) + foot
    }

    private fun page(layout: WidgetLayout.Page): Dp {
        top(layout.label, layout.balance)
        val main = size.width - corners.inset * 2 - (layout.buttons.others + 8.dp) * 2
        buttons += Button(layout.buttons.expense, main, 48.dp)
        repeat(2) { buttons += Button(AddForm.Glyph, layout.buttons.others, 48.dp) }

        val room = size.width - layout.start - corners.inset
        val between = size.width - layout.start * 2
        val beside = layout.monthAtEnd?.let { between - 8.dp - ruler.width(it) } ?: room
        val label = max(layout.label.within(beside), layout.monthAtEnd.within(between))
        val lines = layout.lines.map { it.within(between) + 4.dp }.fold(0.dp, Dp::plus)
        val over = layout.top + label + layout.balance.within(room) + layout.spent.within(room, over = 4.dp) +
            layout.underBalance + layout.monthOverTiles.within(between, over = 4.dp)
        val foot = 48.dp + corners.inset
        val tiles = layout.tiles?.let { tiles(it, room = size.height - over - 8.dp - foot) + 8.dp } ?: 0.dp
        return over + tiles + lines + foot
    }

    private fun tiles(tiles: WidgetLayout.Tiles, room: Dp): Dp {
        val tile = DpSize((size.width - corners.inset * 2 - 8.dp) / 2, tiles.height ?: room)
        val glyph = if (tiles.glyphs) 20.dp else 0.dp
        val content = listOf(tiles.incomeLabel to tiles.income, tiles.expensesLabel to tiles.expenses)
            .maxOf { (label, total) -> tile.holding(listOf(Said(label, glyph, gap = 4.dp), Said(total))) }
        return max(content, tiles.height ?: 0.dp)
    }
}

/** What sizes worked out in dp can be off by. */
internal val Rounding = 0.01.dp
