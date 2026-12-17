package com.nivy.balance.detail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.navigation.MainScreen
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.data.model.MainTab
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.BarLabel
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.ProgressBar
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.barLabels
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.capitalizeLocal
import com.nivy.wallet.utils.format
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import kotlin.math.abs

// ---- This month

/**
 * The spending money left, in Budgets' words: what's left a day for the days left, as Budgets'
 * "Left a day" says it, a bar of what was spent of it, and, with an [outlook], what's likely left
 * by the month's [lastDay].
 */
@Composable
internal fun FreeToSpendPanel(
    free: FreeToSpend,
    currency: String,
    outlook: MonthOutlook? = null,
    lastDay: LocalDate? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        modifier = Modifier.testTag("month_spending_money_left"),
        title = stringResource(R.string.buckets_spending_money_left),
        legend = {},
    ) {
        if (free.left >= 0) {
            BigNumber(stringResource(R.string.month_per_day, free.perDay.format(currency), currency))
            Spacer(Modifier.height(4.dp))
            // The tile's words, starting the line here.
            Subtext(
                pluralStringResource(R.plurals.buckets_for_days, free.daysLeft, free.daysLeft).capitalizeLocal()
            )
            Spacer(Modifier.height(16.dp))
            val whole = (free.spent + free.left).coerceAtLeast(Double.MIN_VALUE)
            val likely = outlook?.left?.let { free.left - it.likely }
            ProgressBar(free.spent / whole, Nivy, likely = likely?.let { (free.spent + it) / whole })
        } else {
            BigNumber("-${amountAndCode(-free.left, currency)}", expenseRed(panel))
            Spacer(Modifier.height(4.dp))
            Subtext(stringResource(R.string.month_over))
            Spacer(Modifier.height(16.dp))
            ProgressBar(1.0, expenseRed(panel))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = stringResource(R.string.month_spent_amount, free.spent.format(currency), currency),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (free.left >= 0) {
                Text(
                    text = stringResource(R.string.month_left_amount, free.left.format(currency), currency),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
            }
        }
        val left = outlook?.left
        if (left != null && lastDay != null) {
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(
                    color = Nivy,
                    label = stringResource(R.string.month_usually_a_day, approxAmount(outlook.perDay), currency),
                    mark = LegendMark.LightFilled,
                )
            }
            Spacer(Modifier.height(12.dp))
            PanelNote(
                text = if (left.likely >= 0) {
                    stringResource(R.string.month_likely_left, approxAmount(left.likely), currency, dayLabel(lastDay))
                } else {
                    stringResource(R.string.month_likely_short, approxAmount(-left.likely), currency, dayLabel(lastDay))
                },
                // A finding: in the text's color, red only when it's short.
                color = if (left.likely >= 0) MaterialTheme.colorScheme.onSurface else expenseRed(panel),
            )
            Spacer(Modifier.height(4.dp))
            ContextNote(
                when {
                    left.low >= 0 -> stringResource(
                        R.string.month_likely_range_left,
                        approxAmount(left.low),
                        approxAmount(left.high),
                        currency,
                    )
                    left.high < 0 -> stringResource(
                        R.string.month_likely_range_short,
                        approxAmount(-left.high),
                        approxAmount(-left.low),
                        currency,
                    )
                    else -> stringResource(
                        R.string.month_likely_range_either,
                        approxAmount(-left.low),
                        approxAmount(left.high),
                        currency,
                    )
                },
            )
        }
    }
}

// Without a salary there's no spending money to spend from: a way to Budgets, to set one, titled
// and laid out as Budgets' own Split your salary, its button as wide as the panel's content.
@Composable
internal fun SetSalaryPanel() {
    val nav = navigation()
    val mainScreenState = LocalMainScreenState.current
    ChartPanel(
        modifier = Modifier.testTag("month_set_salary"),
        title = stringResource(R.string.buckets_split_salary),
        legend = {},
    ) {
        Subtext(stringResource(R.string.month_set_salary))
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(R.string.buckets_set_up),
            iconStart = R.drawable.ic_plus,
            solidBackground = true,
            // Budgets is a tab of the main screen, under this one: back there, on that tab, where the
            // buckets are set up.
            onClick = {
                mainScreenState.selectTab(MainTab.BUDGET)
                if (!nav.back()) nav.navigateTo(MainScreen)
            },
        )
    }
}

