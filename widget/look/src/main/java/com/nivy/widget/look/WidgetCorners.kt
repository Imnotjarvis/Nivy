package com.nivy.widget.look

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.ContentScale
import androidx.glance.unit.ColorProvider
import kotlin.math.sqrt

/**
 * The corners of a widget [size] large, and how far in from its edges what it holds is, both from the
 * app's corner [radius] ([WidgetLook.cornerRadius]). The corners are quarter circles, all Android
 * draws on the home screen, and those of a block so far in, a tile or a button on its page, go around
 * the same middle as its own.
 *
 * Before Android 12 a widget can't round its corners from code: its drawables bring their own, which
 * are the ones this gives for 16 dp, the only radius there is then.
 */
@Immutable
data class WidgetCorners(val radius: Dp, val size: DpSize) {
    /** The widget's own corners: the app's radius, but no more than makes half circles of its ends. */
    val outer: Dp = radius.coerceIn(0.dp, minOf(size.width, size.height) / 2)

    /**
     * How far in from the widget's edges its blocks are at least: 8 dp, or more where its corners are too round
     * for the ends of a button 48 dp tall to follow, so that the button is as far from their curve as
     * from the edges.
     */
    val inset: Dp = Inset + (outer - Inset - RoundEnd).coerceAtLeast(0.dp) * (1 - 1 / Diagonal)

    /** A block's corners: the widget's less the inset between them, but never quite square. */
    val block: Dp = (outer - inset).coerceAtLeast(LeastRadius)

    /** The corners of what an outlined block's outline is around. */
    val insideOutline: Dp = block - OutlineWidth

    /** How far in from a block's sides its text is: less in a narrow widget, which has none to spare. */
    val textInBlock: Dp = if (size.width < NarrowUnder) 8.dp else 12.dp

    /** How far in from the widget's sides the text on its page is, which lines it up with its blocks' text. */
    val textInset: Dp = inset + textInBlock

    /** How far in from the widget's sides its corners' curve still is [y] from its top, or from its foot. */
    fun curveAt(y: Dp): Dp {
        if (y >= outer) return 0.dp
        val down = (outer - y).coerceAtMost(outer).value
        return outer - sqrt(outer.value * outer.value - down * down).dp
    }

    /**
     * How far in from the widget's sides a line of text is whose nearer end, up or down, is [y] from the
     * widget's: [textInset], or more where that would be under the corners' curve.
     */
    fun textInsetAt(y: Dp): Dp = max(textInset, curveAt(y))
}

/** Fills this with the widget's page, in [color], and rounds it by the widget's own corners. */
fun GlanceModifier.surface(corners: WidgetCorners, color: ColorProvider): GlanceModifier =
    filled(R.drawable.widget_surface, color, corners.outer)

/** Fills this with a block of the widget's page, a tile or a button, in [color], and rounds it. */
fun GlanceModifier.block(corners: WidgetCorners, color: ColorProvider): GlanceModifier =
    filled(R.drawable.widget_block, color, corners.block)

/** Fills this, [OutlineWidth] inside a block, with [color]: what's left of the block is its outline. */
internal fun GlanceModifier.insideOutline(corners: WidgetCorners, color: ColorProvider): GlanceModifier =
    filled(R.drawable.widget_inside_outline, color, corners.insideOutline)

// The drawable has the corners before Android 12, where Glance leaves the radius out; from there on
// it's square, and the radius rounds it.
private fun GlanceModifier.filled(@DrawableRes shape: Int, color: ColorProvider, radius: Dp): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(color)).cornerRadius(radius)

/** As wide as the app's own outline (SoftOutline). */
internal val OutlineWidth = 2.dp

private val Inset = 8.dp

// Half as tall as a button: how round its ends can be.
private val RoundEnd = 24.dp

// The corner of a square is as many times farther from its middle than its sides are.
private val Diagonal = sqrt(2f)

// As the app's nestedShape has it: less would come out square.
private val LeastRadius = 4.dp

private val NarrowUnder = 240.dp
