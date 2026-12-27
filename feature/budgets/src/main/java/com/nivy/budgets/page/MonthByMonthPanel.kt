package com.nivy.budgets.page

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.range.BudgetFigure
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.PartLooksLegend
import com.nivy.budgets.range.RangeAxisLabels
import com.nivy.budgets.range.aMonth
import com.nivy.budgets.range.budgetFigures
import com.nivy.budgets.range.look
import com.nivy.budgets.range.partLabels
import com.nivy.budgets.range.rangeTimes
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.TrackBars
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.keptAmount

/**
 * A budget a month at a time, or a year past three years of them, as Budgets draws it over a range:
 * what it allows a month, and a bar a part of what it spent against what the part allows. On a month,
 * the months end in it ([ofMonth]) and its name is in bold; over a range, the running one's is. Under
 * them, of the finished parts alone, how many stayed within the limit and what they spent a month.
 */
@Composable
internal fun MonthByMonthPanel(
    parts: BudgetRange,
    ofMonth: Boolean,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val years = parts.step == ChartStep.Year
    val figure = budgetFigures(parts).single()
    val times = rangeTimes(parts, LocalPeriodState.current.startDayOfMonth)
    ChartPanel(
        modifier = modifier,
        title = stringResource(if (years) R.string.month_year_by_year else R.string.month_month_by_month),
        legend = {
            val limit = keptAmount(figure.budget.amount.value, currency, AmountKind.Spending)
            LegendText(stringResource(R.string.buckets_a_month, limit))
        },
    ) {
        TrackBars(
            tracks = figure.limits,
            fills = figure.spent,
            looks = parts.parts.map { it.look },
            color = Nivy,
            height = 88.dp,
        )
        RangeAxisLabels(if (ofMonth) partLabels(times, marked = parts.parts.lastIndex) else partLabels(times))
        PartLooksLegend(parts.parts, years) { figure.spent[it] > 0 }
        spentAMonthOfWhole(parts, figure)?.let { average ->
            Spacer(Modifier.height(12.dp))
            PanelNote(withinText(figure, years, upToNow = ofMonth && parts.parts.last().running))
            Spacer(Modifier.height(4.dp))
            ContextNote(
                stringResource(
                    R.string.month_average_a_month,
                    formatAmount(average, currency, kind = AmountKind.Spending),
                    currency,
                )
            )
        }
    }
}

// How many of the whole parts stayed within the limit: "the last 5 months" when they lead [upToNow].
@Composable
@ReadOnlyComposable
private fun withinText(figure: BudgetFigure, years: Boolean, upToNow: Boolean): String = pluralStringResource(
    when {
        upToNow -> R.plurals.budget_page_within_last_months
        years -> R.plurals.budget_page_within_years
        else -> R.plurals.budget_page_within_months
    },
    figure.whole,
    figure.kept,
    figure.whole,
)

/** What the whole [parts] spent of their budget, [figure], a month: null without one. */
internal fun spentAMonthOfWhole(parts: BudgetRange, figure: BudgetFigure): Double? {
    val whole = parts.parts.indices.filter { parts.parts[it].whole }
    return aMonth(whole.sumOf { figure.spent[it] }, whole.sumOf { parts.parts[it].months })
}
