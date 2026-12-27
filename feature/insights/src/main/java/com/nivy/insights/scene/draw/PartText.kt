package com.nivy.insights.scene.draw

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.cents
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.answer.writtenShare
import com.nivy.insights.answer.writtenTimes
import com.nivy.insights.shownAmount
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import kotlin.math.abs

// How a panel's parts write their words and amounts: no word or amount is ever cut, or broken over two lines,
// so each part goes by what the widest of them takes to choose how it's laid out.

/**
 * This value as it's written in full, also while the app hides amounts: what a chart is laid out by, so that
 * hiding them doesn't move it. It's never drawn.
 */
internal fun SavedValue.inFull(currency: String): String = when (measure) {
    SavedMeasure.Amount -> savedAmount(value, currency).written
    SavedMeasure.Share -> writtenShare(value)
    // Only one worked out to its tenth hides.
    SavedMeasure.Count -> if (written == HiddenAmount) writtenTimes(value) else written
}

/**
 * A change of an amount as it's shown: "+144.00 EUR", "-12.00 EUR", "0.00 EUR" for none; hidden while others show,
 * without its sign.
 */
internal fun shownChange(value: Double, currency: String): String {
    val sign = if (AmountPrivacy.hidesSign(AmountKind.Mixed)) "" else signOf(value)
    return sign + shownAmount(abs(value), currency)
}

/** The sign a change of [value] is written with: none where it comes to nothing, to the cent. */
internal fun signOf(value: Double): String = when {
    cents(value) > 0 -> "+"
    cents(value) < 0 -> "-"
    else -> ""
}

/**
 * This amount with a plain space before its code, where the line may break if the two don't fit on one: never
 * inside the number.
 */
internal fun String.codeMayWrap(): String = when (val space = lastIndexOf(NoBreakSpace)) {
    -1 -> this
    else -> replaceRange(space, space + 1, " ")
}

/** How wide the widest word of [text] is in [style], in pixels: the least room it takes unbroken. */
internal fun TextMeasurer.widestWord(text: String, style: TextStyle): Int =
    text.split(' ', '\n').maxOf { measure(it, style, softWrap = false).size.width }

/** The style of a part's rows: their names bold, bolder for the one the answer is about, their amounts not. */
@Composable
@ReadOnlyComposable
internal fun rowStyle(): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)

/** The name of a part's row, bolder where it's [picked], the one the answer is about. */
@Composable
internal fun RowName(name: String, modifier: Modifier = Modifier, picked: Boolean = false) {
    Text(name, modifier, style = rowStyle().copy(fontWeight = if (picked) FontWeight.Black else FontWeight.Bold))
}

/** The amount at a row's end, its code under it only where the two don't fit on a line. */
@Composable
internal fun RowAmount(amount: String, weight: FontWeight = FontWeight.Medium) {
    Text(amount.codeMayWrap(), style = rowStyle().copy(fontWeight = weight, textAlign = TextAlign.End))
}

/**
 * The style that figures which stand out are in: [style], or the largest of the app's smaller ones in which none
 * of them, as they're written [inFull], is broken in the [room] there is, in pixels, as with the largest text on
 * a narrow phone. An amount's code may go under its number before that.
 */
@Composable
internal fun fittingStyle(inFull: List<String>, room: Int, style: TextStyle): TextStyle {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    return remember(inFull, room, style, type) {
        val smaller = listOf(type.titleLarge, type.bodyLarge, type.bodyMedium).filter { it.fontSize < style.fontSize }
        val styles = listOf(style) + smaller
        styles.firstOrNull { fitting -> inFull.all { measurer.widestWord(it.codeMayWrap(), fitting) <= room } }
            ?: styles.last()
    }
}

/** A figure that stands out, in [style], the one [fittingStyle] gives. */
@Composable
internal fun BigFigure(figure: String, style: TextStyle) {
    val ink = MaterialTheme.colorScheme.onSurface
    Text(figure.codeMayWrap(), style = style.copy(color = ink, fontWeight = FontWeight.Bold))
}

private const val NoBreakSpace = '\u00A0'
