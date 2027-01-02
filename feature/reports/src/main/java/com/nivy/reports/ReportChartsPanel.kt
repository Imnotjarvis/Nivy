package com.nivy.reports

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.countedInStats
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.SwapInPlace
import com.nivy.reports.trends.monthAxis
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.domain.pure.transaction.incomes
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.FlowChart
import com.nivy.wallet.ui.component.FlowStream
import com.nivy.wallet.ui.component.LabelsWithRoom
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LooksLegend
import com.nivy.wallet.ui.component.MonthLabels
import com.nivy.wallet.ui.component.PairedBars
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.StackedBars
import com.nivy.wallet.ui.component.Tone
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.ui.component.largestAlone
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.shareTenths
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.format
import java.time.YearMonth

/**
 * The report's charts under its totals, one at a time behind a switch: where its income went, by category, and
 * what came in and went out by month. One with nothing to compare isn't offered: without the other there's no
 * switch, and without either no panel.
 */
@Composable
internal fun ReportChartsPanel(state: ReportScreenState) {
    var byMonth by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable(state.charts.byYear) { mutableStateOf<YearMonth?>(null) }

    val months = state.charts.months
    val sides = sides(state)
    val comparesMonths = months.indices.count { month -> sides.any { it.amounts[month] > 0 } } > 1
    val went = whereItWent(state)
    if (went == null && !comparesMonths) return

    val switches = went != null && comparesMonths
    val onMonths = if (switches) byMonth else comparesMonths
    val monthsTitle = stringResource(if (state.charts.byYear) R.string.report_by_year else R.string.report_by_month)
    val categoryTitle = stringResource(R.string.report_by_category)
    Spacer(Modifier.height(16.dp))
    ChartPanel(
        title = if (switches) "" else if (onMonths) monthsTitle else categoryTitle,
        legend = { if (onMonths) SidesLegend(sides) },
    ) {
        if (switches) {
            SegmentedTrack(
                labels = listOf(categoryTitle, monthsTitle),
                selected = if (onMonths) 1 else 0,
                track = MaterialTheme.colorScheme.surface,
            ) { byMonth = it == 1 }
            Spacer(Modifier.height(16.dp))
        }
        SwapInPlace(onMonths) { showsMonths ->
            if (showsMonths) {
                if (switches) {
                    Row(Modifier.padding(horizontal = 8.dp)) { SidesLegend(sides) }
                    Spacer(Modifier.height(16.dp))
                }
                val selected = months.indexOfFirst { it.month == picked }.takeIf { it >= 0 } ?: months.lastIndex
                Months(state, sides, selected) { picked = months[it].month }
            } else if (went != null) {
                FlowChart(went.whole, state.baseCurrency, kind = went.kind)
                went.finding?.let {
                    Spacer(Modifier.height(16.dp))
                    PanelNote(it)
                }
            }
        }
    }
}

// ---- By category

private class Went(val whole: FlowStream, val kind: AmountKind, val finding: String?)

// The income, split into what went out by category and to other accounts, and the page's cash flow. The expenses
// are split instead where the income is hidden, or isn't all it came from: more went out than came in, or was
// transferred in, and isn't counted, than out. None where there's nothing to split, or where how wide the streams
// are would tell what's hidden.
@Composable
@ReadOnlyComposable
private fun whereItWent(state: ReportScreenState): Went? {
    // A category with adjustments of a balance alone hides with the balances, and the others would tell it.
    val adjusts = expenses(state.transactions.countedInStats()).groupBy { it.category }.values
        .any { it.totalKind(AmountKind.Spending) == AmountKind.Mixed }
    val cashFlowKind = if (adjusts) AmountKind.Mixed else state.totalKind(state.cashFlowKind)
    val expensesKind = if (adjusts) AmountKind.Mixed else state.totalKind(AmountKind.Spending)
    val transferredOut = state.transfersOut - if (state.treatTransfersAsIncExp) 0.0 else state.transfersIn
    val fromIncome = !state.moved(-state.balance) && !state.moved(-transferredOut) &&
        !AmountPrivacy.hidesHint(cashFlowKind)
    val kind = if (fromIncome) cashFlowKind else expensesKind
    val categories = state.charts.categories
        .map { FlowStream(it.name ?: stringResource(R.string.unspecified), it.amount) }
    val named = if (categories.size > MostCategories) MostCategories - 1 else categories.size
    val others = FlowStream(stringResource(R.string.trends_others), categories.drop(named).sumOf { it.amount })
    val transfers = FlowStream(stringResource(R.string.account_transfers), transferredOut)
        .takeIf { state.moved(it.amount) && (fromIncome || state.treatTransfersAsIncExp) }
    val cashFlow = FlowStream(stringResource(R.string.report_cash_flow), state.balance, Tone.Kept)
        .takeIf { fromIncome && state.moved(it.amount) }
    val whole = FlowStream(
        label = stringResource(if (fromIncome) R.string.income else R.string.expenses),
        amount = if (fromIncome) state.income else state.expenses,
        parts = categories.take(named) +
            listOfNotNull(others.takeIf { named < categories.size }, transfers, cashFlow),
        income = fromIncome,
    )
    if (whole.parts.size < 2 || AmountPrivacy.hidesHint(kind)) return null

    val streams = categories + listOfNotNull(transfers)
    val finding = largestAlone(streams.map { it.amount }, state.baseCurrency)?.let { most ->
        stringResource(
            if (fromIncome) R.string.report_took_the_most_of_income else R.string.report_took_the_most_of_expenses,
            streams[most].label,
            percentTenths(shareTenths(streams[most].amount / whole.amount)),
        )
    }
    return Went(whole, kind, finding)
}

