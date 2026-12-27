package com.nivy.reports.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationId
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.navigation.FigureScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.weekdayName
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.abs

/**
 * What the blocks of the page's list draw: a range's [detail], its months' labels under the charts, [axis],
 * and the range in words, [phrase], with the month marked, [selected], on each chart. [range] is how
 * another range's take their place; [aheadLook] outlives it.
 */
internal class TrendsBlocks(
    val range: ChangingContent<*>,
    val detail: TrendsDetail,
    val selected: Int,
    val currency: String,
    val simulations: List<SimulationSummary>?,
    val axis: List<Pair<Float, String>>,
    val phrase: String,
    val aheadLook: AheadLook,
    val onSelect: (Int) -> Unit,
) {
    val months get() = detail.months
}

/**
 * The trends under the range's selector: the net worth now, then the net worth, with the saved
 * simulations once read, money in and out, spending, habits and records, a group each. Tapping or
 * dragging across a chart picks the month every chart marks; an underlined amount opens the
 * transactions it counts, [onOpen].
 */
internal fun LazyListScope.trendsSections(
    blocks: TrendsBlocks,
    onOpenSimulator: (SimulationId?) -> Unit,
    onOpen: (FigureScreen) -> Unit,
) {
    block(blocks, "summary") {
        Spacer(Modifier.height(24.dp))
        NetWorthSummary(blocks.detail, blocks.currency)
    }
    netWorth(blocks, onOpenSimulator)
    moneyInAndOut(blocks, onOpen)
    spending(blocks, onOpen)
    habitsAndRecords(blocks)
}

private fun LazyListScope.netWorth(blocks: TrendsBlocks, onOpenSimulator: (SimulationId?) -> Unit) {
    val detail = blocks.detail
    title(blocks, R.string.net_worth)
    block(blocks, "net_worth") {
        NetWorthPanel(detail, blocks.selected, blocks.currency, blocks.onSelect)
    }
    block(blocks, "ahead") {
        detail.outlook?.takeIf { it.spread.isNotEmpty() }?.let { outlook ->
            val ahead = ahead(blocks.months.last().period, outlook.spread.size)
            if (ahead.size == outlook.spread.size) {
                Spacer(Modifier.height(16.dp))
                AheadPanel(outlook, ahead, blocks.currency, blocks.aheadLook)
            }
        }
    }
    block(blocks, "what_if") {
        if (blocks.simulations != null) {
            Spacer(Modifier.height(16.dp))
            WhatIfPanel(blocks.simulations, blocks.currency, onOpenSimulator)
        }
    }
    block(blocks, "accounts") {
        val held = detail.accounts.isNotEmpty() || detail.owed.isNotEmpty()
        // Its chart stands on zero: beside amounts that show, its heights would tell the balances.
        if (held && blocks.months.size > 1 && !AmountPrivacy.hidesHint(AmountKind.Balance)) {
            Spacer(Modifier.height(16.dp))
            AccountsPanel(
                accounts = detail.accounts,
                owed = detail.owed,
                axis = blocks.axis,
                selected = blocks.selected,
                currency = blocks.currency,
                onSelect = blocks.onSelect,
            )
        }
    }
}

private fun LazyListScope.moneyInAndOut(blocks: TrendsBlocks, onOpen: (FigureScreen) -> Unit) {
    val months = blocks.months
    title(blocks, R.string.trends_money_in_and_out)
    block(blocks, "income_expenses") {
        IncomeExpensesPanel(months, blocks.axis, blocks.selected, blocks.currency, blocks.onSelect, onOpen)
    }
    // What's saved, and its share of the income, would tell income or spending from the one that shows.
    block(blocks, "saved") {
        if (!AmountPrivacy.hidesHint(AmountKind.Flow)) {
            Spacer(Modifier.height(16.dp))
            SavedPanel(months, blocks.axis, blocks.selected, blocks.currency, blocks.onSelect)
        }
    }
    block(blocks, "savings_rate") {
        if (months.any { it.savingsRate != null } && !AmountPrivacy.hidesHint(AmountKind.Flow)) {
            Spacer(Modifier.height(16.dp))
            SavingsRatePanel(months, blocks.axis, blocks.selected, blocks.onSelect)
        }
    }
}

