package com.nivy.balance.detail

import com.nivy.data.model.Category
import com.nivy.domain.usecase.split.Carried
import com.nivy.wallet.domain.pure.spending.DayParts
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.Weekend
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.fixed
import com.nivy.wallet.domain.pure.spending.median
import com.nivy.wallet.domain.pure.spending.noSpendDays
import com.nivy.wallet.domain.pure.spending.totalKind
import com.nivy.wallet.domain.pure.spending.trackedSince
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.domain.pure.util.SmallPurchaseEdgeIndex
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

// At most this many categories are listed.
private const val ListedCategories = 6

/**
 * How the money went, from the month's [spends] over its [elapsed] days, or null without any.
 * The habit tiles count the purchases made by choice, as Trends does; what was spent, the fixed part
 * and the categories count every purchase. The averages over the days, and the days without spending,
 * count those from [trackedSince], the first paid transaction's day. [outgoing] is all that went out,
 * purchases or not, and [income] all that came in; [plannedFixed], the bills and subscriptions still
 * due, and those paid that a card is still to charge, count as fixed as those already paid do.
 * [previous] is what each category took in what's compared of the month before.
 */
internal fun habits(
    spends: List<Flow>,
    elapsed: List<LocalDate>,
    trackedSince: LocalDate?,
    income: Double,
    outgoing: Double,
    plannedFixed: List<Double>,
    previous: Map<Category?, Double>,
    edges: List<Double>,
): Habits? {
    val spent = spends.sumOf { it.amount }
    // Nothing spent tells no habits: every share of it would be 0 over 0.
    if (spent <= 0 || elapsed.isEmpty()) return null
    val chosen = spends.chosen()
    val chosenSpent = chosen.sumOf { it.amount }
    val byWeekday = DayOfWeek.entries.map { weekday ->
        chosen.filter { it.made.dayOfWeek == weekday }.sumOf { it.amount }
    }
    val small = chosen.filter { it.amount < edges[SmallPurchaseEdgeIndex] }
    val fixed = spends.fixed()
    val tracked = elapsed.trackedSince(trackedSince)
    return Habits(
        spent = spent,
        chosenSpent = chosenSpent,
        trackedDays = tracked.size,
        savedShare = if (income > 0) (income - outgoing) / income else null,
        purchases = chosen.size,
        median = median(chosen.map { it.amount }),
        average = if (chosen.isEmpty()) null else chosenSpent / chosen.size,
        byWeekday = byWeekday.toImmutableList(),
        busiest = if (chosenSpent > 0) DayOfWeek.entries[byWeekday.indexOf(byWeekday.max())] else null,
        weekendRatio = weekendRatio(chosen, tracked),
        noSpendDays = noSpendDays(tracked, chosen),
        small = Small(count = small.size, under = edges[SmallPurchaseEdgeIndex]),
        topPlace = places(chosen).firstOrNull(),
        topAccount = chosen.groupBy { it.account }
            .maxByOrNull { it.value.size }
            ?.let { AccountUse(it.key, it.value.size) },
        timeOfDay = timeOfDay(chosen),
        sizes = sizeBands(chosen, chosenSpent, edges).toImmutableList(),
        fixed = Portion(fixed.sumOf { it.amount } + plannedFixed.sum(), fixed.size + plannedFixed.size),
        flexible = Portion(chosenSpent, chosen.size),
        categories = categoryChanges(spends, previous).toImmutableList(),
        spentKind = spends.totalKind(AmountKind.Spending),
        chosenKind = chosen.totalKind(AmountKind.Spending),
    )
}

