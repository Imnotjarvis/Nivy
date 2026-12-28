package com.nivy.reports.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.reports.trends.AccountsArea
import com.nivy.reports.trends.LegendsInRow
import com.nivy.reports.trends.NetWorthChart
import com.nivy.reports.trends.NetWorthLegend
import com.nivy.reports.trends.RidgesAxis
import com.nivy.reports.trends.RidgesChart
import com.nivy.reports.trends.ShortMonth
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.accountKeys
import com.nivy.reports.trends.monthAxis
import com.nivy.reports.trends.monthName
import com.nivy.reports.trends.monthYear
import com.nivy.reports.trends.rangePhrase
import com.nivy.reports.trends.sidesText
import com.nivy.reports.trends.signedPercent
import com.nivy.reports.trends.simulationsText
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.period
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LabelsWithRoom
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.MonthLabels
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.signedAmount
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
        legend = { NetWorthLegend(forecast = shown.ahead.isNotEmpty(), adjusted = shown.adjusted != null) },
    ) {
        NetWorthChart(
            values = shown.worth,
            selected = null,
            outlook = shown.ahead,
            adjusted = shown.adjusted,
        )
        MonthLabels(monthAxis(months, shown.lead), months.size, selected = null)
        Spacer(Modifier.height(12.dp))
        val end = shown.ahead.lastOrNull()
        if (end == null) {
            val phrase = rangePhrase(shown.range, months.first(), shown.since?.period())
            val change = shown.worth.last() - shown.start
            PanelNote(netWorthChange(shown.start, change, currency, phrase).amountsUnbroken(currency))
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
 * The net worth's [change] from what it was at the [start], over the months its [phrase] says: how much,
 * and of how much, when it started above nothing and that doesn't hide with it.
 */
@Composable
@ReadOnlyComposable
private fun netWorthChange(start: Double, change: Double, currency: String, phrase: String): String =
    if (start > 0 && !AmountPrivacy.hidesHint(AmountKind.Mixed)) {
        stringResource(
            R.string.trends_change,
            signedAmount(change, currency),
            currency,
            phrase,
            signedPercent(change / start)
        )
    } else {
        stringResource(R.string.trends_change_amount, signedAmount(change, currency), currency, phrase)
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
        MonthLabels(monthAxis(remember(shown) { shown.from.periods(count) }), count, selected = null)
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
        RidgesAxis(curves) { LabelsWithRoom(it) }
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
