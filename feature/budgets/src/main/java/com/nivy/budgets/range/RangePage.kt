package com.nivy.budgets.range

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.PairRow
import com.nivy.budgets.buckets.PanelLeftOut
import com.nivy.budgets.buckets.SetUpBucketsPanel
import com.nivy.budgets.buckets.WhereItWentRows
import com.nivy.budgets.buckets.bucketColor
import com.nivy.budgets.buckets.bucketName
import com.nivy.budgets.buckets.salaryLeftOut
import com.nivy.budgets.buckets.whereItWentLeftOut
import com.nivy.data.model.Budget
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.amountAndCode
import kotlin.math.abs

/**
 * The Budget tab over a period that isn't a month, a bar a month or a year of it: the spending money
 * each didn't spend, the figures, the buckets built up so far, where the salary went, then where
 * what was spent went and the budgets. Without a salary set, fixed or [salaryFromIncome], the way to
 * set it up instead of the first four. A budget's tap opens its page over the period ([onBudget]);
 * [onSetUp] opens the buckets' sheet.
 */
@Composable
internal fun ColumnScope.RangeSections(
    range: BudgetRange,
    currency: String,
    salaryFromIncome: Boolean,
    onSetUp: () -> Unit,
    onBudget: (Budget) -> Unit,
) {
    val labels = partLabels(range)
    val spent = whereItWent(range)
    val spentLeftOut = whereItWentLeftOut(range.leftOut)
    // Everything spent may have been left out of the statistics: the panel then only says so.
    val showsSpent = spent.isNotEmpty() || spentLeftOut.isNotEmpty()
    if (salaryFromIncome || range.parts.any { it.salary > 0 }) {
        SpendingMoneyPanel(range, currency, labels)
        Spacer(Modifier.height(16.dp))
        RangeStatTiles(range, currency)
        Spacer(Modifier.height(16.dp))
        soFar(range)?.let {
            SoFarPanel(it, range, currency, labels)
            Spacer(Modifier.height(16.dp))
        }
        SalaryWentPanel(range, currency, labels, salaryFromIncome)
        if (showsSpent || range.budgets.isNotEmpty()) {
            GroupTitle(stringResource(R.string.buckets_from_spending_money))
        }
    } else {
        SetUpBucketsPanel(onSetUp = onSetUp)
        Spacer(Modifier.height(16.dp))
    }
    if (showsSpent) {
        ChartPanel(
            title = stringResource(R.string.buckets_where_it_went),
            legend = {
                LegendText(
                    stringResource(R.string.buckets_spent_amount, amountAndCode(spent.sumOf { it.amount }, currency))
                )
            },
        ) {
            if (spent.isNotEmpty()) WhereItWentRows(spent, currency)
            PanelLeftOut(spentLeftOut, currency, top = if (spent.isNotEmpty()) 16.dp else 0.dp)
        }
    }
    if (range.budgets.isNotEmpty()) {
        if (showsSpent) Spacer(Modifier.height(16.dp))
        BudgetsPanel(range, currency, labels, onBudget)
    }
}

/**
 * The spending money over the range: what the whole parts kept of it, or what's left of all of it
 * while none is whole; a bar a part of what it spent, a tick where what it had ends. The legend
 * names what the bars draw, and under them their looks besides filled.
 */
@Composable
private fun SpendingMoneyPanel(range: BudgetRange, currency: String, labels: PartLabels) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val color = bucketColor(Bucket.SpendingMoney)
    val years = range.step == ChartStep.Year
    val kept = kept(range)
    val amount = kept?.amount ?: leftOverall(range)
    val tracks = range.parts.map { it.free }
    val fills = range.parts.map { it.spent }
    ChartPanel(
        modifier = Modifier.testTag("range_spending_money"),
        title = stringResource(R.string.buckets_spending_money),
        legend = {
            spendingSeries(tracks, fills).forEachIndexed { index, series ->
                if (index > 0) Spacer(Modifier.width(12.dp))
                when (series) {
                    SpendingSeries.Spent -> LegendDot(color, stringResource(R.string.buckets_spent))
                    SpendingSeries.Over -> LegendDot(expenseRed(panel), stringResource(R.string.buckets_over_legend))
                }
            }
        },
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = when {
                amount < 0 -> stringResource(R.string.buckets_over, amountAndCode(-amount, currency))
                kept != null -> stringResource(R.string.buckets_not_spent_amount, amountAndCode(amount, currency))
                else -> stringResource(R.string.buckets_left, amountAndCode(amount, currency))
            },
            style = MaterialTheme.typography.headlineSmall.copy(
                color = if (amount < 0) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(4.dp))
        LegendText(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = if (kept != null) {
                pluralStringResource(
                    if (years) R.plurals.buckets_of_years_over else R.plurals.buckets_of_months_over,
                    kept.parts,
                    amountAndCode(kept.of, currency),
                    kept.parts,
                )
            } else {
                stringResource(R.string.buckets_of, amountAndCode(freeOverall(range), currency))
            },
        )
        Spacer(Modifier.height(20.dp))
        TrackBars(parts = range.parts, tracks = tracks, fills = fills, color = color, height = 132.dp)
        RangeAxisLabels(labels)
        PartLooksLegend(range.parts, years) { fills[it] > 0 }
        if (kept != null) {
            Spacer(Modifier.height(16.dp))
            PanelNote(
                pluralStringResource(
                    if (years) R.plurals.buckets_within_years else R.plurals.buckets_within_months,
                    kept.parts,
                    kept.within,
                    kept.parts,
                )
            )
        }
    }
}