// A weekend day's spending over a weekday's, each on average over the [days] of its kind.
private fun weekendRatio(spends: List<Flow>, days: List<LocalDate>): Double? {
    val weekendDays = days.count { it.dayOfWeek in Weekend }
    val weekdays = days.size - weekendDays
    if (weekendDays == 0 || weekdays == 0) return null
    val weekend = spends.filter { it.made.dayOfWeek in Weekend }.sumOf { it.amount } / weekendDays
    val weekday = spends.filter { it.made.dayOfWeek !in Weekend }.sumOf { it.amount } / weekdays
    return if (weekday > 0) weekend / weekday else null
}

// Purchases made at midnight sharp have no time of their own, as imported ones often don't: they
// stay out, and without any timed purchase there's no time of day to tell.
private fun timeOfDay(spends: List<Flow>): ImmutableList<Double>? {
    val timed = spends.filter { it.timed }
    val total = timed.sumOf { it.amount }
    if (total <= 0) return null
    return DayParts.map { hours -> timed.filter { it.made.hour in hours }.sumOf { it.amount } / total }
        .toImmutableList()
}

private fun sizeBands(spends: List<Flow>, spent: Double, edges: List<Double>): List<SizeBand> {
    val bounds = listOf(0.0) + edges
    return bounds.mapIndexed { index, from ->
        val to = edges.getOrNull(index)
        val inBand = spends.filter { it.amount >= from && (to == null || it.amount < to) }
        val share = if (spent > 0) inBand.sumOf { it.amount } / spent else 0.0
        SizeBand(from = from, to = to, count = inBand.size, share = share)
    }
}

/**
 * The [sizes]' shares of the spending as their bars write them: tenths of a percent, rounded
 * together so they come to 100.0%.
 */
internal fun sizeTenths(sizes: List<SizeBand>): List<Int> = tenthsOfWhole(sizes.map { it.share })

/**
 * What the purchases under [under] make of the spending as it's written: their bars' tenths
 * together, so the line under the bars says what those above it add up to.
 */
internal fun smallTenths(sizes: List<SizeBand>, under: Double): Int =
    sizeTenths(sizes).filterIndexed { index, _ -> sizes[index].to?.let { it <= under } == true }.sum()

// The month's categories, the largest first, each with its change from the month before.
private fun categoryChanges(spends: List<Flow>, previous: Map<Category?, Double>): List<CategoryChange> =
    spends.groupBy { it.category }
        .map { (category, inCategory) ->
            val amount = inCategory.sumOf { it.amount }
            val before = previous[category]
            val change = if (before != null && before > 0) (amount - before) / before else null
            CategoryChange(category, amount, change, inCategory.totalKind(AmountKind.Spending))
        }
        .sortedByDescending { it.amount }
        .take(ListedCategories)

// The places gone back to, by the purchases' titles, whatever their case: the most visited first.
private fun places(spends: List<Flow>): List<Place> =
    spends.filter { !it.title.isNullOrBlank() }
        .groupBy { it.title.orEmpty().trim().lowercase() }
        .values
        .filter { it.size > 1 }
        .map { visits ->
            val name = visits.groupBy { it.title.orEmpty().trim() }.maxBy { it.value.size }.key
            Place(name = name, visits = visits.size, total = visits.sumOf { it.amount })
        }
        .sortedWith(compareByDescending<Place> { it.visits }.thenByDescending { it.total })

/**
 * What's left of the month's spending money for each day still to come, as Budgets and Home say it:
 * with what earlier months [carried] over, which takes from it once they went over. Only while the
 * month runs, with a salary set to split, and null from its last day on.
 */
internal fun MonthSplit.freeToSpend(carried: Carried?): FreeToSpend? {
    if (!current || salary <= 0) return null
    val before = carried?.amount ?: 0.0
    val perDay = leftADayWith(before) ?: return null
    return FreeToSpend(
        perDay = perDay,
        daysLeft = daysLeft,
        spent = spent,
        left = leftWith(before),
        over = carried?.takeIf { it.amount < 0 }?.let {
            EarlierOver(amount = -it.amount, first = it.first, last = YearMonth.from(firstDay).minusMonths(1))
        },
    )
}
