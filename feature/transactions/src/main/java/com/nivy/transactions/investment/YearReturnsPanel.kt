package com.nivy.transactions.investment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.lightFilled
import com.nivy.wallet.ui.component.readAsOne
import com.nivy.wallet.ui.component.roundBar
import com.nivy.wallet.utils.formatReturn
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.showsAsZero
import com.nivy.wallet.utils.unbroken
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs

/**
 * What an investment returned in each of its [years], the latest first: a row each, with what it gained, in
 * [currency], and a bar on one scale for them all, a loss's to the left of zero and a gain's to its right. This year's
 * is light, as it can still change. The rows say it all: there's no finding under them.
 */
@Composable
internal fun YearReturnsPanel(years: ImmutableList<YearReturn>, currency: String) {
    val returns = years.mapNotNull { it.returned }
    ChartPanel(
        title = stringResource(R.string.years_return),
        legend = {},
        modifier = Modifier.testTag("account_year_returns"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            years.forEach { YearRow(it, returns, currency) }
        }
    }
}

// Read as one: the year, its return, with a bar among those of all the [returns], and what it gained.
@Composable
private fun YearRow(year: YearReturn, returns: List<Double>, currency: String) {
    val color = year.color()
    Column(Modifier.readAsOne(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InfoRow(
            title = nameOf(year),
            value = returnOf(year).orEmpty(),
            valueColor = color,
            wrapsTitle = true,
        )
        if (year.returned != null) {
            Canvas(
                Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .height(8.dp)
            ) {
                val bar = returnBar(year.returned, returns, size.width, atLeast = LeastBar.toPx())
                val long = Size(bar.endInclusive - bar.start, size.height)
                val outline = roundBar(Offset(bar.start, 0f), long, BarRadius.toPx())
                if (year.running) lightFilled(outline, color) else drawPath(outline, color)
            }
        }
        notesOf(year, currency).forEach { ContextNote(it) }
    }
}

/**
 * Where the bar of what was [returned] is drawn over a [width], on one scale for [all] the returns, with zero in it: a
 * gain's from zero to the right, a loss's to the left, [atLeast] that long, and neither past the ends.
 */
internal fun returnBar(
    returned: Double,
    all: List<Double>,
    width: Float,
    atLeast: Float,
): ClosedFloatingPointRange<Float> {
    val least = minOf(0.0, all.min())
    val scale = (maxOf(0.0, all.max()) - least).takeIf { it > 0 } ?: 1.0
    val zero = (-least / scale * width).toFloat()
    val long = maxOf((abs(returned) / scale * width).toFloat(), atLeast)
    val left = (if (returned < 0) zero - long else zero).coerceIn(0f, maxOf(width - long, 0f))
    return left..left + long
}

/** What a [year] is called: "2025", "2026 so far", "Up to Jun 14, 2025", and with those before it "2022 to 2025". */
@Composable
@ReadOnlyComposable
internal fun nameOf(year: YearReturn): String {
    val last = when {
        year.running -> stringResource(R.string.years_so_far, "${year.last}")
        year.upTo != null -> dayLabel(year.upTo).unbroken()
        else -> "${year.last}"
    }
    return when {
        year.first == year.last -> if (year.upTo != null) stringResource(R.string.years_up_to, last) else last
        year.last - year.first == 1 && year.upTo == null -> stringResource(R.string.years_two, "${year.first}", last)
        else -> stringResource(R.string.years_span, "${year.first}", last)
    }
}

/** What a [year] returned, "+7.6%", or several together a year, "+4.8% a year"; null with nothing invested. */
@Composable
@ReadOnlyComposable
internal fun returnOf(year: YearReturn): String? = year.returned?.let {
    val percent = formatReturn(if (year.showsNoReturn) 0.0 else it)
    if (year.yearly) stringResource(R.string.years_percent_a_year, percent) else percent
}

/** What's said under a [year]: what it gained or lost, in [currency], and why it's told with the ones before it. */
@Composable
@ReadOnlyComposable
internal fun notesOf(year: YearReturn, currency: String): List<String> {
    val lost = year.gained < 0 && !year.gained.showsAsZero(NivyCurrency.fromCode(currency))
    val gained = stringResource(
        if (lost) R.string.years_lost else R.string.years_gained,
        keptAmount(abs(year.gained), currency),
    )
    val notApart = (year.first..<year.last).map { "$it" }.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.years_not_apart, oneOf(it)) }
    return listOfNotNull(gained, notApart)
}

// "2022", "2022 or 2023" or "2022, 2023 or 2024".
@Composable
@ReadOnlyComposable
private fun oneOf(years: List<String>): String {
    val others = years.dropLast(1)
        .reduceOrNull { list, year -> stringResource(R.string.buckets_list_more, list, year) }
    return if (others == null) years.last() else stringResource(R.string.years_or, others, years.last())
}

// Green for a gain and red for a loss, also in minimal colors.
@Composable
@ReadOnlyComposable
private fun YearReturn.color(): Color {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    return if (showsNoReturn) Gray else if ((returned ?: 0.0) < 0) expenseRed(panel) else incomeGreen(panel)
}

// Written to a tenth of a percent, it's 0.0%.
private val YearReturn.showsNoReturn: Boolean get() = abs(returned ?: 0.0) < HalfATenth

private const val HalfATenth = 0.0005
private val LeastBar = 3.dp
private val BarRadius = 3.dp
