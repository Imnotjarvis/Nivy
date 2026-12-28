package com.nivy.balance.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.component.AmountLink
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendMark
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.ProgressBar
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.monthsSpan
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.capitalizeLocal
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.keptAmount
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

// ---- This month

/**
 * The spending money left, in Budgets' words: what's left a day for the days left, as Budgets'
 * "Left a day" and Home say it, with what earlier months went over in grey under it where it counts
 * that; a bar of what was spent of it, and, with an [outlook], what's likely left by the month's
 * [lastDay]. What's left comes from the income and the spending: hidden while some amounts show, it has
 * no bar, it isn't written beside what was spent, nor is what's likely left of it, and nothing says whether
 * it's over, now or in the months before.
 */
@Composable
internal fun FreeToSpendPanel(
    free: FreeToSpend,
    currency: String,
    outlook: MonthOutlook? = null,
    lastDay: LocalDate? = null,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val hidesHint = AmountPrivacy.hidesHint(AmountKind.Flow)
    ChartPanel(
        modifier = Modifier.testTag("month_spending_money_left"),
        title = stringResource(R.string.buckets_spending_money_left),
        legend = {},
    ) {
        if (free.left >= 0 || hidesHint) {
            BigNumber(stringResource(R.string.month_per_day, free.perDay.format(currency, AmountKind.Flow), currency))
            Spacer(Modifier.height(4.dp))
            // The tile's words, starting the line here.
            Subtext(
                pluralStringResource(R.plurals.buckets_for_days, free.daysLeft, free.daysLeft).capitalizeLocal()
            )
            if (!hidesHint) {
                CountedOver(free.over, currency)
                Spacer(Modifier.height(16.dp))
                val whole = (free.spent + free.left).coerceAtLeast(Double.MIN_VALUE)
                val likely = outlook?.left?.let { free.left - it.likely }
                ProgressBar(free.spent / whole, Nivy, likely = likely?.let { (free.spent + it) / whole })
            }
        } else {
            BigNumber("-${amountAndCode(-free.left, currency, AmountKind.Flow)}", expenseRed(panel))
            Spacer(Modifier.height(4.dp))
            Subtext(stringResource(R.string.month_over))
            CountedOver(free.over, currency)
            Spacer(Modifier.height(16.dp))
            ProgressBar(1.0, expenseRed(panel))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = stringResource(
                    R.string.month_spent_amount,
                    free.spent.format(currency, AmountKind.Spending),
                    currency,
                ),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (free.left >= 0 && !hidesHint) {
                Text(
                    text = stringResource(
                        R.string.month_left_amount,
                        free.left.format(currency, AmountKind.Flow),
                        currency,
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
            }
        }
        val left = outlook?.left
        if (outlook != null && hidesHint) {
            // Not what's likely left: once the money is over there's none, and its absence would say so.
            Spacer(Modifier.height(16.dp))
            ContextNote(usuallyADay(outlook.perDay, currency))
        } else if (left != null && lastDay != null) {
            LikelyLeft(left, usual = outlook.perDay, lastDay, currency)
        }
    }
}

// What's [usual] a day, of spending.
@Composable
@ReadOnlyComposable
private fun usuallyADay(usual: Double, currency: String): String =
    stringResource(R.string.month_usually_a_day, approxAmount(usual, AmountKind.Spending), currency)

// What's likely [left] by the [lastDay], under what's [usual] a day, the legend of the bar's light part.
@Composable
private fun LikelyLeft(left: Band, usual: Double, lastDay: LocalDate, currency: String) {
    Spacer(Modifier.height(16.dp))
    Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(color = Nivy, label = usuallyADay(usual, currency), mark = LegendMark.LightFilled)
    }
    Spacer(Modifier.height(12.dp))
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val short = left.likely < 0
    PanelNote(
        text = stringResource(
            if (short) R.string.month_likely_short else R.string.month_likely_left,
            approxAmount(if (short) -left.likely else left.likely, AmountKind.Flow),
            currency,
            dayLabel(lastDay),
        ),
        // A finding: in the text's color, red only when it's short.
        color = if (short) expenseRed(panel) else MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(4.dp))
    ContextNote(
        when {
            left.low >= 0 -> stringResource(
                R.string.month_likely_range_left,
                approxAmount(left.low, AmountKind.Flow),
                approxAmount(left.high, AmountKind.Flow),
                currency,
            )
            left.high < 0 -> stringResource(
                R.string.month_likely_range_short,
                approxAmount(-left.high, AmountKind.Flow),
                approxAmount(-left.low, AmountKind.Flow),
                currency,
            )
            else -> stringResource(
                R.string.month_likely_range_either,
                approxAmount(-left.low, AmountKind.Flow),
                approxAmount(left.high, AmountKind.Flow),
                currency,
            )
        },
    )
}

// What earlier months went [over], which what's left counts: said in Budgets' words, and only then.
@Composable
private fun CountedOver(over: EarlierOver?, currency: String) {
    if (over == null) return
    Subtext(
        stringResource(
            R.string.month_counting_over,
            keptAmount(over.amount, currency, AmountKind.Flow),
            monthsSpan(over.first, over.last),
        )
    )
}

// Without a salary there's no spending money to spend from: a way to Budgets, to set one, titled
// and laid out as Budgets' own Split your salary, its button as wide as the panel's content.
@Composable
internal fun SetSalaryPanel() {
    val nav = navigation()
    val mainScreenState = LocalMainScreenState.current
    ChartPanel(
        modifier = Modifier.testTag("month_set_salary"),
        title = stringResource(R.string.buckets_split_salary),
        legend = {},
    ) {
        Subtext(stringResource(R.string.month_set_salary))
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier.fillMaxWidth(),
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
                HeldReading(heldReading(detail, shown, spansYears, currency))
            } else {
                BalanceLegend(planned = planned, forecast = detail.outlook != null)
            }
        },
        // Laid out for the legend and the longest of the readings, so that a finger along the chart never moves it.
        widestLegend = {
            Box {
                Row { BalanceLegend(planned = planned, forecast = detail.outlook != null) }
                HeldReading(
                    detail.points.indices.map { heldReading(detail, it, spansYears, currency) }.maxBy { it.length }
                )
            }
        },
    ) {
        MonthBalanceChart(
            balances = detail.balances,
            actual = detail.actualPoints,
            likely = detail.outlook?.balances,
            held = shown,
            // The last one there was: of a finished period, how it closed.
            todayKind = detail.balanceKind(detail.actualPoints - 1),
            onHold = { touched = it },
        )
        val points = detail.points
        val last = points.lastIndex.coerceAtLeast(1)
        BalanceAxis(
            first = pointLabel(points.first(), detail.step, spansYears),
            last = pointLabel(points.last(), detail.step, spansYears),
            today = detail.todayPoint?.let { it.toFloat() / last to stringResource(R.string.today) },
        )
        // Where the balance is heading, or how low it goes before then, each saying what it's of.
        val likelyLowest = detail.outlook?.lowest
        if (likelyLowest != null) {
            LikelyLowestNotes(
                finding = likelyLowestText(likelyLowest, detail.days.last(), currency),
                above = staysAboveText(likelyLowest, currency),
            )
        } else {
            detail.lowest?.let { LowestAheadNote(it.day, it.amount, currency) }
        }
    }
}

