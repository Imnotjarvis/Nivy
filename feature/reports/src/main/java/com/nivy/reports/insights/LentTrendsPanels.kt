package com.nivy.reports.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.reports.trends.AccountsArea
import com.nivy.reports.trends.ActualKey
import com.nivy.reports.trends.AdjustedKey
import com.nivy.reports.trends.ForecastKey
import com.nivy.reports.trends.LegendsInRow
import com.nivy.reports.trends.NetWorthChart
import com.nivy.reports.trends.RidgesAxis
import com.nivy.reports.trends.RidgesChart
import com.nivy.reports.trends.ShortMonth
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.accountKeys
import com.nivy.reports.trends.monthAxis
import com.nivy.reports.trends.monthName
import com.nivy.reports.trends.monthYear
import com.nivy.reports.trends.period
import com.nivy.reports.trends.rangePhrase
import com.nivy.reports.trends.sidesText
import com.nivy.reports.trends.signed
import com.nivy.reports.trends.signedPercent
import com.nivy.reports.trends.simulationsText
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.keptAmount
import java.time.YearMonth

// The panels Trends lends an answer that say more, or do less, than its own: its charts, labels and
// words over what the answer kept, standing still, under titles that say what they're of without the
// page around them. The others it lends are its own as they are.

/**
 * The net worth month by month and the months ahead as likely, as Trends draws them. The finding is
 * where it's heading or, with nothing ahead, how it moved over the range.
 */
@Composable
internal fun LentNetWorth(shown: NetWorthShown) {
    val currency = shown.currency
    val months = remember(shown) { shown.from.periods(shown.worth.size + shown.ahead.size) }
    ChartPanel(
        title = netWorthTitle(shown.range, months.first()),
        legend = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ActualKey()
                if (shown.ahead.isNotEmpty()) ForecastKey()
                if (shown.adjusted != null) AdjustedKey()
            }
        },
    ) {
        NetWorthChart(
            values = shown.worth,
            selected = null,
            outlook = shown.ahead,
            adjusted = shown.adjusted,
        )
        MonthLabels(months)
        Spacer(Modifier.height(12.dp))
        val end = shown.ahead.lastOrNull()
        if (end == null) {
            val first = shown.worth.first()
            val phrase = rangePhrase(shown.range, months.first())
            PanelNote(netWorthChange(first, shown.worth.last() - first, currency, phrase).amountsUnbroken(currency))
        } else {
            PanelNote(
                stringResource(
                    R.string.trends_likely_end,
                    monthName(months.last()),
                    approxAmount(end.likely),
                    currency,
                ).amountsUnbroken(currency)
            )
            Spacer(Modifier.height(4.dp))
            ContextNote(
                stringResource(R.string.month_likely_range, approxAmount(end.low), approxAmount(end.high), currency)
            )
        }
    }
}

/**
 * The net worth's [change] since the [first] of a range's months, the range said by its [phrase]: how
 * much, and of how much, when it started above nothing.
 */
@Composable
@ReadOnlyComposable
private fun netWorthChange(first: Double, change: Double, currency: String, phrase: String): String =
    if (first > 0) {
        stringResource(
            R.string.trends_change,
            signed(change, currency),
            currency,
            phrase,
            signedPercent(change / first)
        )
    } else {
        stringResource(R.string.trends_change_amount, signed(change, currency), currency, phrase)
    }

@Composable
@ReadOnlyComposable
private fun netWorthTitle(range: TrendsRange, first: TimePeriod): String = when (range) {
    TrendsRange.ThreeMonths -> stringResource(R.string.insights_net_worth_three_months)
    TrendsRange.SixMonths -> stringResource(R.string.insights_net_worth_six_months)
    TrendsRange.Year -> stringResource(R.string.insights_net_worth_year)
    TrendsRange.All -> stringResource(R.string.insights_net_worth_since, monthYear(first))
}

/**
 * What each account held month by month and what was owed, as Trends draws them, the last month's sides
 * under the title. The finding is the account that holds the most.
 */
@Composable
internal fun LentAccounts(shown: AccountsShown) {
    val sides = shown.sides
    val count = (sides.owned + sides.owed).first().values.size
    ChartPanel(
        title = stringResource(R.string.insights_net_worth_by_account),
        legend = { if (sides.owed.isNotEmpty()) LegendText(sidesText(sides, count - 1, shown.currency)) },
    ) {
        AccountsArea(sides, selected = null)
        MonthLabels(remember(shown) { shown.from.periods(count) })
        Spacer(Modifier.height(12.dp))
        Keys(accountKeys(sides))
        shown.most?.let { (name, amount) ->
            Spacer(Modifier.height(12.dp))
            PanelNote(stringResource(R.string.insights_holds_the_most, name, keptAmount(amount, shown.currency)))
        }
    }
}

