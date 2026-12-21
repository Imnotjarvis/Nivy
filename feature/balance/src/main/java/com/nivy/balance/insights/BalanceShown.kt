package com.nivy.balance.insights

import androidx.compose.runtime.Immutable
import com.nivy.balance.detail.LikelyLowest
import com.nivy.balance.detail.MonthDetail
import com.nivy.base.kotlinxserilzation.KSerializerLocalDate
import com.nivy.wallet.domain.pure.forecast.Band
import kotlinx.serialization.Serializable
import java.time.LocalDate

// What each panel Balance lends an answer shows, one month's: all it draws, as the answer keeps it, taken
// from the page's own detail of the month.

/**
 * A month's balance day by day, from its [firstDay] on: the [balances] as they were to [today], or to
 * the end of a finished month, and after it as planned payments will take them. The [forecast] has the
 * balance as likely, today's first, and [likelyLowest] where it's heading or how low it goes. Without
 * it, [lowest] is the lowest ahead as planned, or, with nothing lower than today's ahead, the lowest
 * there has been: a finished month's lowest.
 */
@Serializable
@Immutable
internal data class MonthBalanceShown(
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val firstDay: LocalDate,
    val balances: List<Double>,
    @Serializable(with = KSerializerLocalDate::class) val today: LocalDate? = null,
    val forecast: List<Band>? = null,
    val likelyLowest: LikelyLowest? = null,
    val lowest: LowestPoint? = null,
)

/** The lowest balance, an [amount], and the first [day] it closed at. */
@Serializable
@Immutable
internal data class LowestPoint(
    @Serializable(with = KSerializerLocalDate::class) val day: LocalDate,
    val amount: Double,
)

/**
 * What was [spent] each day of a month, from its [firstDay] on: to [today], or to the end of a finished
 * month, nothing after it but the days an expense is [planned] on, by their places in [spent]. With the
 * [average] a day, and how much spending is [leftOut] of the statistics.
 */
@Serializable
@Immutable
internal data class DailyBarsShown(
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val firstDay: LocalDate,
    val spent: List<Double>,
    val average: Double,
    @Serializable(with = KSerializerLocalDate::class) val today: LocalDate? = null,
    val planned: List<Int> = emptyList(),
    val leftOut: Double = 0.0,
)

/**
 * What a month's spending came to by each day, from its [firstDay] to today or to its end, [current],
 * over the whole month before's, [previous]. It's set against what had been spent by [comparedTo], a day
 * of the month before; null when that has none to compare. The [forecast] has what the spending likely
 * comes to by each day from today to the month's last.
 */
@Serializable
@Immutable
internal data class PaceShown(
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val firstDay: LocalDate,
    val current: List<Double>,
    val previous: List<Double>,
    @Serializable(with = KSerializerLocalDate::class) val comparedTo: LocalDate? = null,
    val forecast: List<Band>? = null,
)

/**
 * The balance day by day of the month [detail] is of, the first paid transaction's day being
 * [trackedSince]; null when there's none on any day so far, as with no account in the balance.
 */
internal fun monthBalanceShown(detail: MonthDetail, currency: String, trackedSince: LocalDate): MonthBalanceShown? {
    if (detail.balances.take(detail.actualPoints).all { it == 0.0 }) return null
    val likelyLowest = detail.outlook?.lowest
    return MonthBalanceShown(
        currency = currency,
        firstDay = detail.days.first(),
        balances = detail.balances,
        today = detail.today,
        forecast = detail.outlook?.balances,
        likelyLowest = likelyLowest,
        lowest = if (likelyLowest == null) {
            detail.lowest?.let { LowestPoint(it.day, it.amount) } ?: lowestSoFar(detail, trackedSince)
        } else {
            null
        },
    )
}

// The lowest balance the month has closed a day at so far, on the first day it did: of the days
// [trackedSince] has, as those before it are at zero only for having nothing written down.
private fun lowestSoFar(detail: MonthDetail, trackedSince: LocalDate): LowestPoint? =
    detail.days.zip(detail.balances) { day, balance -> LowestPoint(day, balance) }
        .take(detail.actualPoints)
        .filter { it.day >= trackedSince }
        .minByOrNull { it.amount }

/** What was spent each day of the month [detail] is of; null when nothing was. */
internal fun dailyBarsShown(detail: MonthDetail, currency: String): DailyBarsShown? =
    detail.averageSpent?.let { average ->
        DailyBarsShown(
            currency = currency,
            firstDay = detail.days.first(),
            spent = detail.spentByPoint,
            average = average,
            today = detail.today,
            planned = detail.days.indices.filter { detail.days[it] in detail.plannedDays },
            leftOut = detail.leftOut.spending,
        )
    }

/**
 * The spending of the month [detail] is of against the month before's: by the same day while it runs,
 * as the page has it, and by its last day once it's finished, however many days each has. A month on
 * its last day, with no such day in a shorter month before it and no forecast left, is set against the
 * whole of it too. Null without spending in both, as in the first month tracked.
 */
internal fun paceShown(detail: MonthDetail, currency: String): PaceShown? {
    val pace = detail.pace?.takeIf { it.current.last() > 0 && (it.previous.lastOrNull() ?: 0.0) > 0 } ?: return null
    val firstDay = detail.days.first()
    val lastBefore = firstDay.minusDays(1)
    val forecast = detail.outlook?.spending
    return PaceShown(
        currency = currency,
        firstDay = firstDay,
        current = pace.current,
        previous = pace.previous,
        comparedTo = if (detail.today == null) {
            lastBefore
        } else {
            pace.comparedTo ?: lastBefore.takeIf { forecast == null }
        },
        forecast = forecast,
    )
}
