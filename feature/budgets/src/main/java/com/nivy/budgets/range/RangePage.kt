package com.nivy.budgets.range

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import com.nivy.budgets.buckets.LeftOutRows
import com.nivy.budgets.buckets.PairRow
import com.nivy.budgets.buckets.PanelLeftOut
import com.nivy.budgets.buckets.SetUpBucketsPanel
import com.nivy.budgets.buckets.WhereItWentRows
import com.nivy.budgets.buckets.bucketColor
import com.nivy.budgets.buckets.bucketName
import com.nivy.budgets.buckets.keptAmount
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
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.TrackBars
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.amountAndCode
import kotlin.math.abs

/**
 * The Budget tab over a period that isn't a month, a bar a month or a year of it: the spending money
 * each didn't spend, the figures, the buckets built up so far, where the salary went, then where
 * what was spent went and the budgets. Without a salary set, fixed or [salaryFromIncome], the way to
 * set it up instead of the first four, and with no budget either, [onAddBudget], the way to add one
 * in it. A budget's tap opens its page over the period ([onBudget]); [onSetUp] opens the buckets' sheet.
 */
@Composable
internal fun ColumnScope.RangeSections(
    range: BudgetRange,
    currency: String,
    salaryFromIncome: Boolean,
    onSetUp: () -> Unit,
    onBudget: (Budget) -> Unit,
    onAddBudget: (() -> Unit)? = null,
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
        SetUpBucketsPanel(onSetUp = onSetUp, onAddBudget = onAddBudget)
        Spacer(Modifier.height(16.dp))
    }
    if (showsSpent) {
        ChartPanel(
            title = stringResource(R.string.buckets_where_it_went),
            legend = {
                LegendText(
                    stringResource(R.string.buckets_spent_amount, keptAmount(spent.sumOf { it.amount }, currency))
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
 * The spending money over the range: what the finished parts, the whole ones, kept of it, or what's
 * left of all of it while none is whole; a bar a part of what it spent, a tick where what it had
 * ends. The legend names what the bars draw, and under them their looks besides filled. Its finding,
 * how many of the whole parts stayed within it, has the ones that went over named under it.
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
                amount < 0 -> stringResource(R.string.buckets_over, keptAmount(-amount, currency))
                kept != null -> stringResource(R.string.buckets_not_spent_amount, keptAmount(amount, currency))
                else -> stringResource(R.string.buckets_left, keptAmount(amount, currency))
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
                    if (years) R.plurals.buckets_of_finished_years else R.plurals.buckets_of_finished_months,
                    kept.parts,
                    keptAmount(kept.of, currency),
                    kept.parts,
                )
            } else {
                stringResource(R.string.buckets_of, keptAmount(freeOverall(range), currency))
            },
        )
        Spacer(Modifier.height(20.dp))
        TrackBars(tracks, fills, looks = range.parts.map { it.look }, color = color, height = 132.dp)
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
            overInText(range)?.let {
                Spacer(Modifier.height(4.dp))
                ContextNote(it)
            }
        }
    }
}

// The whole parts that went over, named as the chart's labels name them, a month short with its year
// when the range spans years, kept whole on a narrow phone: "Over in Jul and Sep". Null without one.
@Composable
@ReadOnlyComposable
private fun overInText(range: BudgetRange): String? {
    val startDay = LocalPeriodState.current.startDayOfMonth
    val spansYears = spansYears(range)
    val names = wentOver(range).map { part ->
        val point = partPoint(part, range.step, startDay)
        pointLabel(point, range.step, spansYears).replace(' ', NoBreak)
    }
    if (names.isEmpty()) return null
    val all = names.dropLast(1).reduceOrNull { list, name -> stringResource(R.string.buckets_list_more, list, name) }
        ?.let { stringResource(R.string.buckets_list_last, it, names.last()) }
        ?: names.single()
    return stringResource(R.string.buckets_over_in_parts, all)
}

// Whether the range's parts are in more than one year: a month's name then has its year.
private fun spansYears(range: BudgetRange): Boolean = range.parts.first().first.year != range.parts.last().last.year

