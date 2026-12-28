package com.nivy.widget.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.DisplayMetrics
import android.util.TypedValue
import androidx.annotation.FontRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Row
import androidx.glance.unit.ColorProvider
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.nivy.ui.R as UiR

/**
 * The sizes of a widget's text, each with its line's height, both in sp: those of the app's
 * typography (NivyTypography), whose larger sizes have the font's own line.
 */
enum class WidgetTextSize(val size: Int, val line: Int) {
    Sp32(size = 32, line = 42),
    Sp24(size = 24, line = 32),
    Sp20(size = 20, line = 26),
    Sp16(size = 16, line = 24),
    Sp14(size = 14, line = 20),
    Sp12(size = 12, line = 16),
}

/** The weights of a widget's text, each the app's font of that name. */
enum class WidgetWeight(@get:FontRes internal val font: Int) {
    Regular(UiR.font.jetbrainsmono_regular),
    Medium(UiR.font.jetbrainsmono_medium),
    Semibold(UiR.font.jetbrainsmono_semibold),
}

/** A part of a line of text, in a color and a weight of its own. */
@Immutable
data class WidgetRun(
    val text: String,
    val color: ColorProvider,
    val weight: WidgetWeight = WidgetWeight.Regular,
)

/**
 * Measures the text of a widget as [WidgetText] draws it, at the phone's font size, so that what fits is
 * worked out before anything is drawn. An interface, so that a test can work a layout out without a
 * phone: in the app's font each character is 0.6 of its text's size wide, to the pixel, in every weight.
 */
interface WidgetRuler {
    /**
     * How wide [text] is on one line. A line of several runs is no wider than its runs together: each is
     * measured to the next whole pixel.
     */
    fun width(text: String, size: WidgetTextSize, weight: WidgetWeight = WidgetWeight.Regular): Dp

    /** How tall a line of text is. */
    fun lineHeight(size: WidgetTextSize): Dp

    /** The ruler for text that [WidgetText] draws [scale] times as large. */
    fun at(scale: Float): WidgetRuler
}

/** The ruler for this widget, at the phone's font size now. */
@Composable
fun rememberWidgetRuler(): WidgetRuler = rememberTypesetter(scale = 1f)

/** One line of [text] in one [color] and one [weight], as the other [WidgetText] draws it. */
@Composable
fun WidgetText(
    text: String,
    size: WidgetTextSize,
    color: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
    weight: WidgetWeight = WidgetWeight.Regular,
    description: String? = text,
    scale: Float = 1f,
) = WidgetText(listOf(WidgetRun(text, color, weight)), size, modifier, description, scale)

/**
 * One line of text, [runs] one after the other, in the app's font, which a widget can't have from the
 * launcher: it leaves out a font it's told of, and Glance has only the phone's. So the text is drawn as
 * pictures, in white, that the launcher tints with their color, as it does a glyph. They're drawn at the
 * phone's font size, pixel for pixel, and never wrap: what's drawn has to fit, which a [WidgetRuler] says.
 * The app's words are English on every phone, so the pictures of a line go from left to right on one whose
 * launcher lays everything else out from the right, too.
 *
 * TalkBack reads the line once, whole, by its [description]: null where something else says it, as a
 * button's own name does, or the line before it.
 *
 * It's drawn [scale] times as large as the phone's font size makes it: once, but where a widget is too
 * small for even its smallest text at that size, and draws it smaller rather than cut it.
 */
@Composable
fun WidgetText(
    runs: List<WidgetRun>,
    size: WidgetTextSize,
    modifier: GlanceModifier = GlanceModifier,
    description: String? = runs.joinToString("") { it.text },
    scale: Float = 1f,
) {
    val typesetter = rememberTypesetter(scale)
    // A row even around a single picture: whatever room the modifier gives, the text keeps its size.
    Row(modifier) {
        val line = runs.byColor()
        // A row begins at the right on a phone that reads from there: the line's last picture comes first in it.
        (if (launcherReadsRightToLeft()) line.asReversed() else line).forEach { sameColor ->
            val pieces = sameColor.map { WidgetPiece(it.text, it.weight) }
            Image(
                provider = remember(typesetter, pieces, size) { ImageProvider(typesetter.draw(pieces, size)) },
                contentDescription = description.takeIf { sameColor === line.first() },
                colorFilter = ColorFilter.tint(sameColor.first().color),
            )
        }
    }
}

