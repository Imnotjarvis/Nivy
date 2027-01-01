package com.nivy.balance.detail

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.spending.DayAmount
import com.nivy.wallet.domain.pure.spending.Runway
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * The Balance page's period in detail, amounts in the base currency: its balance a [step] at a
 * time, what's still to come, where the money went and how, and what's owned and owed now.
 */
@Immutable
data class MonthDetail(
    // From the period's first moment to its last, both of them there: what its figures count over.
    val range: ClosedTimeRange,
    val days: ImmutableList<LocalDate>,
    // A day, a month or a year, as long as the period is, as the account page's chart steps.
    val step: ChartStep,
    // Each point's first day: with day steps, the [days]. A point closes the day before the next
    // one, or on the period's last day.
    val points: ImmutableList<LocalDate>,
    // Today, when it's one of [days].
    val today: LocalDate?,
    // Each point's closing balance: as it was for the first [actualPoints], as planned after.
    val balances: ImmutableList<Double>,
    // The points begun by today, or all of them once the period is over.
    val actualPoints: Int,
    // How the balance moved since the month began, while it's the current month.
    val sinceStart: Double?,
    // The lowest balance planned ahead, when it's below today's.
    val lowest: DayAmount?,
    // What's planned from now to the period's last day, [plannedBy]: what's due, and what's paid but dated
    // later. Above zero when it brings the balance more than it takes out; nothing once the period is over.
    val plannedAmount: Double,
    val plannedBy: LocalDate,
    val freeToSpend: FreeToSpend?,
    // The current month with days left, and no salary set for the spending money left to come from.
    val needsSalary: Boolean = false,
    // Each budget, in the budgets' order, with what was spent of it in the month.
    val budgets: ImmutableList<BudgetMonth> = persistentListOf(),
    val comingUp: ImmutableList<Upcoming>,
    val moreComingUp: Int,
    // What was spent in each of the [points], none in those still to come.
    val spentByPoint: ImmutableList<Double>,
    // What each of those is, to hide it by.
    val spentKindByPoint: ImmutableList<AmountKind>,
    // The days ahead with an expense planned.
    val plannedDays: ImmutableSet<LocalDate>,
    val pace: Pace?,
    val habits: Habits?,
    val holdings: Holdings,
    val runway: Runway?,
    // What the rest of the month likely holds, while it's the current month.
    val outlook: MonthOutlook? = null,
    // What stands out in the month so far.
    val unusual: Unusual? = null,
    // What the period's paid transactions left out of the statistics would have counted as its income
    // and its spending, out of and into the accounts in the balance: no figure here counts them, but
    // the balances do.
    val leftOut: LeftOut = LeftOut(),
    // What that spending and that income are, to hide them by.
    val spendingLeftOutKind: AmountKind = AmountKind.Spending,
    val incomeLeftOutKind: AmountKind = AmountKind.Income,
    // What the income less what went out of it is, to hide the share saved by.
    val savedKind: AmountKind = AmountKind.Flow,
) {
    /** The point today is in, when it's one of [days]. */
    val todayPoint: Int? get() = today?.let { day -> points.indexOfLast { it <= day } }?.takeIf { it >= 0 }

    /**
     * What was spent a day on average so far, or, when the points are months or years, what that comes
     * to in one: none without spending so far.
     */
    val averageSpent: Double?
        get() = habits?.perDay?.times(
            when (step) {
                ChartStep.Day -> 1.0
                ChartStep.Month -> DaysInYear / MonthsInYear
                ChartStep.Year -> DaysInYear
            }
        )?.takeIf { it > 0 && actualPoints > 0 }

    /** What all that was spent is, to hide its average by: spending where nothing was. */
    val spentKind: AmountKind get() = habits?.spentKind ?: AmountKind.Spending

    /**
     * The point Spent each day marks: the one [picked], by its first day, or, without one, today's, or,
     * of a finished period, the one where the most was spent. None where nothing was spent.
     */
    fun markedPoint(picked: LocalDate?): Int? =
        points.indexOf(picked).takeIf { it in 0 until actualPoints }
            ?: todayPoint
            ?: spentByPoint.indices.maxByOrNull { spentByPoint[it] }?.takeIf { spentByPoint[it] > 0 }

    /** The last day of the point at [index]: the day before the next one, or the period's last. */
    fun closingDay(index: Int): LocalDate = points.getOrNull(index + 1)?.minusDays(1) ?: days.last()

    /** What Day by day reads at the point [index] while a finger holds it. */
    fun reading(index: Int): DayReading = DayReading(points[index], balances[index], planned = index >= actualPoints)

    /** What the balance at the point [index] is, to hide it by: today's is held now, any other at another time. */
    fun balanceKind(index: Int): AmountKind = if (index == todayPoint) AmountKind.Balance else AmountKind.Mixed
}