@Composable
private fun RangeStatTiles(range: BudgetRange, currency: String) {
    val tiles = rangeTiles(range)
    val years = range.step == ChartStep.Year
    val spansYears = range.parts.first().first.year != range.parts.last().last.year
    StatTiles(
        listOfNotNull(
            tiles.spentAMonth?.let {
                Stat(
                    label = stringResource(R.string.buckets_spent_a_month),
                    value = amountAndCode(it, currency),
                    // What there was to spend a month: the tile's note is short enough for a narrow phone.
                    note = tiles.toSpendAMonth
                        ?.let { free -> stringResource(R.string.buckets_of, amountAndCode(free, currency)) }
                        .orEmpty(),
                )
            },
            Stat(
                label = stringResource(R.string.buckets_put_away),
                value = amountAndCode(tiles.putAway, currency),
                note = tiles.putAwayTenths?.let { salaryShare(it) }.orEmpty(),
            ),
            tiles.best?.let {
                Stat(
                    label = stringResource(if (years) R.string.buckets_best_year else R.string.buckets_best_month),
                    value = partName(it.part, range.step, spansYears),
                    note = leftOrOver(it.left, currency),
                )
            },
            tiles.tightest?.let {
                Stat(
                    label = stringResource(
                        if (years) R.string.buckets_tightest_year else R.string.buckets_tightest_month
                    ),
                    value = partName(it.part, range.step, spansYears),
                    note = leftOrOver(it.left, currency),
                )
            },
            tiles.billsAMonth?.let {
                Stat(
                    label = stringResource(R.string.buckets_bills_a_month),
                    value = amountAndCode(it, currency),
                    note = tiles.billsTenths?.let { tenths -> salaryShare(tenths) }.orEmpty(),
                )
            },
            tiles.budgetsKept?.let {
                Stat(
                    label = stringResource(R.string.buckets_budgets_kept),
                    value = stringResource(R.string.buckets_kept_of, it.kept, it.of),
                    note = pluralStringResource(
                        if (years) R.plurals.buckets_years_of_budgets else R.plurals.buckets_months_of_budgets,
                        it.budgets,
                        it.budgets,
                    ),
                )
            },
        )
    )
}

@Composable
@ReadOnlyComposable
private fun salaryShare(tenths: Int): String =
    stringResource(R.string.buckets_of_salary, percentTenths(tenths))

@Composable
@ReadOnlyComposable
private fun leftOrOver(left: Double, currency: String): String = if (left >= 0) {
    stringResource(R.string.buckets_left, amountAndCode(left, currency))
} else {
    stringResource(R.string.buckets_over, amountAndCode(-left, currency))
}

// A part by name in a tile: its month, with its year when the range spans years, or its year.
@Composable
@ReadOnlyComposable
private fun partName(part: RangePart, step: ChartStep, spansYears: Boolean): String {
    val point = partPoint(part, step, LocalPeriodState.current.startDayOfMonth)
    return when {
        step == ChartStep.Year -> "${point.year}"
        spansYears -> pointLabel(point, ChartStep.Month, spansYears = true)
        else -> Month.fromMonthValue(point.monthValue).displayName()
    }
}

/**
 * Where the salary went: a bar a part, the buckets stacked in the order they come out of the
 * salary, under the salary's line, dashed across; then a row a bucket, and what no bucket took and
 * wasn't spent, with what of it the parts not over yet have; or, in red, how far the spending went
 * over the salary. Under them what was left out of the statistics: the income while the salary is
 * taken from it ([salaryFromIncome]), and what was moved to investments.
 */