// ---- By month

/**
 * One side of the report's money month by month, in or out, as its total counts it, and how it's said. It hides
 * by its [kind], and a month of it by its own of the [kinds].
 */
private class Side(
    @StringRes val name: Int,
    @StringRes val amount: Int,
    val color: Color,
    val kind: AmountKind,
    val amounts: List<Double>,
    val kinds: List<AmountKind>,
)

// The sides with anything on them, the income first.
@Composable
@ReadOnlyComposable
private fun sides(state: ReportScreenState): List<Side> {
    val months = state.charts.months
    val sums = months.map { it.sums }
    val counted = state.transactions.countedInStats()
    val withTransfers = state.treatTransfersAsIncExp
    return listOf(
        Side(
            name = R.string.income,
            amount = R.string.trends_amount_in,
            color = incomeGreen(MaterialTheme.colorScheme.surfaceVariant),
            kind = state.totalKind(incomes(counted).totalKind(AmountKind.Income)),
            amounts = sums.map { (if (withTransfers) it.income + it.transferIncome else it.income).toDouble() },
            kinds = months.map { state.totalKind(it.incomeKind) },
        ),
        Side(
            name = R.string.expenses,
            amount = R.string.trends_amount_out,
            color = MaterialTheme.colorScheme.onSurface,
            kind = state.totalKind(expenses(counted).totalKind(AmountKind.Spending)),
            amounts = sums.map { (if (withTransfers) it.expense + it.transferExpense else it.expense).toDouble() },
            kinds = months.map { state.totalKind(it.expensesKind) },
        ),
    ).filter { side -> side.amounts.any { it > 0 } }
}

// Whether a side or a month of this [kind] has no bars: hidden beside one of these that shows.
private fun List<Side>.leaveOut(kind: AmountKind): Boolean = any { AmountPrivacy.hidesBeside(kind, it.kind) }

private val List<Side>.drawn: List<Side> get() = filterNot { leaveOut(it.kind) }

@Composable
private fun SidesLegend(sides: List<Side>) {
    sides.drawn.forEachIndexed { index, side ->
        if (index > 0) Spacer(Modifier.width(12.dp))
        LegendDot(color = side.color, label = stringResource(side.name))
    }
}

// The bars, which month cost the most, and the amounts of the one picked.
@Composable
private fun Months(state: ReportScreenState, sides: List<Side>, selected: Int, onSelect: (Int) -> Unit) {
    val charts = state.charts
    val names = charts.months.map { if (charts.byYear) "${it.month.year}" else monthLabel(it.month) }
    val looks = charts.months.map { it.look }
    val bars = sides.map { side ->
        side.amounts.zip(side.kinds) { amount, kind -> if (sides.leaveOut(kind)) 0.0 else amount }
    }
    if (sides.size > 1) {
        PairedBars(
            income = bars[0],
            expenses = bars[1],
            selected = selected,
            looks = looks,
            incomeKind = sides[0].kind,
            expensesKind = sides[1].kind,
            onSelect = onSelect,
        )
    } else {
        StackedBars(
            series = bars,
            colors = sides.map { it.color },
            selected = selected,
            tag = "report_months",
            looks = looks,
            onSelect = onSelect,
        )
    }
    if (charts.byYear) {
        LabelsWithRoom(evenly(names), selected = selected)
    } else {
        MonthLabels(monthAxis(charts.months.map { it.month }), names.size, selected)
    }
    LooksLegend(
        looks = looks.filterIndexed { month, _ -> bars.any { it[month] > 0 } },
        years = charts.byYear,
    )
    Spacer(Modifier.height(12.dp))
    sides.find { it.name == R.string.expenses }?.let { expenses ->
        largestAlone(expenses.amounts, state.baseCurrency)?.takeUnless { AmountPrivacy.hidesHint(expenses.kinds[it]) }
    }?.let {
        PanelNote(stringResource(R.string.report_cost_the_most, names[it]))
        Spacer(Modifier.height(12.dp))
    }
    PanelNote(stringResource(R.string.trends_in_the_month, names[selected]), fontWeight = FontWeight.Normal)
    Spacer(Modifier.height(4.dp))
    FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        sides.forEach {
            val amount = it.amounts[selected].format(state.baseCurrency, it.kinds[selected])
            PanelNote(
                text = stringResource(it.amount, amount, state.baseCurrency),
                color = it.color,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}

// The streams categories get at most, the last of them the others together: as many as read on a phone.
private const val MostCategories = 6