/** A point's [balance] as Day by day reads it: [planned] after today, where the planned line has it. */
@Immutable
data class DayReading(val point: LocalDate, val balance: Double, val planned: Boolean)

/**
 * What can still be spent each of the [daysLeft] days from the Budget tab's spending money: what's
 * left of the salary once the bills, the investments and what's set aside are taken out, less what
 * was [spent] by choice, and less what earlier months went [over] where Budgets carries it over.
 * [left] is below zero once more was spent than that.
 */
@Immutable
data class FreeToSpend(
    val perDay: Double,
    val daysLeft: Int,
    val spent: Double,
    val left: Double,
    val over: EarlierOver? = null,
)

/** The [amount] the months from [first] to [last] went over by, all of them together. */
@Immutable
data class EarlierOver(val amount: Double, val first: YearMonth, val last: YearMonth)

/** A budget in the month: its [limit], and what was [spent] of it, as Budgets counts it. */
@Immutable
data class BudgetMonth(val name: String, val limit: Double, val spent: Double)

/** A planned payment still to come: income above zero, an expense below. */
@Immutable
data class Upcoming(
    val day: LocalDate,
    val title: String?,
    val category: Category?,
    val account: Account?,
    val type: TransactionType,
    val amount: Double,
)

/**
 * What was spent by each day so far, and by each day of the month before, added up; the day of the
 * month before that it's compared to: as far into it as today, or its last once this month is finished.
 * None when a shorter month before has no such day and a forecast says where the spending is heading.
 */
@Immutable
data class Pace(
    val current: ImmutableList<Double>,
    val previous: ImmutableList<Double>,
    val previousMonth: Month,
    val comparedTo: LocalDate?,
    // What the two are set against each other, to hide it by.
    val kind: AmountKind = AmountKind.Spending,
)

/** How the money went, from the month's purchases so far. */
@Immutable
data class Habits(
    // Every purchase's, bills and subscriptions included.
    val spent: Double,
    // The purchases made by choice's, which the habit tiles' shares are of.
    val chosenSpent: Double,
    // The days so far from the first paid transaction's, which the averages a day and the no-spend
    // days count over.
    val trackedDays: Int,
    // Of what came in, the share not spent; null when nothing came in.
    val savedShare: Double?,
    val purchases: Int,
    // Of the purchases made by choice: none without any.
    val median: Double?,
    val average: Double?,
    // What was spent on each weekday, Monday first.
    val byWeekday: ImmutableList<Double>,
    val busiest: DayOfWeek?,
    // A weekend day's spending over a weekday's, on average; null without both.
    val weekendRatio: Double?,
    val noSpendDays: Int,
    val small: Small,
    val topPlace: Place?,
    val topAccount: AccountUse?,
    // The shares of the morning, afternoon, evening and night, of the purchases with a time.
    val timeOfDay: ImmutableList<Double>?,
    val sizes: ImmutableList<SizeBand>,
    val fixed: Portion,
    val flexible: Portion,
    val categories: ImmutableList<CategoryChange>,
    // What [spent] and [chosenSpent] are, to hide them by.
    val spentKind: AmountKind,
    val chosenKind: AmountKind,
) {
    val perDay: Double get() = if (trackedDays > 0) spent / trackedDays else 0.0
}

/** The purchases [under] an amount: how many. */
@Immutable
data class Small(val count: Int, val under: Double)

/** A place, by a purchase's title: how often, and how much in all. */
@Immutable
data class Place(val name: String, val visits: Int, val total: Double)

@Immutable
data class AccountUse(val account: Account?, val payments: Int)

/** Purchases from [from] up to [to] (none: no limit): how many, and their share of the spending. */
@Immutable
data class SizeBand(val from: Double, val to: Double?, val count: Int, val share: Double)

@Immutable
data class Portion(val amount: Double, val count: Int)

/**
 * A category's spending so far, with its [kind], to hide it by, and its change from what's compared of the
 * month before; null if new.
 */
@Immutable
data class CategoryChange(val category: Category?, val amount: Double, val change: Double?, val kind: AmountKind)

/** The accounts in the balance, as now: what's owned, what's owed, and the balance. */
@Immutable
data class Holdings(
    val assets: ImmutableList<Holding>,
    val debts: ImmutableList<Holding>,
    val balance: Double,
)

@Immutable
data class Holding(val account: Account, val amount: Double)

private const val DaysInYear = 365.25
private const val MonthsInYear = 12