@Composable
internal fun DayByDayPanel(detail: MonthDetail, currency: String, held: Int? = null) {
    val planned = detail.actualPoints < detail.points.size
    // What a finger holds, forgotten with the period.
    var touched by remember(detail.points) { mutableStateOf<Int?>(null) }
    val shown = held ?: touched
    val spansYears = detail.points.isNotEmpty() && detail.points.first().year != detail.points.last().year
    ChartPanel(
        title = stringResource(
            when (detail.step) {
                ChartStep.Day -> R.string.month_day_by_day
                ChartStep.Month -> R.string.month_month_by_month
                ChartStep.Year -> R.string.month_year_by_year
            }
        ),
        legend = {
            if (shown != null) {
                HeldReading(detail.reading(shown), detail.step, spansYears, currency)
            } else {
                LegendDot(color = Nivy, label = stringResource(R.string.month_balance), mark = LegendMark.Line)
                if (planned) {
                    Spacer(Modifier.width(12.dp))
                    LegendDot(color = Orange, label = stringResource(R.string.month_planned), mark = LegendMark.Dashed)
                }
                if (detail.outlook != null) {
                    Spacer(Modifier.width(12.dp))
                    LegendDot(color = Nivy, label = stringResource(R.string.month_likely), mark = LegendMark.Dotted)
                }
            }
        },
    ) {
        MonthBalanceChart(detail, shown) { touched = it }
        val points = detail.points
        val last = points.lastIndex.coerceAtLeast(1)
        val today = detail.todayPoint?.toFloat()?.div(last)
        AxisLabels(
            labels = buildList {
                add(0f to pointLabel(points.first(), detail.step, spansYears))
                if (today != null) add(today to stringResource(R.string.today))
                add(1f to pointLabel(points.last(), detail.step, spansYears))
            },
            // Today stays, the current day; an end so near it that the labels would meet gives way.
            optional = if (today != null) setOf(0, 2) else emptySet(),
        )
        // Where the balance is heading, or how low it goes before then, each saying what it's of.
        val likelyLowest = detail.outlook?.lowest
        if (likelyLowest != null) {
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    if (likelyLowest.day == detail.days.last()) {
                        R.string.month_balance_heading_for
                    } else {
                        R.string.month_likely_lowest
                    },
                    approxAmount(likelyLowest.likely),
                    currency,
                    dayLabel(likelyLowest.day),
                ),
            )
            Spacer(Modifier.height(4.dp))
            ContextNote(stringResource(R.string.month_stays_above, approxAmount(likelyLowest.low), currency))
        }
        detail.lowest?.takeIf { likelyLowest == null }?.let { lowest ->
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    R.string.month_lowest_ahead,
                    lowest.amount.format(currency),
                    currency,
                    dayLabel(lowest.day)
                ),
            )
        }
    }
}

