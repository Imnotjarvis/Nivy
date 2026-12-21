package com.nivy.transactions

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AddedUpLines
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.addedUpAxis
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.utils.format
import kotlin.math.abs

/**
 * The period's money added up, under its switcher, its title folding it: on an account's page what
 * came in and what went out, each line's end with what it came to; on a category's, its one line
 * over the period before's, as the net worth screen's pace. [onFoldingChange] as [ChartPanel]'s.
 */
@Composable
internal fun PeriodChartPanel(
    chart: PeriodChart,
    period: TimePeriod,
    currency: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onFoldingChange: (Boolean) -> Unit = {},
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val green = incomeGreen(panel)
    val red = expenseRed(panel)
    // Money out's line, in the text's color: red is kept for more going out than came in.
    val out = MaterialTheme.colorScheme.onSurface
    val income = chart.income
    val expenses = chart.expenses
    if (income != null && expenses != null) {
        ChartPanel(
            modifier = modifier.testTag("period_chart"),
            title = stringResource(R.string.income_vs_expenses),
            legend = {
                LegendDot(color = green, label = stringResource(R.string.income), mark = LegendMark.Line)
                Spacer(Modifier.width(12.dp))
                LegendDot(color = out, label = stringResource(R.string.expenses), mark = LegendMark.Line)
            },
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            onFoldingChange = onFoldingChange,
        ) {
            AddedUp(chart, lines = listOf(income to green, expenses to out), currency = currency)
            Spacer(Modifier.height(12.dp))
            // The figure first: green when more came in, red when more went out, as the cash flow
            // is then below zero.
            val left = income.last() - expenses.last()
            PanelNote(
                text = stringResource(
                    if (left >= 0) R.string.period_chart_more_in else R.string.period_chart_more_out,
                    abs(left).format(currency),
                    currency,
                    dayLabel(chart.through),
                ),
                color = if (left >= 0) green else red,
            )
        }
    } else {
        val line = income ?: expenses ?: return
        val color = if (income != null) green else out
        val before = chart.before
        val names = periodNames(period, chart)
        ChartPanel(
            modifier = modifier.testTag("period_chart"),
            title = when {
                before != null -> stringResource(R.string.month_compared_with, names.beforeName)
                income != null -> stringResource(R.string.income)
                else -> stringResource(R.string.expenses)
            },
            legend = {
                if (before != null) {
                    LegendDot(color = color, label = names.now, mark = LegendMark.Line)
                    Spacer(Modifier.width(12.dp))
                    LegendDot(color = Gray, label = names.before, mark = LegendMark.Line)
                }
            },
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            onFoldingChange = onFoldingChange,
        ) {
            AddedUp(chart, lines = listOf(line to color), currency = null)
            if (before != null) {
                Spacer(Modifier.height(12.dp))
                // More or less than before is a finding, in the text's color: not over anything.
                val less = before.bySameDay - line.last()
                PanelNote(
                    text = stringResource(
                        if (less >= 0) R.string.month_less_than_by else R.string.month_more_than_by,
                        abs(less).format(currency),
                        currency,
                        dayLabel(before.sameDay),
                    ),
                )
            }
        }
    }
}

// The [lines] over the period before's, where there's one, and the days under them.
@Composable
private fun AddedUp(chart: PeriodChart, lines: List<Pair<List<Double>, Color>>, currency: String?) {
    val count = maxOf(chart.points.size, chart.before?.points?.size ?: 0)
    AddedUpLines(count, lines, currency, before = chart.before?.addedUp)
    AxisLabels(addedUpAxis(chart.points, chart.step, reached = chart.points.indexOfLast { it <= chart.through }, count))
}

/** The period's name and the period before's, short for the legend, and the latter whole for the title. */
private class PeriodNames(val now: String, val before: String, val beforeName: String)

// A month's are month names; a calendar year's, years; any other period's, now and before.
@Composable
@ReadOnlyComposable
private fun periodNames(period: TimePeriod, chart: PeriodChart): PeriodNames {
    val month = period.month
    val first = chart.points.first()
    return when {
        month != null -> {
            val previous = Month.fromMonthValue((month.monthValue + MonthsInYear - 2) % MonthsInYear + 1)
            PeriodNames(
                now = month.displayName().take(ShortMonth),
                before = previous.displayName().take(ShortMonth),
                beforeName = previous.displayName(),
            )
        }

        chart.step == ChartStep.Month && chart.points.size == MonthsInYear && first.dayOfYear == 1 ->
            PeriodNames(now = "${first.year}", before = "${first.year - 1}", beforeName = "${first.year - 1}")

        else -> PeriodNames(
            now = stringResource(R.string.period_chart_now),
            before = stringResource(R.string.period_chart_before),
            beforeName = stringResource(R.string.period_chart_period_before),
        )
    }
}

private const val ShortMonth = 3
private const val MonthsInYear = 12
