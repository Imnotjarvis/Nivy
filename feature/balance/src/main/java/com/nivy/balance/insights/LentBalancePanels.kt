package com.nivy.balance.insights

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.balance.detail.BalanceAxis
import com.nivy.balance.detail.BalanceLegend
import com.nivy.balance.detail.DailyBars
import com.nivy.balance.detail.LikelyLowestNotes
import com.nivy.balance.detail.LowestAheadNote
import com.nivy.balance.detail.MonthBalanceChart
import com.nivy.balance.detail.PaceAxis
import com.nivy.balance.detail.PaceChart
import com.nivy.balance.detail.PaceLegend
import com.nivy.balance.detail.PaceNotes
import com.nivy.balance.detail.SpendingLeftOutNote
import com.nivy.balance.detail.SpentAxis
import com.nivy.balance.detail.SpentLegend
import com.nivy.balance.detail.likelyLowestText
import com.nivy.balance.detail.paceDays
import com.nivy.balance.detail.staysAboveText
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.todayLabel
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// The net worth screen's panels in an answer: its own charts, labels and notes over what the answer
// kept, standing still, under titles that say what they're of without the screen around them.

/**
 * A month's balance day by day, as Day by day draws it. Where nothing ahead is lower than today's, or
 * nothing is ahead, the finding is the lowest it has been.
 */
@Composable
internal fun LentMonthBalance(shown: MonthBalanceShown) {
    val count = shown.balances.size
    val lastDay = shown.firstDay.plusDays(count - 1L)
    val today = shown.today?.let { shown.firstDay.daysTo(it) }
    val soFar = if (today != null) today + 1 else count
    ChartPanel(
        title = stringResource(R.string.insights_balance_day_by_day),
        legend = { BalanceLegend(planned = soFar < count, forecast = shown.forecast != null) },
    ) {
        MonthBalanceChart(shown.balances, soFar, shown.forecast)
        BalanceAxis(
            first = dayLabel(shown.firstDay),
            last = dayLabel(lastDay),
            today = today?.let { it / (count - 1f) to todayLabel(shown.firstDay.plusDays(it.toLong())) },
        )
        val likely = shown.likelyLowest
        val lowest = shown.lowest
        when {
            likely != null -> LikelyLowestNotes(
                finding = likelyLowestText(likely, lastDay, shown.currency).whole(dayLabel(likely.day)),
                above = staysAboveText(likely, shown.currency).whole(" ${shown.currency}"),
            )
            lowest == null -> Unit
            shown.today != null && lowest.day > shown.today ->
                LowestAheadNote(lowest.day, lowest.amount, shown.currency)
            else -> LowestPointNote(lowest, shown.currency)
        }
    }
}

// The lowest the balance has been, and the day it was: "Lowest point: 1,204.50 EUR on Nov 6".
@Composable
private fun LowestPointNote(lowest: LowestPoint, currency: String) {
    val day = dayLabel(lowest.day)
    Spacer(Modifier.height(12.dp))
    PanelNote(
        stringResource(R.string.month_lowest_point, lowest.amount.format(currency), currency, day)
            .whole(" $currency", day)
    )
}

/**
 * What was spent each day of a month, as Spent each day draws it: the average so far while the month
 * runs, and the month named with a finished one's, as nothing else in the panel does.
 */
@Composable
internal fun LentDailyBars(shown: DailyBarsShown) {
    val today = shown.today?.let { shown.firstDay.daysTo(it) }
    ChartPanel(
        title = stringResource(R.string.month_spent_each_day),
        legend = { SpentLegend(average = true, planned = shown.planned.isNotEmpty()) },
    ) {
        DailyBars(
            spent = shown.spent,
            actual = if (today != null) today + 1 else shown.spent.size,
            today = today,
            planned = remember(shown) { shown.planned.toSet() },
            average = shown.average,
        )
        SpentAxis(
            points = remember(shown) { shown.spent.indices.map { shown.firstDay.plusDays(it.toLong()) } },
            step = ChartStep.Day,
        )
        Spacer(Modifier.height(12.dp))
        PanelNote(
            if (today != null) {
                stringResource(R.string.month_average_a_day, shown.average.format(shown.currency), shown.currency)
            } else {
                stringResource(
                    R.string.insights_average_a_day_in,
                    amountAndCode(shown.average, shown.currency).whole(" ${shown.currency}"),
                    monthNamed(YearMonth.from(shown.firstDay)),
                )
            }
        )
        SpendingLeftOutNote(LeftOut(spending = shown.leftOut), shown.currency)
    }
}

/** A month's spending against the month before's, as Compared with last month draws it. */
@Composable
internal fun LentPace(shown: PaceShown) {
    val month = YearMonth.from(shown.firstDay)
    val before = monthName(month.minusMonths(1))
    val day = shown.current.lastIndex
    // The month before ends on the day before this one starts.
    val comparedAt = shown.comparedTo?.let { shown.previous.size - it.daysTo(shown.firstDay) }
    val forecast = shown.forecast
    ChartPanel(
        title = stringResource(R.string.insights_spending_against, before),
        legend = { PaceLegend(monthName(month), before) },
    ) {
        PaceChart(shown.current, shown.previous, comparedAt, forecast)
        PaceAxis(day, paceDays(shown.current, shown.previous, forecast))
        PaceNotes(
            spent = shown.current.last(),
            before = comparedAt?.let(shown.previous::getOrNull),
            by = shown.comparedTo,
            end = forecast?.lastOrNull(),
            // Today's is the forecast's first.
            lastDay = forecast?.let { shown.firstDay.plusDays(day.toLong() + it.lastIndex) },
            currency = shown.currency,
        )
    }
}

// [month]'s whole name in the app's language: "October".
@Composable
@ReadOnlyComposable
private fun monthName(month: YearMonth): String = Month.fromMonthValue(month.monthValue).displayName()

// [month]'s name, with its year when it isn't this year's, as dates have it: "October 2025".
@Composable
@ReadOnlyComposable
private fun monthNamed(month: YearMonth): String {
    val name = monthName(month)
    return if (month.year == LocalTimeProvider.current.localDateNow().year) {
        name
    } else {
        stringResource(R.string.trends_month_year, name, month.year)
    }
}

// This text with none of the [phrases] in it to be broken between two lines: a date, or a currency's code
// with the space before it.
private fun String.whole(vararg phrases: String): String =
    phrases.fold(this) { text, phrase -> text.replace(phrase, phrase.replace(' ', NoBreak)) }

// The days from this one to [day]: its place among a month's days, counted from the first.
private fun LocalDate.daysTo(day: LocalDate): Int = ChronoUnit.DAYS.between(this, day).toInt()

private const val NoBreak = '\u00A0'