/** Where the months ahead may end, as Trends' ridges, and where the nearest likely does. */
@Composable
internal fun LentOutlook(shown: OutlookShown) {
    val currency = shown.currency
    val curves = remember(shown) { shown.curves() }
    val months = remember(shown) { shown.from.periods(curves.size) }
    ChartPanel(
        title = stringResource(R.string.insights_net_worth_ahead),
        legend = { LegendText(simulationsText(shown.runs)) },
    ) {
        RidgesChart(
            curves = curves,
            names = months.map { monthName(it).take(ShortMonth) },
            target = shown.target,
            targetLabel = stringResource(R.string.trends_ahead_amount, approxAmount(shown.target), currency),
        )
        Spacer(Modifier.height(4.dp))
        RidgesAxis(curves) { LabelsWithRoom(it, LabelsGap) }
        Spacer(Modifier.height(12.dp))
        PanelNote(
            stringResource(
                R.string.trends_ahead_likely_end,
                monthName(months.first()),
                approxAmount(shown.nearest.likely),
                currency,
            )
        )
        Spacer(Modifier.height(4.dp))
        ContextNote(
            stringResource(
                R.string.trends_ahead_between,
                approxAmount(shown.nearest.low),
                approxAmount(shown.nearest.high),
                currency,
            )
        )
    }
}

// The labels Trends has under a chart of [months], none marked.
@Composable
private fun MonthLabels(months: List<TimePeriod>) {
    val labels = monthAxis(months)
    LabelsWithRoom(labels, gap = if (labels.size == months.size) NamesGap else LabelsGap)
}

// The [labels] under a chart, each at its place across it: every one or, where they don't all have room,
// a [gap] between them, as in large text or over many years, every other one, or fewer ([withRoom]).
@Composable
private fun LabelsWithRoom(labels: List<Pair<Float, String>>, gap: TextUnit) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal)
    val widths = labels.map { (_, text) -> measurer.measure(text, style).size.width }
    val room = with(LocalDensity.current) { gap.roundToPx() }
    BoxWithConstraints {
        AxisLabels(labels.slice(withRoom(labels.map { it.first }, widths, constraints.maxWidth, room)))
    }
}

/**
 * Which labels under a chart [width] wide to show, by index: the last, and before it every one, every
 * other one, every third, and so on, the most that have room, a [gap] apart or more. The first is left
 * out on its own where only it has no room, as a first month's beside a January near it. Each is
 * centered on its one of [places] across the chart, from 0 to 1, as wide as its one of [widths], and
 * kept inside the chart, as [AxisLabels] draws it.
 */
internal fun withRoom(places: List<Float>, widths: List<Int>, width: Int, gap: Int): List<Int> {
    val lefts = places.zip(widths) { place, label ->
        (place * width - label / 2f).coerceIn(0f, (width - label).coerceAtLeast(0).toFloat())
    }
    return (1..places.size).asSequence()
        .map { every -> (places.lastIndex downTo 0 step every).reversed().toList() }
        .flatMap { shown -> sequenceOf(shown, shown - 0) }
        .firstOrNull { shown ->
            shown.zipWithNext().all { (one, next) -> lefts[one] + widths[one] + gap <= lefts[next] }
        }
        .orEmpty()
}

// Legend dots, as many to a row as Trends has: one with no room left, as a long name's, starts another.
@Composable
private fun Keys(items: List<Pair<Color, String>>) {
    FlowRow(
        modifier = Modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = LegendsInRow,
    ) {
        items.forEach { (color, label) -> LegendDot(color = color, label = label) }
    }
}

// This month and those after it, [count] in all, as the trends have their periods.
private fun YearMonth.periods(count: Int): List<TimePeriod> = (0L until count).map { plusMonths(it).period() }

// The least between two labels side by side, in the text's own unit, so that it grows with it: more than
// the space inside one, as in "Jan 2026"; and less between the months' short names, which read apart as
// near as they are on a narrow phone.
private val LabelsGap = 8.sp
private val NamesGap = 2.sp
