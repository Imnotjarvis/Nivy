package com.nivy.reports.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.incomeGreen
import com.nivy.navigation.FigureScreen
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.ui.component.AmountLink
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PairedBars
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.RateLine
import com.nivy.wallet.ui.component.SavedBars
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.wholeAmount
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.unbroken

// ---- Net worth

@Composable
internal fun NetWorthPanel(
    detail: TrendsDetail,
    selected: Int,
    currency: String,
    onSelect: (Int) -> Unit,
) {
    val months = detail.months
    val chosen = months[selected]
    val before = months.getOrNull(selected - 1)
    val outlook = detail.outlook
    val adjusted = detail.adjustedNetWorth
    ChartPanel(
        title = overTitle(detail.range, months.first().period),
        legend = {
            // Under the others, as beside them it doesn't fit on smaller phones.
            Column(horizontalAlignment = Alignment.End) {
                Row {
                    ActualKey()
                    if (outlook != null) {
                        Spacer(Modifier.width(12.dp))
                        ForecastKey()
                    }
                }
                if (adjusted != null) {
                    Spacer(Modifier.height(4.dp))
                    AdjustedKey()
                }
            }
        },
    ) {
        NetWorthChart(
            values = months.map { it.netWorth },
            selected = selected,
            bubble = buildList {
                add(monthYear(chosen.period) to BubbleLine.Label)
                add(amountAndCode(chosen.netWorth, currency) to BubbleLine.Amount)
                if (before != null) {
                    val moved = chosen.netWorth - before.netWorth
                    val change = stringResource(
                        R.string.trends_in_month,
                        signed(moved, currency),
                        currency,
                        monthName(chosen.period),
                    )
                    add(change to if (moved >= 0) BubbleLine.Gain else BubbleLine.Loss)
                }
                // Not for the range's first month, in whose euros the others are adjusted.
                val worth = adjusted?.get(selected)
                if (worth != null && worth != chosen.netWorth) {
                    val line = stringResource(R.string.trends_adjusted_amount, worth.format(currency), currency)
                    add(line to BubbleLine.Label)
                }
            },
            onSelect = onSelect,
            outlook = outlook?.months,
            adjusted = adjusted,
        )
        val ahead = ahead(months.last().period, outlook?.months?.size ?: 0)
        val periods = months.map { it.period } + ahead
        val axis = monthAxis(periods)
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == periods.size })
        if (outlook != null) {
            val end = outlook.months.lastOrNull()
            if (end != null && ahead.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                PanelNote(
                    stringResource(
                        R.string.trends_likely_end,
                        monthName(ahead.last()),
                        approxAmount(end.likely),
                        currency,
                    )
                )
                Spacer(Modifier.height(4.dp))
                ContextNote(
                    stringResource(R.string.month_likely_range, approxAmount(end.low), approxAmount(end.high), currency)
                )
            }
            outlook.milestone?.let { milestone ->
                Spacer(Modifier.height(12.dp))
                PanelNote(
                    stringResource(
                        R.string.trends_likely_milestone,
                        approxAmount(milestone.amount),
                        currency,
                        monthYear(milestone.likely),
                    )
                )
                val late = milestone.late
                val range = when {
                    late == null -> stringResource(R.string.trends_likely_or_later, monthYear(milestone.early))
                    late == milestone.early -> null
                    // The months kept whole with their years: a narrow phone wraps the range after
                    // "between", never before a year.
                    else -> stringResource(
                        R.string.trends_likely_between,
                        if (milestone.early.year == late.year) {
                            monthName(milestone.early)
                        } else {
                            monthYear(milestone.early).unbroken()
                        },
                        monthYear(late).unbroken(),
                    )
                }
                range?.let {
                    Spacer(Modifier.height(4.dp))
                    ContextNote(it)
                }
            }
        }
    }
}

/** The legend's key to the net worth's line. */
@Composable
internal fun ActualKey() {
    LegendDot(color = Nivy, label = stringResource(R.string.trends_actual), mark = LegendMark.Line)
}

/** The legend's key to the months ahead as likely. */
@Composable
internal fun ForecastKey() {
    LegendDot(color = Nivy, label = stringResource(R.string.trends_likely), mark = LegendMark.Dotted)
}

/** The legend's key to the net worth adjusted for inflation. */
@Composable
internal fun AdjustedKey() {
    LegendDot(color = AdjustedColor, label = stringResource(R.string.trends_adjusted), mark = LegendMark.Line)
}

/**
 * What each account held month by month and, with something [owed], what accounts owed under it
 * and the net worth across, the chosen month's sides read in the legend's place. An account on
 * both sides is listed once, in one color.
 */
@Composable
internal fun AccountsPanel(
    accounts: List<AccountSeries>,
    owed: List<AccountSeries>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    currency: String,
    onSelect: (Int) -> Unit,
) {
    val sides = remember(accounts, owed) { accountSides(accounts, owed) }
    ChartPanel(
        title = stringResource(R.string.trends_by_account),
        legend = {
            if (owed.isNotEmpty()) {
                // As a held point's reading.
                Text(
                    text = sidesText(sides, selected, currency),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
            }
        },
    ) {
        AccountsArea(sides, selected, onSelect)
        val count = (accounts + owed).first().values.size
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == count })
        Spacer(Modifier.height(12.dp))
        LegendRows(accountKeys(sides))
    }
}