private fun LazyListScope.spending(blocks: TrendsBlocks, onOpen: (FigureScreen) -> Unit) {
    val detail = blocks.detail
    title(blocks, R.string.trends_spending)
    block(blocks, "categories") {
        if (detail.categories.isNotEmpty()) {
            CategoriesPanel(
                categories = detail.categories,
                axis = blocks.axis,
                selected = blocks.selected,
                month = blocks.months[blocks.selected].period,
                currency = blocks.currency,
                onSelect = blocks.onSelect,
                onOpen = onOpen,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
    block(blocks, "changes") {
        if (detail.changes.isNotEmpty()) {
            ChangesPanel(detail.changes, blocks.months.last().period, blocks.currency, onOpen)
            Spacer(Modifier.height(16.dp))
        }
    }
    block(blocks, "shifts") {
        if (detail.shifts.isNotEmpty()) {
            val shifts = remember(detail.shifts) { detail.shifts.map { it.row() } }
            ShiftsPanel(shifts, blocks.currency, kind = AmountKind.Spending)
            Spacer(Modifier.height(16.dp))
        }
    }
    block(blocks, "fixed_flexible") {
        FixedFlexiblePanel(blocks.months, blocks.axis, blocks.selected, blocks.phrase, blocks.onSelect)
    }
}

private fun LazyListScope.habitsAndRecords(blocks: TrendsBlocks) {
    val detail = blocks.detail
    title(blocks, R.string.trends_habits)
    block(blocks, "habits") {
        StatTiles(habitStats(blocks.months, detail.habits, blocks.currency, blocks.phrase))
    }
    block(blocks, "when") {
        detail.punchCard?.let { cells ->
            Spacer(Modifier.height(16.dp))
            WhenPanel(cells, blocks.currency, kind = detail.punchCardKind)
        }
    }
    block(blocks, "calendar") {
        detail.calendar?.let { calendar ->
            Spacer(Modifier.height(16.dp))
            CalendarPanel(calendar, blocks.currency)
        }
    }
    block(blocks, "records") {
        val records = recordStats(detail.records, blocks.currency)
        if (records.isNotEmpty()) {
            GroupTitle(stringResource(R.string.trends_records))
            StatTiles(records)
        }
    }
}

// A group's title. It says the same for every range, but it's where what's over it ends.
private fun LazyListScope.title(blocks: TrendsBlocks, @StringRes text: Int) =
    block(blocks, key = "title_$text", contentType = "title") { GroupTitle(stringResource(text)) }

// A block of the page, an item of its list: another range's takes its place where it is. One that some
// ranges have nothing for is there for them too, empty, so that it comes and goes in step with the rest.
// Built anew, a chart lets go of a finger dragging across it just then. No two but the titles are built
// alike, so what's left of one as it scrolls away isn't kept for another.
private fun LazyListScope.block(
    blocks: TrendsBlocks,
    key: String,
    contentType: String = key,
    content: @Composable ColumnScope.() -> Unit,
) = item(key = key, contentType = contentType) {
    KeptWhileChanging(blocks.range)
    InPlace(blocks.range, content = content)
}

// Keeps the item in the list until [change] is at rest, also where another range leaves it no place on the
// screen, as one the screen's top cuts that has gone empty: its old picture still turns into what comes there.
@Composable
private fun KeptWhileChanging(change: ChangingContent<*>) {
    if (!change.changing) return
    val item = LocalPinnableContainer.current
    DisposableEffect(item) {
        val pinned = item?.pin()
        onDispose { pinned?.release() }
    }
}

// ---- Parts

// Legend dots, a few to a row.
@Composable
internal fun LegendRows(items: List<Pair<Color, String>>) {
    items.chunked(LegendsInRow).forEachIndexed { index, row ->
        if (index > 0) Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.padding(horizontal = 8.dp)) {
            row.forEachIndexed { column, (color, label) ->
                if (column > 0) Spacer(Modifier.width(12.dp))
                LegendDot(color = color, label = label)
            }
        }
    }
}

/**
 * The labels under a chart of [periods], a slot each: short names for a few months, initials for
 * a year, and past that only each January's year, and the first month's unless a January is near.
 * The first [lead] of them come before the range the chart is over, and don't make it longer.
 */
@Composable
@ReadOnlyComposable
internal fun monthAxis(periods: List<TimePeriod>, lead: Int = 0): List<Pair<Float, String>> {
    val names = periods.map { monthName(it) }
    return when {
        periods.size <= ShortNamesUpTo -> evenly(names.map { it.take(ShortName) })
        periods.size - lead <= InitialsUpTo -> evenly(names.map { it.take(1) })
        else -> {
            val januaries = periods.indices.filter { periods[it].month?.monthValue == 1 }
            val first = 0.takeIf { januaries.none { january -> january < LabelRoom } }
            (listOfNotNull(first) + januaries).map { index ->
                (index + Half) / periods.size to shortMonthYear(periods[index])
            }
        }
    }
}

// The months after [last], as many as [count].
internal fun ahead(last: TimePeriod, count: Int): List<TimePeriod> {
    val month = last.month ?: return emptyList()
    val year = last.year ?: return emptyList()
    return (1..count).map { month.incrementMonthPeriod(it.toLong(), year) }
}

/**
 * The [range] as a change over it says it, its [first] month named where it has no length of its own;
 * or the month the change is counted [since], a later one, when there is ([changeSince]).
 */
@Composable
@ReadOnlyComposable
internal fun rangePhrase(range: TrendsRange, first: TimePeriod, since: TimePeriod?): String =
    when (range.takeIf { since == null }) {
        TrendsRange.ThreeMonths -> stringResource(R.string.trends_in_three_months)
        TrendsRange.SixMonths -> stringResource(R.string.trends_in_six_months)
        TrendsRange.Year -> stringResource(R.string.trends_in_a_year)
        TrendsRange.All, null -> stringResource(R.string.trends_since, monthYear(since ?: first))
    }

@Composable
@ReadOnlyComposable
internal fun overTitle(range: TrendsRange, first: TimePeriod): String = when (range) {
    TrendsRange.ThreeMonths -> stringResource(R.string.trends_over_three_months)
    TrendsRange.SixMonths -> stringResource(R.string.trends_over_six_months)
    TrendsRange.Year -> stringResource(R.string.trends_over_the_year)
    TrendsRange.All -> stringResource(R.string.since_time, monthYear(first))
}

@Composable
@ReadOnlyComposable
internal fun monthName(period: TimePeriod): String = period.month?.displayName().orEmpty()

/** The [period]'s month, with its year when it isn't this year's: "July", "July 2025". */
@Composable
@ReadOnlyComposable
internal fun monthInYear(period: TimePeriod): String {
    val thisYear = LocalTimeProvider.current.localDateNow().year
    return if ((period.year ?: thisYear) == thisYear) monthName(period) else monthYear(period)
}

@Composable
@ReadOnlyComposable
internal fun monthYear(period: TimePeriod): String =
    stringResource(R.string.trends_month_year, monthName(period), period.year ?: 0)

/** The [period]'s month short, with its year: "Jul 2025". */
@Composable
@ReadOnlyComposable
internal fun shortMonthYear(period: TimePeriod): String =
    "${monthName(period).take(ShortName)} ${period.year ?: ""}".trim()

@Composable
@ReadOnlyComposable
internal fun weekdayDate(day: LocalDate): String =
    stringResource(
        R.string.trends_weekday_date,
        weekdayName(day.dayOfWeek, TextStyle.FULL),
        dayLabel(day)
    )

@Composable
@ReadOnlyComposable
internal fun categoryName(series: CategorySeries): String = when {
    series.other -> stringResource(R.string.trends_others)
    else -> series.category?.name?.value ?: stringResource(R.string.unspecified)
}

// A stacked part's color: its own (its grey in minimal colors), and grey for the others together:
// a lighter one in minimal colors, where the items' greys are near the text's.
internal fun partColor(color: Color?, other: Boolean): Color = when {
    other || color == null -> if (ColorMode.minimal) Gray.copy(alpha = OthersAlpha) else Gray
    else -> color
}

// The months to average over: the full ones, or all of them when none is full yet.
internal fun fullOrAll(months: List<MonthTrend>): List<MonthTrend> = months.filter { it.full }.ifEmpty { months }

internal fun signedPercent(share: Double) = (if (share >= 0) "+" else "-") + percent(abs(share))

internal fun shadeAlpha(level: Int) = ShadeBase + ShadeStep * level

internal const val DaysInWeek = 7

private const val ShortNamesUpTo = 12
private const val InitialsUpTo = 15
private const val ShortName = 3
private const val Half = 0.5f

// The slots a label needs past the first month's before the next one.
private const val LabelRoom = 6

/** The most legend dots in a row. */
internal const val LegendsInRow = 3
private const val ShadeBase = 0.2f
private const val ShadeStep = 0.2f
private const val OthersAlpha = 0.45f