@Composable
private fun SalaryWentPanel(range: BudgetRange, currency: String, labels: PartLabels, salaryFromIncome: Boolean) {
    val parts = range.parts
    val notSpent = notSpent(range)
    val over = notSpent.amount < 0
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    ChartPanel(
        title = stringResource(R.string.buckets_salary_went),
        legend = { LegendText(amountAndCode(parts.sumOf { it.salary }, currency)) },
    ) {
        SalaryBars(parts)
        RangeAxisLabels(labels)
        PartLooksLegend(parts, range.step == ChartStep.Year) { part -> parts[part].salaryStack().any { it > 0 } }
        Spacer(Modifier.height(20.dp))
        InfoRows(bucketTotals(range)) { total ->
            PairRow(
                dot = bucketColor(total.bucket),
                title = bucketName(total.bucket),
                value = amountAndCode(total.amount, currency),
                note = total.aMonth?.let { stringResource(R.string.buckets_a_month, amountAndCode(it, currency)) },
                trailing = total.tenths?.let { percentTenths(it) },
            )
        }
        Spacer(Modifier.height(12.dp))
        // Not spent is the room left under the salary's line, which nothing is drawn in: no mark.
        PairRow(
            dot = if (over) red else Color.Transparent,
            title = stringResource(if (over) R.string.buckets_over_legend else R.string.buckets_not_spent),
            // How far it went over, as "X over" says it.
            value = amountAndCode(abs(notSpent.amount), currency),
            note = notSpent.notOver?.let { notOverText(it, range.step == ChartStep.Year, currency) },
            trailing = notSpent.tenths?.let { percentTenths(it) },
            valueColor = if (over) red else MaterialTheme.colorScheme.onSurface,
            // The longer note, with an amount in the thousands, takes two lines rather than being cut.
            noteLines = 2,
        )
        PanelLeftOut(salaryLeftOut(range.leftOut, salaryFromIncome), currency)
    }
}

// What of the not spent the parts not over yet have: the running one's, or with parts still to come.
@Composable
@ReadOnlyComposable
private fun notOverText(notOver: NotOver, years: Boolean, currency: String): String = stringResource(
    when {
        notOver.toCome && years -> R.string.buckets_of_it_years_not_over
        notOver.toCome -> R.string.buckets_of_it_months_not_over
        years -> R.string.buckets_of_it_this_year
        else -> R.string.buckets_of_it_this_month
    },
    amountAndCode(notOver.amount, currency),
)

/**
 * Each budget over the range: what it allows a month, a bar a part against what the part allows,
 * how often it was kept and what it took a month. A tap opens its page.
 */
@Composable
private fun BudgetsPanel(range: BudgetRange, currency: String, labels: PartLabels, onBudget: (Budget) -> Unit) {
    val years = range.step == ChartStep.Year
    val keptIn = if (years) R.plurals.buckets_budget_kept_years else R.plurals.buckets_budget_kept_months
    ChartPanel(
        title = stringResource(R.string.budgets),
        legend = {
            rangeTiles(range).budgetsKept?.let {
                LegendText(
                    pluralStringResource(
                        if (years) R.plurals.buckets_budgets_kept_years else R.plurals.buckets_budgets_kept_months,
                        it.of,
                        it.kept,
                        it.of,
                    )
                )
            }
        },
    ) {
        val figures = budgetFigures(range)
        figures.forEachIndexed { index, figure ->
            if (index > 0) Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier
                    .clickableNoIndication(rememberInteractionSource()) { onBudget(figure.budget) }
                    .testTag("range_budget"),
            ) {
                InfoRow(
                    title = figure.budget.name.value,
                    value = stringResource(
                        R.string.buckets_a_month,
                        amountAndCode(figure.budget.amount.value, currency),
                    ),
                )
                Spacer(Modifier.height(12.dp))
                TrackBars(
                    parts = range.parts,
                    tracks = figure.limits,
                    fills = figure.spent,
                    color = Nivy,
                    height = 56.dp,
                )
                RangeAxisLabels(labels)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.padding(horizontal = 8.dp)) {
                    if (figure.whole > 0) {
                        LegendText(
                            modifier = Modifier.weight(1f),
                            text = pluralStringResource(
                                keptIn,
                                figure.whole,
                                figure.kept,
                                figure.whole,
                            ),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(8.dp))
                    figure.aMonth?.let {
                        LegendText(stringResource(R.string.buckets_a_month, amountAndCode(it, currency)))
                    }
                }
            }
        }
        PartLooksLegend(range.parts, years) { part -> figures.any { it.spent[part] > 0 } }
    }
}