// A held point's date and balance, in the legend's place: the legend's type in the text's color.
@Composable
private fun HeldReading(reading: DayReading, step: ChartStep, spansYears: Boolean, currency: String) {
    Text(
        text = stringResource(
            if (reading.planned) R.string.chart_reading_planned else R.string.chart_reading,
            pointLabel(reading.point, step, spansYears),
            amountAndCode(reading.balance, currency),
        ),
        maxLines = 1,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

/** What's due from today; past the five listed, how many more, this month or by [lastDay] of another period. */
@Composable
internal fun ComingUpPanel(detail: MonthDetail, currency: String, lastDay: LocalDate? = null) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val count = detail.comingUp.size + detail.moreComingUp
    ChartPanel(
        title = stringResource(R.string.month_coming_up),
        legend = { LegendText(pluralStringResource(R.plurals.month_payments, count, count)) },
    ) {
        InfoRows(detail.comingUp) { upcoming ->
            InfoRow(
                lead = dayLabel(upcoming.day),
                title = upcoming.title ?: upcoming.category?.name?.value ?: stringResource(upcoming.type.label()),
                note = upcoming.account?.name?.value,
                value = when (upcoming.type) {
                    TransactionType.INCOME -> "+${amountAndCode(upcoming.amount, currency)}"
                    TransactionType.EXPENSE -> "-${amountAndCode(abs(upcoming.amount), currency)}"
                    TransactionType.TRANSFER -> amountAndCode(upcoming.amount, currency)
                },
                // Money out in the text's color, its minus sign kept.
                valueColor = when (upcoming.type) {
                    TransactionType.INCOME -> incomeGreen(panel)
                    TransactionType.EXPENSE, TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (detail.moreComingUp > 0) {
            Spacer(Modifier.height(12.dp))
            PanelNote(
                if (lastDay != null) {
                    stringResource(R.string.month_more_coming_up_by, detail.moreComingUp, dayLabel(lastDay))
                } else {
                    stringResource(R.string.month_more_coming_up, detail.moreComingUp)
                },
                color = Gray,
            )
        }
    }
}

/**
 * What was spent each step of the period, its average so far a dashed line over the bars, named in
 * the legend and said under them as the finding; then what the spending leaves out of the
 * statistics. What the income leaves out is said under the habit tiles, by Saved.
 */
@Composable
internal fun SpentEachDayPanel(detail: MonthDetail, currency: String) {
    // The average a day, as much a month or a year when the bars are: none without spending so far.
    val average = detail.habits?.perDay?.times(
        when (detail.step) {
            ChartStep.Day -> 1.0
            ChartStep.Month -> DaysInYear / MonthsInYear
            ChartStep.Year -> DaysInYear
        }
    )?.takeIf { it > 0 && detail.actualPoints > 0 }
    ChartPanel(
        title = stringResource(
            when (detail.step) {
                ChartStep.Day -> R.string.month_spent_each_day
                ChartStep.Month -> R.string.month_spent_each_month
                ChartStep.Year -> R.string.month_spent_each_year
            }
        ),
        legend = {
            // Money out, in the text's color as its bars are; gray in minimal colors, as they are.
            LegendDot(
                color = if (ColorMode.minimal) Gray else MaterialTheme.colorScheme.onSurface,
                label = stringResource(R.string.month_spent)
            )
            if (average != null) {
                Spacer(Modifier.width(12.dp))
                LegendDot(color = Gray, label = stringResource(R.string.month_average), mark = LegendMark.Dashed)
            }
            if (detail.plannedDays.isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                LegendDot(color = Orange, label = stringResource(R.string.month_planned))
            }
        },
    ) {
        DailyBars(detail, average)
        val points = detail.points
        AxisLabels(
            barLabels(points, detail.step).map { (index, label) ->
                val point = points[index]
                (index + SlotMiddle) / points.size to when (label) {
                    BarLabel.DayNumber -> "${point.dayOfMonth}"
                    BarLabel.Date -> dayLabel(point)
                    BarLabel.MonthName -> pointLabel(point, ChartStep.Month, spansYears = false)
                    BarLabel.Year -> "${point.year}"
                }
            }
        )
        if (average != null) {
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    when (detail.step) {
                        ChartStep.Day -> R.string.month_average_a_day
                        ChartStep.Month -> R.string.month_average_a_month
                        ChartStep.Year -> R.string.month_average_a_year
                    },
                    average.format(currency),
                    currency,
                )
            )
        }
        // What the period's spending leaves out of the statistics, said as spending.
        val leftOut = detail.leftOut.lines(spending = true)
            .map { it.copy(text = R.string.month_spending_left_out) }
            .toImmutableList()
        if (leftOut.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LeftOutNote(leftOut, currency)
        }
    }
}

@Composable
internal fun PacePanel(
    pace: Pace,
    currency: String,
    month: Month?,
    outlook: MonthOutlook? = null,
    days: List<LocalDate> = emptyList(),
) {
    val previousName = pace.previousMonth?.displayName().orEmpty()
    ChartPanel(
        title = stringResource(R.string.month_compared_with, previousName),
        legend = {
            // This month's spending in the text's color, as its line is; the month before's gray.
            LegendDot(
                color = MaterialTheme.colorScheme.onSurface,
                label = month?.displayName()?.take(ShortMonth).orEmpty(),
                mark = LegendMark.Line,
            )
            Spacer(Modifier.width(12.dp))
            LegendDot(color = Gray, label = previousName.take(ShortMonth), mark = LegendMark.Line)
        },
    ) {
        val ahead = outlook?.spending?.takeIf { days.isNotEmpty() }
        PaceChart(pace, ahead, days.size)
        val count = maxOf(pace.previous.size, pace.current.size, if (ahead != null) days.size else 0)
        val day = pace.current.lastIndex
        AxisLabels(
            buildList {
                add(0f to "1")
                val at = day / (count - 1f).coerceAtLeast(1f)
                if (at > EdgeRoom && at < 1 - EdgeRoom) add(at to "${day + 1}")
                add(1f to "$count")
            }
        )
        // One finding: what was spent against the month before by the same day. Under it, in grey,
        // where the month's spending is heading, and the range it's 80% likely to end in, a line
        // each. With nothing to compare, where it's heading is the finding.
        val before = pace.previous.getOrNull(day)
        val by = pace.comparedTo?.let { dayLabel(it) }
        val compared = if (before != null && by != null) {
            val difference = before - pace.current.last()
            if (difference >= 0) {
                stringResource(R.string.month_spent_less_than_by, difference.format(currency), currency, by)
            } else {
                stringResource(R.string.month_spent_more_than_by, (-difference).format(currency), currency, by)
            }
        } else {
            null
        }
        val end = ahead?.lastOrNull()
        val heading = end?.let {
            stringResource(
                R.string.month_spending_heading_for,
                approxAmount(it.likely),
                currency,
                dayLabel(days.last()),
            )
        }
        val finding = compared ?: heading
        if (finding != null) {
            Spacer(Modifier.height(12.dp))
            PanelNote(finding)
            if (compared != null && heading != null) {
                Spacer(Modifier.height(4.dp))
                ContextNote(heading)
            }
            if (end != null) {
                Spacer(Modifier.height(4.dp))
                ContextNote(rangeText(end, currency))
            }
        }
    }
}

// 80% likely between the band's edges.
@Composable
@ReadOnlyComposable
private fun rangeText(band: Band, currency: String): String =
    stringResource(R.string.month_likely_range, approxAmount(band.low), approxAmount(band.high), currency)

private const val EdgeRoom = 0.12f
private const val SlotMiddle = 0.5f
private const val DaysInYear = 365.25
private const val MonthsInYear = 12
private const val ShortMonth = 3
