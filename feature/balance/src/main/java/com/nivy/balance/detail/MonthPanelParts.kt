package com.nivy.balance.detail

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.barLabelText
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.format
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// What Day by day, Spent each day and Compared with last month show around their charts, the same on
// the page and in an answer Balance lends them to: their legends, the labels under them, and what
// they say. The page gives what was spent its kind; an answer gives none, as its amounts all hide once
// any does.

// ---- Day by day

/** Day by day's legend: the balance and, where the chart has them, as it's planned and as it's likely. */
@Composable
internal fun BalanceLegend(planned: Boolean, forecast: Boolean) {
    LegendDot(color = Nivy, label = stringResource(R.string.month_balance), mark = LegendMark.Line)
    if (planned) {
        Spacer(Modifier.width(12.dp))
        LegendDot(color = Orange, label = stringResource(R.string.month_planned), mark = LegendMark.Dashed)
    }
    if (forecast) {
        Spacer(Modifier.width(12.dp))
        LegendDot(color = Nivy, label = stringResource(R.string.month_likely), mark = LegendMark.Dotted)
    }
}

/**
 * The labels under Day by day: its [first] and its [last] point's, and [today]'s, with where it falls
 * across the chart, from 0 to 1. Today stays, the current day; an end so near it that the labels would
 * meet gives way.
 */
@Composable
internal fun BalanceAxis(first: String, last: String, today: Pair<Float, String>?) {
    AxisLabels(
        labels = listOfNotNull(0f to first, today, 1f to last),
        optional = if (today != null) setOf(0, 2) else emptySet(),
    )
}

/** Where the balance is likely going, the [finding], and in grey, what it should stay [above]. */
@Composable
internal fun LikelyLowestNotes(finding: String, above: String) {
    Spacer(Modifier.height(12.dp))
    PanelNote(finding)
    Spacer(Modifier.height(4.dp))
    ContextNote(above)
}

/**
 * Where the balance is heading, when it's likely [lowest] on the period's [lastDay], or how low it
 * goes before then, saying what it's of.
 */
@Composable
@ReadOnlyComposable
internal fun likelyLowestText(lowest: LikelyLowest, lastDay: LocalDate, currency: String): String = stringResource(
    if (lowest.day == lastDay) R.string.month_balance_heading_for else R.string.month_likely_lowest,
    approxAmount(lowest.likely),
    currency,
    dayLabel(lowest.day),
)

/** What the balance should stay above: as low as the [lowest] goes in a busier month. */
@Composable
@ReadOnlyComposable
internal fun staysAboveText(lowest: LikelyLowest, currency: String): String =
    stringResource(R.string.month_stays_above, approxAmount(lowest.low), currency)

/** The [amount] planned payments take the balance down to, the lowest ahead, and the [day] they do. */
@Composable
internal fun LowestAheadNote(day: LocalDate, amount: Double, currency: String) {
    Spacer(Modifier.height(12.dp))
    PanelNote(stringResource(R.string.month_lowest_ahead, amount.format(currency), currency, dayLabel(day)))
}

// ---- Spent each day

/** Spent each day's legend: what was spent and, where the chart has them, its average and what's planned. */
@Composable
internal fun SpentLegend(average: Boolean, planned: Boolean) {
    // Money out, in the text's color as its bars are; gray in minimal colors, as they are.
    LegendDot(
        color = if (ColorMode.minimal) Gray else MaterialTheme.colorScheme.onSurface,
        label = stringResource(R.string.month_spent)
    )
    if (average) {
        Spacer(Modifier.width(12.dp))
        LegendDot(color = Gray, label = stringResource(R.string.month_average), mark = LegendMark.Dashed)
    }
    if (planned) {
        Spacer(Modifier.width(12.dp))
        LegendDot(color = Orange, label = stringResource(R.string.month_planned))
    }
}

