package com.nivy.widget.transaction

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import com.nivy.widget.look.sizeOf
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * A third of the widget, from its top to its foot: a tap anywhere in it adds [add]. The block in it,
 * which shows [form], is [start] and [end] in from the third's sides, and [inset] from its top and foot.
 */
@Immutable
internal data class AddThird(
    val add: WidgetAdd,
    val form: AddForm,
    val start: Dp,
    val end: Dp,
    val inset: Dp,
)

/**
 * The thirds of a widget with these [corners], in the order they're in. They have nothing between them,
 * so that a tap on a gap or on the widget's edge adds something too: in a widget two cells wide a block
 * can be narrower than the 48 dp a finger needs, and a third, from 144 dp wide on, isn't.
 *
 * The blocks are as wide as each other, and all three show the same: their glyph and their [word] in the
 * first of [Named] that fits, or else their glyph alone. So what the widget shows depends on its room, not
 * on which of the two widgets it is.
 *
 * The room around the blocks is in whole pixels, of which a dp has [pixelsPerDp], so that no block comes
 * out narrower than another by more than what the launcher rounds the thirds by.
 */
internal fun addThirds(
    corners: WidgetCorners,
    ruler: WidgetRuler,
    pixelsPerDp: Float,
    word: (WidgetAdd) -> String,
): List<AddThird> {
    val words = WidgetAdd.entries.map(word)
    val besideWords = corners.gap(8.dp)
    val besideGlyphs = corners.gap(4.dp)
    val named = Named.map { form -> words.map(form) }
        .firstOrNull { forms -> forms.all { corners.hold(ruler.sizeOf(it), besideWords, around = 8.dp) } }
    val glyph = Glyphs.firstOrNull { corners.hold(ruler.sizeOf(it), besideGlyphs, around = 0.dp) } ?: Glyphs.last()
    val gap = if (named == null) besideGlyphs else besideWords

    // Each third has a third of the two insets and the two gaps. The outer ones have all of an inset on
    // one side, and what's left of their share on the other, which the gap is wide enough to leave.
    val inset = (corners.inset.value * pixelsPerDp).toInt().pixels(pixelsPerDp)
    val middle = ((corners.inset + gap).value / Thirds * pixelsPerDp).roundToInt().pixels(pixelsPerDp)
    val inner = middle * 2 - inset
    fun third(add: WidgetAdd, start: Dp, end: Dp) =
        AddThird(add, named?.get(add.ordinal) ?: glyph, start, end, inset)
    val (first, second, last) = WidgetAdd.entries
    return listOf(
        third(first, start = inset, end = inner),
        third(second, start = middle, end = middle),
        third(last, start = inner, end = inset),
    )
}

/** A glyph and its word. Over the word the glyph is larger, and the word has the block's whole width. */
private val Named: List<(String) -> AddForm> = listOf(
    { AddForm.Over(it, Sp14) },
    { AddForm.Over(it, Sp12) },
    { AddForm.Beside(it, Sp14) },
    { AddForm.Beside(it, Sp12) },
)

/** A glyph alone: as large as the app's alone are, but in a widget one cell wide, or a very low one. */
private val Glyphs: List<AddForm> = listOf(AddForm.Glyph) + listOf(20.dp, 16.dp, 12.dp).map(AddForm::SmallGlyph)

// What's between two blocks: more in rounder corners, where the blocks are further in, or there would be
// more room beside the outer blocks than their third has.
private fun WidgetCorners.gap(usual: Dp): Dp = max(usual, inset / 2)

// Whether a block, one of three with this [gap] between them, has room for what's [shown] in its middle with
// this much [around] it, and has it inside its corners too, however round. A word has 8 dp on each side at
// least, as in a track.
private fun WidgetCorners.hold(shown: DpSize, gap: Dp, around: Dp): Boolean {
    val width = (size.width - inset * 2 - gap * 2) / Thirds
    val height = size.height - inset * 2
    val beside = (width - shown.width) / 2
    val above = (height - shown.height) / 2
    val round = minOf(block, width / 2, height / 2)
    return beside >= around && above >= around &&
        (beside >= round || above >= round || hypot((round - beside).value, (round - above).value) <= round.value)
}

// This many pixels in dp, and a hair over: Glance turns them back, which can come out a hair less, and then
// leaves out what isn't a whole one.
private fun Int.pixels(pixelsPerDp: Float): Dp = ((this + Hair) / pixelsPerDp).dp

private const val Thirds = 3
private const val Hair = 0.1f