/** The [StackedArea] of the accounts' [sides], each band in its account's color. */
@Composable
internal fun AccountsArea(sides: AccountSides, selected: Int?, onSelect: ((Int) -> Unit)? = null) {
    StackedArea(
        owned = sides.owned.map { it.values },
        ownedColors = sides.owned.map { it.color() },
        owed = sides.owed.map { it.values },
        owedColors = sides.owed.map { it.color() },
        selected = selected,
        onSelect = onSelect,
    )
}

/**
 * The colors and names under the [AccountsArea] of [sides]: each account's, one on both sides once, and
 * with something owed the net worth's line.
 */
@Composable
@ReadOnlyComposable
internal fun accountKeys(sides: AccountSides): List<Pair<Color, String>> =
    (sides.owned + sides.owed.filterNot { it.ownedToo }).map { side ->
        side.color() to (side.account?.name ?: stringResource(R.string.trends_others))
    } + if (sides.owed.isEmpty()) emptyList() else listOf(Nivy to stringResource(R.string.net_worth))

/**
 * The month at [index] of the accounts' [sides], in the legend's place: what they held in all, what they
 * owed, and the net. It wraps between its parts where the row is too narrow.
 */
@Composable
@ReadOnlyComposable
internal fun sidesText(sides: AccountSides, index: Int, currency: String): String {
    val reading = sidesReading(
        owned = sides.owned.sumOf { it.values[index] },
        owed = sides.owed.sumOf { it.values[index] },
    )
    return stringResource(
        R.string.trends_accounts_reading,
        wholeAmount(reading.owned.toDouble()),
        wholeAmount(reading.owed.toDouble()),
        wholeAmount(reading.net.toDouble()),
        currency,
    )
}

// ---- Money in and out

/** Money in and out month by month, and the [selected] month's under them, each opening its transactions. */
@Composable
internal fun IncomeExpensesPanel(
    months: List<MonthTrend>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    currency: String,
    onSelect: (Int) -> Unit,
    onOpen: (FigureScreen) -> Unit,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        title = stringResource(R.string.income_vs_expenses),
        legend = {
            LegendDot(color = incomeGreen(panel), label = stringResource(R.string.income))
            Spacer(Modifier.width(12.dp))
            LegendDot(color = MaterialTheme.colorScheme.onSurface, label = stringResource(R.string.expenses))
        },
    ) {
        PairedBars(months.map { it.income }, months.map { it.expense }, selected, onSelect = onSelect)
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == months.size })
        Spacer(Modifier.height(12.dp))
        val chosen = months[selected]
        PanelNote(
            text = stringResource(R.string.trends_in_the_month, monthInYear(chosen.period)),
            fontWeight = FontWeight.Normal,
        )
        Spacer(Modifier.height(4.dp))
        val income = monthFigure(FigureKind.Income, chosen.period, stringResource(R.string.income))
        val expenses = monthFigure(FigureKind.Expenses, chosen.period, stringResource(R.string.expenses))
        // Side by side, or under each other where the two don't fit a row: far enough apart then for
        // each to answer across 48 dp.
        FlowRow(
            // With the links' own 4 dp, on the notes' edge and 16 dp apart.
            modifier = Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            AmountLink(
                text = stringResource(R.string.trends_amount_in, chosen.income.format(currency), currency),
                onOpen = { onOpen(income) }.takeIf { chosen.income > 0 },
                color = incomeGreen(panel),
            )
            // Money out in the text's color, as amounts are.
            AmountLink(
                text = stringResource(R.string.trends_amount_out, chosen.expense.format(currency), currency),
                onOpen = { onOpen(expenses) }.takeIf { chosen.expense > 0 },
            )
        }
    }
}

@Composable
internal fun SavedPanel(
    months: List<MonthTrend>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    currency: String,
    onSelect: (Int) -> Unit,
) {
    val average = fullOrAll(months).map { it.saved }.average()
    ChartPanel(
        title = stringResource(R.string.trends_saved_each_month),
        legend = { LegendText(stringResource(R.string.month_average_short, amountAndCode(average, currency))) },
    ) {
        SavedBars(months.map { it.saved }, average, selected, onSelect = onSelect)
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == months.size })
    }
}

@Composable
internal fun SavingsRatePanel(
    months: List<MonthTrend>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val average = fullOrAll(months).mapNotNull { it.savingsRate }.takeIf { it.isNotEmpty() }?.average()
    ChartPanel(
        title = stringResource(R.string.trends_savings_rate),
        legend = { average?.let { LegendText(stringResource(R.string.month_average_short, percent(it))) } },
    ) {
        RateLine(months.map { it.savingsRate }, average, selected, onSelect = onSelect)
        AxisLabels(axis, selectedIndex = selected.takeIf { axis.size == months.size })
    }
}