/** The labels under Spent each day: those of its [points], a [step] apart, that never meet. */
@Composable
internal fun SpentAxis(points: List<LocalDate>, step: ChartStep) {
    AxisLabels(
        barLabels(points, step).map { (index, label) ->
            (index + SlotMiddle) / points.size to barLabelText(points[index], label)
        }
    )
}

/**
 * What the period's spending leaves out of the statistics, said as spending, hidden by its [kind];
 * nothing when it's none.
 */
@Composable
internal fun SpendingLeftOutNote(leftOut: LeftOut, currency: String, kind: AmountKind = AmountKind.Mixed) {
    val lines = leftOut.lines(spending = true)
        .map { it.copy(text = R.string.month_spending_left_out) }
        .toImmutableList()
    if (lines.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        LeftOutNote(lines, currency, kind = kind)
    }
}

// ---- Compared with last month

/** The legend of a [month]'s spending set against the month [before]'s: their names, short. */
@Composable
internal fun PaceLegend(month: String, before: String) {
    // This month's spending in the text's color, as its line is; the month before's gray.
    LegendDot(
        color = MaterialTheme.colorScheme.onSurface,
        label = month.take(ShortMonth),
        mark = LegendMark.Line,
    )
    Spacer(Modifier.width(12.dp))
    LegendDot(color = Gray, label = before.take(ShortMonth), mark = LegendMark.Line)
}

/**
 * The days under a month's spending, by number: the first, the last of the [count] the chart has, and
 * the one the month got to, at the index [day], unless it's near either.
 */
@Composable
internal fun PaceAxis(day: Int, count: Int) {
    AxisLabels(
        buildList {
            add(0f to "1")
            val at = day / (count - 1f).coerceAtLeast(1f)
            if (at > EdgeRoom && at < 1 - EdgeRoom) add(at to "${day + 1}")
            add(1f to "$count")
        }
    )
}

/**
 * Where the day a month's spending is [comparedTo] is among the month before's, which [previous] has a
 * value for each of, the last being the day before this month's [firstDay].
 */
internal fun comparedAt(comparedTo: LocalDate?, previous: List<Double>, firstDay: LocalDate): Int? =
    comparedTo?.let { previous.size - ChronoUnit.DAYS.between(it, firstDay).toInt() }

/**
 * One finding: what was [spent] against the month before, which had spent [before] by the day [by].
 * Under it, in grey, where the month's spending is heading by its [lastDay], and the range it's 80%
 * likely to end in, the [end] of its forecast, a line each. With nothing to compare, where it's
 * heading is the finding. All of it is spending, hidden by its [kind].
 */
@Composable
internal fun PaceNotes(
    spent: Double,
    before: Double?,
    by: LocalDate?,
    end: Band?,
    lastDay: LocalDate?,
    currency: String,
    kind: AmountKind = AmountKind.Mixed,
) {
    val compared = if (before != null && by != null) {
        val difference = before - spent
        stringResource(
            if (difference >= 0) R.string.month_spent_less_than_by else R.string.month_spent_more_than_by,
            abs(difference).format(currency, kind),
            currency,
            dayLabel(by),
        )
    } else {
        null
    }
    val heading = if (end != null && lastDay != null) {
        stringResource(
            R.string.month_spending_heading_for,
            approxAmount(end.likely, kind),
            currency,
            dayLabel(lastDay),
        )
    } else {
        null
    }
    val finding = compared ?: heading ?: return
    Spacer(Modifier.height(12.dp))
    PanelNote(finding)
    if (compared != null && heading != null) {
        Spacer(Modifier.height(4.dp))
        ContextNote(heading)
    }
    if (end != null) {
        Spacer(Modifier.height(4.dp))
        ContextNote(rangeText(end, currency, kind))
    }
}

// 80% likely between the band's edges.
@Composable
@ReadOnlyComposable
private fun rangeText(band: Band, currency: String, kind: AmountKind): String =
    stringResource(R.string.month_likely_range, approxAmount(band.low, kind), approxAmount(band.high, kind), currency)

private const val EdgeRoom = 0.12f
private const val SlotMiddle = 0.5f
private const val ShortMonth = 3