// The runs in as few pictures as their colors allow: one of several weights is one picture.
private fun List<WidgetRun>.byColor(): List<List<WidgetRun>> = fold(emptyList()) { groups, run ->
    val last = groups.lastOrNull()
    if (last?.first()?.color == run.color) groups.dropLast(1) + listOf(last + run) else groups + listOf(listOf(run))
}

/** A run without its color, which the launcher gives it. */
internal data class WidgetPiece(val text: String, val weight: WidgetWeight)

// The typesetter for the phone as it's set now: another font size or display size makes another, and with
// it every text and every measure anew.
@Composable
private fun rememberTypesetter(scale: Float): WidgetTypesetter {
    val context = LocalContext.current
    val resources = context.resources
    return remember(context, resources.displayMetrics.densityDpi, resources.configuration.fontScale, scale) {
        WidgetTypesetter(context, scale)
    }
}

/** Measures a widget's text and draws it, both the same way, in whole pixels. */
internal class WidgetTypesetter(private val context: Context, private val scale: Float = 1f) : WidgetRuler {
    // A copy, as Android changes a phone's own in place.
    private val metrics = DisplayMetrics().apply { setTo(context.resources.displayMetrics) }
    private val fonts = WidgetWeight.entries.associateWith { context.resources.getFont(it.font) }

    override fun width(text: String, size: WidgetTextSize, weight: WidgetWeight): Dp =
        (ceil(paint(size, weight).measureText(text)) / metrics.density).dp

    override fun lineHeight(size: WidgetTextSize): Dp = (linePixels(size) / metrics.density).dp

    override fun at(scale: Float): WidgetRuler = WidgetTypesetter(context, this.scale * scale)

    /** [pieces] one after the other on one line, in white on nothing. */
    fun draw(pieces: List<WidgetPiece>, size: WidgetTextSize): Bitmap {
        val paints = pieces.map { paint(size, it.weight) }
        val widths = pieces.mapIndexed { index, piece -> paints[index].measureText(piece.text) }
        val height = linePixels(size)
        val bitmap = createBitmap(ceil(widths.sum()).toInt().coerceAtLeast(1), height)
        // As dense as the phone, so that an image as large as the picture shows it pixel for pixel.
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        val baseline = baseline(size, height)
        var x = 0f
        pieces.forEachIndexed { index, piece ->
            canvas.drawText(piece.text, x, baseline, paints[index])
            x += widths[index]
        }
        return bitmap
    }

    // The text in the middle of its line, as the app has it. On the regular weight's measures whatever the
    // text's own, so that pictures side by side have one baseline, and on a whole pixel, as Android's text.
    private fun baseline(size: WidgetTextSize, lineHeight: Int): Float {
        val font = paint(size, WidgetWeight.Regular).fontMetrics
        return ((lineHeight - (font.descent - font.ascent)) / 2 - font.ascent).roundToInt().toFloat()
    }

    // As many times taller than the text at any font size, as the app's lines are. Android makes large
    // text grow less than small text, so a line's own sp would come out too short for what's on it.
    private fun linePixels(size: WidgetTextSize): Int = (textPixels(size) * size.line / size.size).roundToInt()

    private fun textPixels(size: WidgetTextSize): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size.size.toFloat(), metrics) * scale

    private fun paint(size: WidgetTextSize, weight: WidgetWeight) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = fonts.getValue(weight)
            textSize = textPixels(size)
            color = Color.WHITE
            // The font is made for code: left on, "->" is drawn as one symbol, as NivyTypography says.
            fontFeatureSettings = "'calt' 0"
        }
}
