package com.nivy.simulator

import androidx.compose.runtime.Immutable
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.wallet.domain.pure.simulator.UnderFloor
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.domain.pure.simulator.timesBy
import com.nivy.wallet.domain.pure.simulator.underFloor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.YearMonth

/**
 * An expense the panel "How much it can cost" can explore: [item], what it does in the base
 * currency, [whatIf], and the [range] it's judged over.
 */
@Immutable
data class RoomItem(val item: SimulationItem, val whatIf: WhatIf, val range: SimulatorRange)

/**
 * What the panel "How much it can cost" shows: the expenses it can explore, [items], the one
 * [explored], and [under], how many of its range's runs go under the [floor] at each of its values.
 */
@Immutable
data class ItemRoom(
    val items: ImmutableList<RoomItem>,
    val explored: RoomItem,
    val under: UnderFloor,
    val floor: Double,
)

/**
 * The range [whatIf] is judged over with [chosen] picked: [chosen] for a one-off or a repeating
 * amount; for a loan, [chosen] when it holds the loan's last payment, and its final payment, counted
 * from the months' [first], else the shortest longer range that does, else five years. Never shorter
 * than the range chosen, and over a year a loan of five would count twelve payments.
 */
internal fun judgedRange(whatIf: WhatIf, chosen: SimulatorRange, first: YearMonth): SimulatorRange {
    if (whatIf !is WhatIf.Financed) return chosen
    val financing = whatIf.financing
    val last = whatIf.start.plusMonths(financing.payments + if (financing.finalPayment > 0) 1L else 0L)
    return SimulatorRange.entries.filter { it >= chosen }
        .firstOrNull { !first.plusMonths(it.months - 1L).isBefore(last) }
        ?: SimulatorRange.FiveYears
}

/**
 * The expenses of [items] switched on that the panel can explore with [range] chosen, on the months
 * [ahead]: those whose value moves a month's end within the range each is judged over.
 */
internal fun roomItems(items: List<PlanItem>, ahead: MonthsAhead, range: SimulatorRange): List<RoomItem> =
    items.mapNotNull { plan ->
        plan.whatIf?.let { whatIf ->
            RoomItem(plan.item, whatIf, judgedRange(whatIf, range, ahead.first))
                .takeIf { timesBy(whatIf, ahead.monthsOver(it.range)) != null }
        }
    }

/** Of [items], the one [chosen], else the one that costs the most within its range on the months [ahead]. */
internal fun exploredItem(items: List<RoomItem>, chosen: SimulationItemId?, ahead: MonthsAhead): RoomItem? =
    items.find { it.item.id == chosen }
        ?: items.maxByOrNull { item -> ahead.monthsOver(item.range).sumOf { item.whatIf.spentIn(it) } }

/**
 * The panel's figures with [range] chosen: of the [items] it can explore on the months [ahead], the
 * one [chosen] or else the costliest, at the [floor], on the runs of its range's projection, as
 * [projectionOf] has it. Null with nothing to explore.
 */
internal fun itemRoom(
    items: List<PlanItem>,
    ahead: MonthsAhead,
    range: SimulatorRange,
    chosen: SimulationItemId?,
    floor: Double,
    projectionOf: (SimulatorRange) -> Projection?,
): ItemRoom? {
    val explorable = roomItems(items, ahead, range)
    val explored = exploredItem(explorable, chosen, ahead)
    val projection = explored?.let { projectionOf(it.range) }
    val runs = projection?.savings?.runs
    val under = if (explored != null && projection != null && runs != null) {
        underFloor(explored.whatIf, projection.months.map { it.month }, runs.ends, floor)
    } else {
        null
    }
    return if (explored != null && under != null) {
        ItemRoom(explorable.toImmutableList(), explored, under, floor)
    } else {
        null
    }
}

// The months of [range] from the first ahead.
private fun MonthsAhead.monthsOver(range: SimulatorRange): List<YearMonth> =
    months.orEmpty().take(range.months).map { it.month }
