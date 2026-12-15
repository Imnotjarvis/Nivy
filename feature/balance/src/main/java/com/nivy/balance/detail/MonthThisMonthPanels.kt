package com.nivy.balance.detail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.nivy.wallet.utils.format
import java.time.LocalDate
import kotlin.math.abs

// ---- This month

@Composable
internal fun FreeToSpendPanel(
    free: FreeToSpend,
    currency: String,
    outlook: MonthOutlook? = null,
    lastDay: LocalDate? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        modifier = Modifier.testTag("month_free_to_spend"),
        title = stringResource(R.string.month_free_to_spend),
        legend = {},
    ) {
        if (free.left >= 0) {
            BigNumber(stringResource(R.string.month_per_day, free.perDay.format(currency), currency))
            Spacer(Modifier.height(4.dp))
            Subtext(pluralStringResource(R.plurals.month_days_left_spending, free.daysLeft, free.daysLeft))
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

// Without a salary there's no spending money to spend from: a way to Budgets, to set one.
@Composable
internal fun SetSalaryPanel() {
    val nav = navigation()
    val mainScreenState = LocalMainScreenState.current
    ChartPanel(
        modifier = Modifier.testTag("month_set_salary"),
        title = stringResource(R.string.month_free_to_spend),
        legend = {},
    ) {
        Subtext(stringResource(R.string.month_set_salary))
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier.padding(horizontal = 8.dp),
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
        val likelyLowest = detail.outlook?.lowest
        if (likelyLowest != null) {
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    if (likelyLowest.day == detail.days.last()) {
                        R.string.month_likely_by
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
                    R.string.month_lowest_point,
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

@Composable
internal fun SpentEachDayPanel(detail: MonthDetail, currency: String) {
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
            if (detail.plannedDays.isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                LegendDot(color = Orange, label = stringResource(R.string.month_planned))
            }
        },
    ) {
        // The average a day, as much a month or a year when the bars are.
        val average = detail.habits?.perDay?.times(
            when (detail.step) {
                ChartStep.Day -> 1.0
                ChartStep.Month -> DaysInYear / MonthsInYear
                ChartStep.Year -> DaysInYear
            }
        )
        DailyBars(detail, average, currency)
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
        // What the period's spending and income leave out of the statistics, under its first total.
        val leftOut = detail.leftOut.lines(spending = true, income = true)
        if (leftOut.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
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
        val before = pace.previous.getOrNull(day)
        val by = pace.comparedTo?.let { dayLabel(it) }
        if (before != null && by != null) {
            Spacer(Modifier.height(12.dp))
            val difference = before - pace.current.last()
            PanelNote(
                text = if (difference >= 0) {
                    stringResource(R.string.month_less_than_by, difference.format(currency), currency, by)
                } else {
                    stringResource(R.string.month_more_than_by, (-difference).format(currency), currency, by)
                },
            )
        }
        val end = ahead?.lastOrNull()
        if (end != null) {
            // Where the month's spending is heading; under it, how that compares with the month
            // before, and the range it's 80% likely to end in, a line each.
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(R.string.month_likely_by, approxAmount(end.likely), currency, dayLabel(days.last()))
            )
            val previousTotal = pace.previous.lastOrNull()
            if (previousTotal != null && previousTotal > 0) {
                val difference = end.likely - previousTotal
                Spacer(Modifier.height(4.dp))
                ContextNote(
                    stringResource(
                        if (difference >= 0) R.string.month_likely_more else R.string.month_likely_less,
                        approxAmount(abs(difference)),
                        currency,
                        previousName,
                    )
                )
            }
            Spacer(Modifier.height(4.dp))
            ContextNote(rangeText(end, currency))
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