// What's read of the point held, at [index]: its date and its balance, hidden by its kind.
@Composable
@ReadOnlyComposable
private fun heldReading(detail: MonthDetail, index: Int, spansYears: Boolean, currency: String): String {
    val reading = detail.reading(index)
    return stringResource(
        if (reading.planned) R.string.chart_reading_planned else R.string.chart_reading,
        pointLabel(reading.point, detail.step, spansYears),
        amountAndCode(reading.balance, currency, detail.balanceKind(index)),
    )
}

// A held point's [reading], in the legend's place: the legend's type in the text's color.
@Composable
private fun HeldReading(reading: String) {
    Text(
        text = reading,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

/** What's due in the period, from today; past the five listed, how many more, this month or by another's [lastDay]. */
@Composable
internal fun ComingUpPanel(detail: MonthDetail, currency: String, lastDay: LocalDate? = null) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val count = detail.comingUp.size + detail.moreComingUp
    ChartPanel(
        title = stringResource(R.string.month_coming_up),
        legend = { LegendText(pluralStringResource(R.plurals.month_payments, count, count)) },
    ) {
        InfoRows(detail.comingUp) { upcoming ->
            val amount = amountAndCode(abs(upcoming.amount), currency, upcoming.type.amountKind)
            InfoRow(
                lead = dayLabel(upcoming.day),
                title = upcoming.title ?: upcoming.category?.name?.value ?: stringResource(upcoming.type.label()),
                note = upcoming.account?.name?.value,
                wholeNote = true,
                value = when (upcoming.type) {
                    TransactionType.INCOME -> "+$amount"
                    TransactionType.EXPENSE -> "-$amount"
                    TransactionType.TRANSFER -> amount
                },
                // Money out in the text's color, its minus sign kept.
                valueColor = when (upcoming.type) {
                    TransactionType.INCOME -> incomeGreen(panel)
                    TransactionType.EXPENSE, TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                },
                wrapsTitle = true,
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

/**
 * What was spent each step of the period, its average so far a dashed line over the bars, named in
 * the legend and said under them as the finding; then what was spent in the point [picked], or in the
 * one marked without, which opens its transactions; then what the spending leaves out of the
 * statistics. What the income leaves out is said under the habit tiles, by Saved.
 */
@Composable
internal fun SpentEachDayPanel(
    detail: MonthDetail,
    currency: String,
    links: MonthLinks,
    picked: LocalDate?,
    onPick: (LocalDate) -> Unit,
) {
    val average = detail.averageSpent
    val marked = detail.markedPoint(picked)
    ChartPanel(
        title = stringResource(
            when (detail.step) {
                ChartStep.Day -> R.string.month_spent_each_day
                ChartStep.Month -> R.string.month_spent_each_month
                ChartStep.Year -> R.string.month_spent_each_year
            }
        ),
        legend = { SpentLegend(average = average != null, planned = detail.plannedDays.isNotEmpty()) },
    ) {
        DailyBars(
            // The one hidden on its own could be measured against the others.
            spent = detail.spentByPoint.zip(detail.spentKindByPoint) { spent, kind ->
                if (AmountPrivacy.hidesBeside(kind, AmountKind.Spending)) 0.0 else spent
            },
            actual = detail.actualPoints,
            marked = marked,
            planned = detail.points.indices.filter { index ->
                detail.plannedDays.any { it in detail.points[index]..detail.closingDay(index) }
            }.toSet(),
            average = average,
            onPick = { onPick(detail.points[it]) },
        )
        SpentAxis(detail.points, detail.step)
        if (average != null) {
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    when (detail.step) {
                        ChartStep.Day -> R.string.month_average_a_day
                        ChartStep.Month -> R.string.month_average_a_month
                        ChartStep.Year -> R.string.month_average_a_year
                    },
                    average.format(currency, detail.spentKind),
                    currency,
                )
            )
        }
        if (marked != null) {
            val point = detail.points[marked]
            val spent = detail.spentByPoint[marked]
            // A day by its date, a month with its year only when it isn't this one's, as under Trends' charts.
            val opens = links.point(marked, stringResource(R.string.expenses), pointName(point, detail.step))
            Spacer(Modifier.height(12.dp))
            PanelNote(
                text = when (detail.step) {
                    ChartStep.Day -> stringResource(R.string.month_on_day, dayLabel(point))
                    ChartStep.Month -> stringResource(R.string.trends_in_the_month, monthLabel(YearMonth.from(point)))
                    ChartStep.Year -> stringResource(R.string.trends_in_the_month, "${point.year}")
                },
                fontWeight = FontWeight.Normal,
            )
            Spacer(Modifier.height(4.dp))
            AmountLink(
                modifier = Modifier.padding(horizontal = 4.dp),
                text = stringResource(
                    R.string.amount_spent,
                    amountAndCode(spent, currency, detail.spentKindByPoint[marked]),
                ),
                onOpen = opens.takeIf { spent > 0 },
            )
        }
        SpendingLeftOutNote(detail.leftOut, currency, detail.spendingLeftOutKind)
    }
}

// A [point] on its own, as the page of its transactions has it: "Nov 5", "March 2026", "2026".
@Composable
@ReadOnlyComposable
private fun pointName(point: LocalDate, step: ChartStep): String = when (step) {
    ChartStep.Day -> dayLabel(point)
    ChartStep.Month -> monthYear(YearMonth.from(point))
    ChartStep.Year -> "${point.year}"
}

/**
 * The month's spending by each of its [days], added up, over the whole month before's: with the
 * [outlook], likely to its end too. What was spent against the month before, by the day the [pace] is
 * compared to, is the finding, or, without one, where the spending is heading.
 */
@Composable
internal fun PacePanel(
    pace: Pace,
    currency: String,
    month: Month?,
    outlook: MonthOutlook?,
    days: List<LocalDate>,
) {
    val previousName = pace.previousMonth.displayName()
    ChartPanel(
        title = stringResource(R.string.month_compared_with, previousName),
        legend = { PaceLegend(month?.displayName().orEmpty(), previousName) },
    ) {
        val ahead = outlook?.spending
        val day = pace.current.lastIndex
        val comparedAt = comparedAt(pace.comparedTo, pace.previous, days.first())
        PaceChart(pace.current, pace.previous, comparedAt, ahead)
        PaceAxis(day, paceDays(pace.current, pace.previous, ahead))
        PaceNotes(
            spent = pace.current.last(),
            before = comparedAt?.let(pace.previous::getOrNull),
            by = pace.comparedTo,
            end = ahead?.lastOrNull(),
            lastDay = days.last(),
            currency = currency,
            kind = pace.kind,
        )
    }
}
