package com.nivy.transactions.investment

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.nivy.base.time.localDate
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.transactions.hidesInvested
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatGainPercent

/**
 * What's read of an update a finger holds: its [day], the [amount] all the account was worth, and the gain on the
 * money invested by then in [percent], none without any; a [loss] when that's below zero.
 */
@Immutable
internal data class UpdateReading(val day: String, val amount: String, val percent: String?, val loss: Boolean)

/** What's read of an [update], in [currency]. While only some amounts are hidden, the percentage would tell them. */
@Composable
@ReadOnlyComposable
internal fun updateReading(update: GraphUpdate, currency: String) = UpdateReading(
    day = dayLabel(update.time.localDate(LocalTimeConverter.current)),
    amount = amountAndCode(update.total, currency),
    percent = formatGainPercent(update.gain, update.invested).takeUnless { hidesInvested() },
    loss = update.gain < 0,
)

/**
 * The longest a reading of these [updates] can be, each part of it as long as its longest, for the room that takes
 * any; null without one.
 */
@Composable
@ReadOnlyComposable
internal fun longestReading(updates: List<GraphUpdate>, currency: String): UpdateReading? {
    val readings = updates.map { updateReading(it, currency) }
    if (readings.isEmpty()) return null
    return UpdateReading(
        day = readings.map { it.day }.maxBy { it.length },
        amount = readings.map { it.amount }.maxBy { it.length },
        percent = readings.mapNotNull { it.percent }.maxByOrNull { it.length },
        loss = false,
    )
}

/**
 * A held update's [reading], in the legend's place: "Nov 14 · 1,250.00 EUR +4.2%", the percentage in green, or in
 * red for a loss. Where a line has no room for it, as in large text, the date is over the rest, and where that has
 * none either, the percentage is under it: none of them is ever broken.
 */
@Composable
internal fun HeldUpdate(reading: UpdateReading, modifier: Modifier = Modifier) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val style = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.ExtraBold,
    )
    val whole = stringResource(R.string.chart_reading, reading.day, reading.amount)
    Layout(
        // Read once, however it's laid out.
        modifier = modifier.clearAndSetSemantics {
            this[SemanticsProperties.Text] = listOfNotNull(whole, reading.percent).map(::AnnotatedString)
        },
        content = {
            Text(
                text = reading.percent.orEmpty(),
                maxLines = 1,
                style = style.copy(color = if (reading.loss) expenseRed(panel) else incomeGreen(panel)),
            )
            listOf(whole, reading.day, reading.amount).forEach { Text(text = it, maxLines = 1, style = style) }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val gain = placeables.first()
        val (onOneLine, day, amount) = placeables.drop(1)
        val gap = if (gain.width > 0) Space.roundToPx() else 0
        fun List<Placeable>.width() = sumOf { it.width } + gap * (size - 1)
        val lines = listOf(
            listOf(listOf(onOneLine, gain)),
            listOf(listOf(day), listOf(amount, gain)),
            listOf(listOf(day), listOf(amount), listOf(gain)),
        ).run { firstOrNull { lines -> lines.all { it.width() <= constraints.maxWidth } } ?: last() }
        layout(lines.maxOf { it.width() }, lines.sumOf { line -> line.maxOf { it.height } }) {
            lines.fold(0) { top, line ->
                line.fold(0) { left, part ->
                    part.place(left, top)
                    left + part.width + gap
                }
                top + line.maxOf { it.height }
            }
        }
    }
}

// Between the amount and the percentage, as wide as a space.
private val Space = 7.sp