// The range's figures, two tiles a row, or one the whole row where it would leave a hole or break a
// word, as "11 of 15 times" on a narrow phone.
@Composable
private fun RangeStatTiles(range: BudgetRange, currency: String) {
    val tiles = rangeTiles(range)
    val years = range.step == ChartStep.Year
    val spansYears = spansYears(range)
    StatTiles(
        stats = listOfNotNull(
            tiles.spentAMonth?.let {
                Stat(
                    label = stringResource(R.string.buckets_spent_a_month),
                    value = amountAndCode(it, currency),
                    // What there was to spend a month: the tile's note is short enough for a narrow phone.
                    note = tiles.toSpendAMonth
                        ?.let { free -> stringResource(R.string.buckets_of, keptAmount(free, currency)) }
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
                    value = pluralStringResource(R.plurals.buckets_kept_times, it.of, it.kept, it.of),
                    note = stringResource(
                        R.string.buckets_budgets_in_parts,
                        pluralStringResource(R.plurals.buckets_budgets_count, it.budgets, it.budgets),
                        pluralStringResource(
                            if (years) R.plurals.buckets_years_count else R.plurals.buckets_months_count,
                            it.parts,
                            it.parts,
                        ),
                    ),
                )
            },
        ),
        fillsRows = true,
    )
}

@Composable
@ReadOnlyComposable
private fun salaryShare(tenths: Int): String =
    stringResource(R.string.buckets_of_salary, percentTenths(tenths))

@Composable
@ReadOnlyComposable
private fun leftOrOver(left: Double, currency: String): String = if (left >= 0) {
    stringResource(R.string.buckets_left, keptAmount(left, currency))
} else {
    stringResource(R.string.buckets_over, keptAmount(-left, currency))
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
 * wasn't spent, with what of it the parts not finished yet have; or, in red, how far the spending
 * went over the salary. Under them, a row each as the month's Salary split has them ([LeftOutRows]),
 * what was left out of the statistics: the income while the salary is taken from it
 * ([salaryFromIncome]), the bills, and what was moved to investments and taken out of them.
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
                note = total.aMonth?.let { stringResource(R.string.buckets_a_month, keptAmount(it, currency)) },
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
        LeftOutRows(salaryLeftOut(range.leftOut, salaryFromIncome), currency)
    }
}

// What of the not spent the parts not finished yet have: the running one's, or with parts still to
// come.
@Composable
@ReadOnlyComposable
private fun notOverText(notOver: NotOver, years: Boolean, currency: String): String = stringResource(
    when {
        notOver.toCome && years -> R.string.buckets_of_it_years_not_finished
        notOver.toCome -> R.string.buckets_of_it_months_not_finished
        years -> R.string.buckets_of_it_this_year
        else -> R.string.buckets_of_it_this_month
    },
    keptAmount(notOver.amount, currency),
)

/**
 * Each budget over the range: what it allows a month, a bar a part against what the part allows,
 * how often it was kept, its finding, in the text's color, and what it took a month, in grey. A tap
 * opens its page. The header says how often all of them were kept.
 */
@Composable
private fun BudgetsPanel(range: BudgetRange, currency: String, labels: PartLabels, onBudget: (Budget) -> Unit) {
    val years = range.step == ChartStep.Year
    val keptIn = if (years) R.plurals.buckets_budget_kept_years else R.plurals.buckets_budget_kept_months
    ChartPanel(
        title = stringResource(R.string.budgets),
        legend = {
            rangeTiles(range).budgetsKept?.let {
                LegendText(pluralStringResource(R.plurals.buckets_budgets_kept_times, it.of, it.kept, it.of))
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
                    value = stringResource(R.string.buckets_a_month, keptAmount(figure.budget.amount.value, currency)),
                )
                Spacer(Modifier.height(12.dp))
                TrackBars(
                    tracks = figure.limits,
                    fills = figure.spent,
                    looks = range.parts.map { it.look },
                    color = Nivy,
                    height = 56.dp,
                )
                RangeAxisLabels(labels)
                Spacer(Modifier.height(8.dp))
                // Where the two don't fit side by side, what it took a month goes under the finding.
                EndsLine(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    start = {
                        Text(
                            text = if (figure.whole > 0) {
                                pluralStringResource(keptIn, figure.whole, figure.kept, figure.whole)
                            } else {
                                ""
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    },
                    end = {
                        LegendText(
                            figure.aMonth?.let { stringResource(R.string.buckets_a_month, keptAmount(it, currency)) }
                                .orEmpty()
                        )
                    },
                )
            }
        }
        PartLooksLegend(range.parts, years) { part -> figures.any { it.spent[part] > 0 } }
    }
}

private const val NoBreak = '\u00A0'
