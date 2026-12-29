package com.nivy.transactions

import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatGrouped
import com.nivy.wallet.utils.shortenAlways
import com.nivy.wallet.utils.shouldShortAmount
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * What a chart of amounts is drawn on, from the [least] at its foot to the [most]: lines at round [amounts],
 * each with its name at its end, in a [strip] on the chart's right that nothing else comes into.
 *
 * @property names the [amounts]' names, none while they're hidden: the [strip] stays.
 * @property overhang how far a name reaches past its line, over the top one and under the chart's foot.
 * @property plot how far the foot is from the top line.
 */
internal class AmountAxis(
    private val least: Double,
    private val most: Double,
    private val amounts: List<Double>,
    private val names: List<TextLayoutResult>,
    val strip: Dp,
    private val overhang: Dp,
    private val plot: Dp,
) {
    /** How tall the chart is, its top and bottom lines' names whole in it. */
    val height: Dp = plot + overhang * 2

    /** Keeps what's drawn on the axis, and what's under it, out of the names' strip. */
    val besideNames: Modifier = Modifier.absolutePadding(right = strip)

    /** How far down the chart [amount] is. */
    fun heightOf(amount: Double, scope: DrawScope): Float = with(scope) {
        val span = (most - least).takeIf { it > 0 } ?: 1.0
        (overhang + plot).toPx() - ((amount - least) / span).toFloat() * plot.toPx()
    }

    /** How far down the chart its foot is. */
    fun foot(scope: DrawScope): Float = heightOf(least, scope)

    /** The lines, in [color], each with its name in the strip past the chart's end. */
    fun draw(scope: DrawScope, color: Color): Unit = with(scope) {
        amounts.forEach { amount ->
            val at = heightOf(amount, this)
            drawLine(color, Offset(0f, at), Offset(size.width, at), strokeWidth = LineWidth.toPx())
        }
        names.zip(amounts) { name, amount ->
            val left = size.width + strip.toPx() - name.size.width
            drawText(name, topLeft = Offset(left, heightOf(amount, this) - name.size.height / 2f))
        }
    }
}

/**
 * The [AmountAxis] of a chart with these amounts [drawn] on it, with as many lines as its text has room for in
 * a [plot] this tall. While only some amounts are hidden it has none, and goes from the least of those [drawn]
 * to the most: from a balance that shows, lines at round amounts would tell the others.
 */
@Composable
internal fun amountAxis(drawn: List<Double>, plot: Dp = PlotHeight): AmountAxis {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = Gray)
    return with(LocalDensity.current) {
        val nameHeight = measurer.measure("0", style).size.height.toDp()
        val parts = (plot / (nameHeight + NameGap)).toInt().coerceIn(FewestParts, MostParts)
        val amounts = roundAmounts(drawn.min(), drawn.max(), parts)
        val names = amountNames(amounts).map { measurer.measure(it, style) }
        val told = !AmountPrivacy.hidesHint(AmountKind.Mixed)
        AmountAxis(
            least = if (told) amounts.first() else drawn.min(),
            most = if (told) amounts.last() else drawn.max(),
            amounts = if (told) amounts else emptyList(),
            names = if (AmountPrivacy.hides(AmountKind.Mixed)) emptyList() else names,
            strip = names.maxOf { it.size.width }.toDp() + NameGap,
            overhang = nameHeight / 2,
            plot = plot,
        )
    }
}

/**
 * Round amounts evenly apart, from [least] or under it to [most] or over it, in [parts] at most, 2 or more: 1, 2,
 * 2.5 or 5 apart, times a power of ten. [most] can be up to a tenth of a part past the last one, rather than
 * leave a part almost empty. When all there is is one amount, they start at 0, or end there below it: so they
 * do for two that only differ by what a sum of decimals is off by.
 */
internal fun roundAmounts(least: Double, most: Double, parts: Int): List<Double> {
    val same = maxOf(abs(least), abs(most), 1.0) * SumError
    val low = if (most - least > same) least else minOf(least, 0.0)
    val high = if (most - least > same) most else maxOf(most, 0.0)
    if (high - low <= same) return listOf(0.0)
    val power = Ten.pow(floor(log10((high - low) / parts)))
    fun first(step: Double) = floor(low / step + Tiny).roundToLong()
    fun last(step: Double) = ceil(high / step - PastLast).roundToLong()
    // The largest step fits always: all the amounts take up less than half of [parts] of it.
    val step = Steps.map { it * power }.first { last(it) - first(it) <= parts }
    return (first(step)..last(step)).map { it * step }
}

/**
 * The names of an axis' [amounts], all written one way: whole when they all are, else with the decimals they
 * need, cents at least; from 100k on shortened, unless that would round one.
 */
internal fun amountNames(amounts: List<Double>): List<String> {
    val span = amounts.last() - amounts.first()
    fun Double.isIn(unit: Double) = abs(this - (this / unit).roundToLong() * unit) <= span * Tiny
    val exact = amounts.all { it.isIn(if (abs(it) < Million) HundredthOfK else HundredthOfM) }
    if (exact && amounts.any(::shouldShortAmount)) return amounts.map { shortenAlways(it) }
    val decimals = (listOf(0) + (2..MostDecimals)).firstOrNull { decimals ->
        amounts.all { it.isIn(Ten.pow(-decimals)) }
    }
    return amounts.map { it.formatGrouped(decimals ?: MostDecimals) }
}

private const val Ten = 10.0
private val Steps = listOf(1.0, 2.0, 2.5, 5.0, 10.0, 20.0)

// How far past the last line an amount can be, in parts.
private const val PastLast = 0.1

// What an amount worked out can be off by, beside the part it's in, or all of the axis.
private const val Tiny = 1e-6

// What a sum of decimals can be off by, beside its amounts, as 0.1 + 0.2 is off 0.3.
private const val SumError = 1e-9

// The least a shortened amount tells: it has two decimals, of a thousand or of a million.
private const val Million = 1_000_000.0
private const val HundredthOfK = 10.0
private const val HundredthOfM = 10_000.0

// As many as a coin's amounts are written with.
private const val MostDecimals = 9
private const val FewestParts = 2
private const val MostParts = 4
private val PlotHeight = 128.dp
private val NameGap = 8.dp
private val LineWidth = 1.dp
