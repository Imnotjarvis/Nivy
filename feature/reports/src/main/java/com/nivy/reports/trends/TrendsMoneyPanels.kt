package com.nivy.reports.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.unbroken
import kotlin.math.abs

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
    // What the range is measured from comes before its months, and can't be picked.
    val start = detail.start
    val lead = if (start != null) 1 else 0
    val before = months.getOrNull(selected - 1)?.netWorth ?: start?.netWorth
    val outlook = detail.outlook
    val adjusted = detail.adjustedNetWorth
    ChartPanel(
        title = overTitle(detail.range, months.first().period),
        legend = { NetWorthLegend(forecast = outlook != null, adjusted = adjusted != null) },
        // Over any range, or a longer title, "Since September 2023", would push it under.
        legendUnder = true,
    ) {
        NetWorthChart(
            values = listOfNotNull(start?.netWorth) + months.map { it.netWorth },
            selected = selected + lead,
            bubble = buildList {
                add(BubbleText(monthYear(chosen.period), BubbleLine.Label))
                add(amountText(chosen.netWorth, currency, BubbleLine.Amount) { "$it $currency".unbroken() })
                if (before != null) {
                    val moved = chosen.netWorth - before
                    val month = monthName(chosen.period)
                    add(
                        amountText(abs(moved), currency, if (moved >= 0) BubbleLine.Gain else BubbleLine.Loss) {
                            val sign = if (moved >= 0) "+" else "-"
                            stringResource(R.string.trends_in_month, sign + it, currency, month)
                        }
                    )
                }
                // Not for a month whose prices the others are adjusted to, or whose net worth is nothing.
                val worth = adjusted?.values?.get(selected)
                if (worth != null && worth != chosen.netWorth) {
                    add(
                        amountText(worth, currency, BubbleLine.Label) {
                            stringResource(R.string.trends_adjusted_amount, it, currency)
                        }
                    )
                    val month = shortMonthYear(adjusted.pricesOf.period()).unbroken()
                    add(BubbleText(stringResource(R.string.trends_with_prices_as_in, month), BubbleLine.Label))
                }
            },
            onSelect = { onSelect(it - lead) },
            outlook = outlook?.months,
            adjusted = adjusted?.let { listOfNotNull(start?.netWorth) + it.values },
            first = lead,
        )
        val ahead = ahead(months.last().period, outlook?.months?.size ?: 0)
        val periods = listOfNotNull(start?.period) + months.map { it.period } + ahead
        val axis = monthAxis(periods, lead)
        MonthLabels(axis, periods.size, selected + lead)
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

// A line of the bubble with an [amount] in it, which [line] puts into words.
@Composable
private fun amountText(
    amount: Double,
    currency: String,
    kind: BubbleLine,
    line: @Composable (String) -> String,
) = BubbleText(
    text = line(amount.format(currency)).amountsUnbroken(currency),
    kind = kind,
    shown = line(amount.formatAlways(currency)).amountsUnbroken(currency),
)

/**
 * The keys to the net worth's line and, with them, to the months ahead as likely and to the line adjusted
 * for inflation: side by side, or on more lines where they don't fit on one, as in larger text.
 */
@Composable
internal fun NetWorthLegend(forecast: Boolean, adjusted: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendDot(color = Nivy, label = stringResource(R.string.trends_actual), mark = LegendMark.Line)
        if (forecast) {
            LegendDot(color = Nivy, label = stringResource(R.string.trends_likely), mark = LegendMark.Dotted)
        }
        if (adjusted) {
            LegendDot(
                color = AdjustedColor,
                label = stringResource(R.string.trends_adjusted),
                mark = LegendMark.Line,
            )
        }
    }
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
        MonthLabels(axis, count, selected)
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
        MonthLabels(axis, months.size, selected)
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
        MonthLabels(axis, months.size, selected)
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
        MonthLabels(axis, months.size, selected)
    }
}
