package com.nivy.transactions.investment

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.data.NivyCurrency
import kotlinx.collections.immutable.ImmutableList

/**
 * All that an investment's page shows of its value over a [range], of those [offered] and one of one's own: its
 * [graph], and the [finding] under it. [dates] are the graph's ends or, where there's nothing to draw and so no graph,
 * those picked, null for one that wasn't.
 */
@Immutable
internal data class RangeShown(
    val range: ValueRange,
    val offered: ImmutableList<ValueRange>,
    val dates: FromToTimeRange,
    val graph: ValueGraph?,
    val finding: ValueFinding,
)

/**
 * What's shown for the range [picked]: all of it where that one is no longer offered. [yearly] is the return a year
 * since the account's start ([yearlyReturn]), and [currency] the amounts', which says what's too small to show.
 */
internal fun ValueHistory.shown(
    picked: ValueRange,
    yearly: Double?,
    currency: NivyCurrency?,
    startDayOfMonth: Int,
    converter: TimeConverter,
    provider: TimeProvider,
): RangeShown {
    val range = shownRange(picked, converter)
    val dates = datesOf(range, startDayOfMonth, converter, provider)
    val drawn = drawnOf(dates)
    return RangeShown(
        range = range,
        offered = offeredRanges(converter),
        dates = drawn?.let { FromToTimeRange(it.from, it.to) } ?: dates,
        graph = drawn?.let { graph(it.from, it.to, currency) },
        finding = finding(range, drawn, yearly, converter),
    )
}
