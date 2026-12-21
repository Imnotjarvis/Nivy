package com.nivy.budgets.buckets

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerLocalDate
import com.nivy.budgets.range.EarlierSalary
import com.nivy.data.model.primitive.ColorInt
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.LeftOutLine
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.component.tenthsOfWhole
import kotlinx.collections.immutable.ImmutableList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// What the Budget tab's buckets show of a month's split, worked out apart from how it's drawn.

/** What the legend of "Spending money left" says of the month's days: none outside the current month. */
internal sealed interface DaysLegend {
    data class Left(val days: Int) : DaysLegend
    data object LastDay : DaysLegend
}

internal fun daysLegend(split: MonthSplit): DaysLegend? = if (split.current) daysLegend(split.daysLeft) else null

/** The current month's legend, with [daysLeft] still to come after today. */
internal fun daysLegend(daysLeft: Int): DaysLegend =
    if (daysLeft > 0) DaysLegend.Left(daysLeft) else DaysLegend.LastDay

/**
 * Whether the month has no income: its salary is what comes in, and nothing has, nor is planned.
 * Without it, there's no spending money to tell of.
 */
internal fun noIncome(split: MonthSplit): Boolean = split.fromIncome && split.salary <= 0

/** Whether the month waits for its income: none has come in, and it's running or still to come. */
internal fun awaitsIncome(split: MonthSplit): Boolean = noIncome(split) && (split.current || split.elapsed == 0)

/** Whether the chart of what's left shows: there's spending money, and days to draw. */
internal fun showsChart(split: MonthSplit): Boolean = split.free > 0 && split.elapsed > 0

/** The spending money left before the first day, all of it, then after each day so far. */
internal fun leftAfterEachDay(split: MonthSplit): List<Double> =
    split.spentByDay.runningFold(split.free) { left, spent -> left - spent }

/**
 * The line's lighter continuation past today, while something is charged later: what's left today,
 * then once each day's charges come, to the last day with one. Empty when nothing is.
 */
internal fun leftAsChargesCome(split: MonthSplit): List<Double> {
    val last = split.chargedLaterByDay.indexOfLast { it > 0 }
    if (last < 0) return emptyList()
    return split.chargedLaterByDay.take(last + 1).runningFold(leftAfterEachDay(split).last()) { left, charged ->
        left - charged
    }
}

/** What Spending money left reads on its [day], held: the spending money left after it. */
internal data class LeftReading(val day: LocalDate, val left: Double)

internal fun leftReading(split: MonthSplit, day: Int): LeftReading =
    LeftReading(split.firstDay.plusDays(day - 1L), leftAfterEachDay(split)[day])

/** What's charged in a month that hasn't started, said under its headline: null when nothing is. */
internal fun chargedBeforeItStarts(split: MonthSplit): Double? =
    split.chargedLater.takeIf { split.elapsed == 0 && it > 0 }

/** What the chart's lighter line takes off, said under the chart: null without one. */
internal fun chargedLaterOnChart(split: MonthSplit): Double? =
    split.chargedLater.takeIf { showsChart(split) && it > 0 }

/**
 * The chart's scale: from [low] at its bottom, 0 unless a line goes below it, to [high] at its
 * top, all that's free, where the line and the even pace start.
 */
@Serializable
@Immutable
internal data class ChartScale(val low: Double, val high: Double)

internal fun chartScale(split: MonthSplit): ChartScale =
    ChartScale(low = minOf(0.0, (leftAfterEachDay(split) + leftAsChargesCome(split)).min()), high = split.free)

/** Where [day] ends across the chart, from 0 at the month's start to 1 at its end. */
internal fun dayEnd(split: MonthSplit, day: Int): Float = dayEnd(split.days, day)

/** Where [day] ends across the chart of a month of [days]. */
internal fun dayEnd(days: Int, day: Int): Float = day.toFloat() / days

/**
 * What the chart of what's left draws, of a month of [days] from its [firstDay] on: the spending money
 * [left] before the first day, then after each day so far; the line past today, [later], while
 * something is charged later; and the [scale] of both. In the [current] month, the last day so far is
 * today, which it marks.
 */
@Serializable
@Immutable
internal data class LeftByDay(
    @Serializable(with = KSerializerLocalDate::class) val firstDay: LocalDate,
    val days: Int,
    val left: List<Double>,
    val scale: ChartScale,
    val later: List<Double> = emptyList(),
    val current: Boolean = true,
) {
    init {
        require(days > 0 && left.isNotEmpty()) { "The chart starts with all that's free, over the month's days" }
    }

    /** The days so far, today among them. */
    val elapsed: Int get() = left.lastIndex

    /** The last of the days so far. */
    val lastSoFar: LocalDate get() = firstDay.plusDays(elapsed - 1L)
}

/** What the chart draws of the month [split] splits. */
internal fun leftByDay(split: MonthSplit): LeftByDay = LeftByDay(
    firstDay = split.firstDay,
    days = split.days,
    left = leftAfterEachDay(split),
    scale = chartScale(split),
    later = leftAsChargesCome(split),
    current = split.current,
)

/**
 * The note under the chart, the month's finding: while it runs, what pace it spends at, or what of
 * the set aside it uses; once it's [finished], what it didn't spend, or how far it went over, as a
 * range's months say it.
 */
@Serializable
@Immutable
internal sealed interface PaceNote {
    @Serializable
    @SerialName("fromSetAside")
    data class FromSetAside(val amount: Double) : PaceNote

    @Serializable
    @SerialName("ahead")
    data class Ahead(val amount: Double) : PaceNote

    @Serializable
    @SerialName("behind")
    data class Behind(val amount: Double) : PaceNote

    @Serializable
    @SerialName("notSpent")
    data class NotSpent(val amount: Double) : PaceNote

    @Serializable
    @SerialName("over")
    data class Over(val amount: Double) : PaceNote
}

internal fun paceNote(split: MonthSplit): PaceNote = when {
    finished(split) && split.left < 0 -> PaceNote.Over(-split.left)
    finished(split) -> PaceNote.NotSpent(split.left)
    split.left < 0 && split.setAside > 0 -> PaceNote.FromSetAside(minOf(-split.left, split.setAside))
    split.aheadOfEvenPace >= 0 -> PaceNote.Ahead(split.aheadOfEvenPace)
    else -> PaceNote.Behind(-split.aheadOfEvenPace)
}

/** Whether the month is finished: all its days are gone, and today isn't one of them. */
internal fun finished(split: MonthSplit): Boolean = !split.current && split.elapsed > 0 && split.daysLeft == 0

/**
 * The tiles' figures. While days are left, [ongoing], what's left for each of the [perDayDays] to
 * come, [perDay]; after, what was spent a day over the days gone. What was [spent], and its
 * [spentShare] of what was free (null when nothing was). What was spent a day on average,
 * [spentADay], over the [daysGone], today with them. What was [putAway]. How the month keeps to an
 * even pace is the panel's finding, under its chart, so no tile says it.
 */
internal data class TileFigures(
    val ongoing: Boolean,
    val perDay: Double,
    val perDayDays: Int,
    val spent: Double,
    val spentShare: Double?,
    val spentADay: Double,
    val daysGone: Int,
    val putAway: Double,
)

/** The tiles, once the month has started, and has its salary. */
internal fun tileFigures(split: MonthSplit): TileFigures? {
    if (split.elapsed == 0 || noIncome(split)) return null
    val leftADay = split.leftADay
    return TileFigures(
        ongoing = leftADay != null,
        perDay = leftADay ?: (split.spent / split.elapsed),
        perDayDays = if (leftADay != null) split.daysLeft else split.elapsed,
        spent = split.spent,
        spentShare = if (split.free > 0) split.spent / split.free else null,
        spentADay = split.spent / split.elapsed,
        daysGone = split.elapsed,
        putAway = split.putAway,
    )
}

/** [share], from 0 to 1, in tenths of a percent, as a share on its own is written: 0.2962 is 296, 29.6%. */
internal fun shareTenths(share: Double): Int = (share * Thousand).roundToInt()

/**
 * What's left a day while no tile says it, as the finding of the spending money left: before the
 * month starts. Null once the "Left a day" tile shows it, and on the month's last day and after.
 */
internal fun leftADayUnderLeft(split: MonthSplit): Double? = split.leftADay?.takeIf { tileFigures(split) == null }

/** The buckets, in the order they come out of the salary. */
internal enum class Bucket { Bills, Investments, SetAside, SpendingMoney }

/**
 * A bucket's step of the split, a row under the split's bar: its [amount] and [share] of the salary.
 * Without a salary, as one taken from the month's income before any comes in, there's no share.
 * [tenths] is the share as it's written, in tenths of a percent: the four steps' add up to a
 * thousand, 100.0%.
 */
internal data class SplitStep(
    val bucket: Bucket,
    val amount: Double,
    val share: Double?,
    val tenths: Int? = null,
)

/** The four steps of a split, in the order the buckets come out of the salary. */
internal fun splitSteps(split: MonthSplit): List<SplitStep> {
    val amounts = listOf(
        Bucket.Bills to split.bills.total,
        Bucket.Investments to split.investments.total,
        Bucket.SetAside to split.setAside,
        Bucket.SpendingMoney to split.free,
    )
    val salary = split.salary.takeIf { it > 0 }
    // The four are all of the salary: spending money below zero, when the others take more, too.
    val tenths = salary?.let { tenthsOfWhole(amounts.map { (_, amount) -> amount / it }) }
    return amounts.mapIndexed { index, (bucket, amount) ->
        SplitStep(
            bucket = bucket,
            amount = amount,
            share = salary?.let { amount / it },
            tenths = tenths?.get(index),
        )
    }
}

/** What the salary's split shows of a month. */
internal sealed interface SplitShown {
    /** The month's own split. */
    data object Own : SplitShown

    /**
     * Before the month's income comes in, its [split] as planned [from] an earlier month's salary, so
     * that no step is over or below zero only because the salary isn't in yet.
     */
    data class Planned(val split: MonthSplit, val from: EarlierSalary) : SplitShown

    /** Before the month's income comes in, with no earlier salary to plan from: a note in its place. */
    data object Folded : SplitShown

    /** A finished month that had no income, as its headline says: what went out of it. */
    data object NoIncome : SplitShown
}

/**
 * What the salary's split shows of the month [split] splits. While it waits for its income, its split
 * with the [earlier] salary, what's set aside the [setAsideShare] of it when it's set as one; without
 * one, a note. A finished month that had no income, what went out of it. Otherwise, its own split.
 */
internal fun splitShown(split: MonthSplit, earlier: EarlierSalary?, setAsideShare: Double?): SplitShown = when {
    !noIncome(split) -> SplitShown.Own
    !awaitsIncome(split) -> SplitShown.NoIncome
    earlier == null || earlier.amount <= 0 -> SplitShown.Folded
    else -> SplitShown.Planned(
        split = split.copy(
            salary = earlier.amount,
            setAside = setAsideShare?.let { it * earlier.amount } ?: split.setAside,
        ),
        from = earlier,
    )
}

/**
 * What went out of a finished month that had no income, bucket by bucket, in the split's order: its
 * bills, what was invested and set aside, and what was spent.
 */
internal fun wentOut(split: MonthSplit): List<Pair<Bucket, Double>> = listOf(
    Bucket.Bills to split.bills.total,
    Bucket.Investments to split.investments.total,
    Bucket.SetAside to split.setAside,
    Bucket.SpendingMoney to split.spent,
)

/** What the bills' step says of them. */
internal sealed interface BillsNote {
    data class StillDue(val amount: Double) : BillsNote
    data object AllPaid : BillsNote
    data object NoPlanned : BillsNote
}

internal fun billsNote(split: MonthSplit): BillsNote = when {
    split.bills.stillDue > 0 -> BillsNote.StillDue(split.bills.stillDue)
    split.bills.paid > 0 -> BillsNote.AllPaid
    else -> BillsNote.NoPlanned
}

/** What the investments' step says of them. */
internal sealed interface InvestmentsNote {
    data class StillToMove(val amount: Double) : InvestmentsNote
    data class MovedTo(val account: String) : InvestmentsNote
    data class MovedToMany(val accounts: Int) : InvestmentsNote
    data object NothingMoved : InvestmentsNote
}

internal fun investmentsNote(split: MonthSplit): InvestmentsNote {
    val investments = split.investments
    return when {
        investments.planned > 0 -> InvestmentsNote.StillToMove(investments.planned)
        // As much came back out as went in: the accounts are still named, but nothing stayed.
        investments.moved <= 0 -> InvestmentsNote.NothingMoved
        investments.accounts.size == 1 -> InvestmentsNote.MovedTo(investments.accounts.single())
        else -> InvestmentsNote.MovedToMany(investments.accounts.size)
    }
}

/** Whether "From spending money" has anything to title: "Where it went", or the [budgets] that follow. */
internal fun showsSpendingSection(split: MonthSplit, budgets: Boolean): Boolean = showsWhereItWent(split) || budgets

/** Whether "Where it went" shows: something was spent by choice, or left out of the statistics to say so. */
internal fun showsWhereItWent(split: MonthSplit): Boolean =
    split.spent > 0 || whereItWentLeftOut(split.leftOut).isNotEmpty()

/** What "Where it went" says it leaves out: the spending by choice left out of the statistics. */
internal fun whereItWentLeftOut(leftOut: LeftOut): ImmutableList<LeftOutLine> = leftOut.lines(spending = true)

/**
 * What the salary's split says it leaves out: the income left out of the statistics, while the
 * salary is taken [fromIncome], the bills, and what was moved to investments and taken out of them.
 */
internal fun salaryLeftOut(leftOut: LeftOut, fromIncome: Boolean): ImmutableList<LeftOutLine> =
    leftOut.lines(income = fromIncome, bills = true, invested = true, withdrawn = true)

/**
 * A row of "Where it went": a category's [name], null for none, and its [color]; or the [rest] of
 * them. Over a range, what it comes to [aMonth] too. [tenths] is its [share] of what was spent as
 * it's written, in tenths of a percent: the rows' add up to a thousand, 100.0%.
 */
internal data class SpendRow(
    val name: String?,
    val amount: Double,
    val share: Double,
    val rest: Boolean = false,
    val color: ColorInt? = null,
    val aMonth: Double? = null,
    val tenths: Int = 0,
)

/** The rows with their shares as they're written: all of what was spent between them. */
internal fun List<SpendRow>.withTenths(): List<SpendRow> {
    val tenths = tenthsOfWhole(map { it.share })
    return mapIndexed { index, row -> row.copy(tenths = tenths[index]) }
}

/** The biggest categories of what was spent, then the rest of them in one row; shares of all that was spent. */
internal fun whereItWent(split: MonthSplit): List<SpendRow> {
    val spent = split.spent
    val rows = split.whereItWent.take(BiggestCategories).map {
        SpendRow(it.name, it.amount, it.amount / spent, color = it.color)
    }
    val rest = split.whereItWent.drop(BiggestCategories).sumOf { it.amount }
    val all = if (split.whereItWent.size > BiggestCategories) {
        rows + SpendRow(name = null, amount = rest, share = rest / spent, rest = true)
    } else {
        rows
    }
    return all.withTenths()
}

/**
 * The salary's split in one bar: each bucket's [parts], in order, out of the [whole], the salary or
 * all the parts when they take more, and where the salary ends on it, [salaryEnd], from 0 to 1.
 */
internal data class BarParts(val parts: Map<Bucket, Double>, val whole: Double, val salaryEnd: Double)

/**
 * The bar of a [salary] less its [bills], [investments] and what's [setAside]: the spending money is
 * what they leave of it, nothing once they take more.
 */
internal fun barParts(salary: Double, bills: Double, investments: Double, setAside: Double): BarParts {
    val parts = linkedMapOf(
        Bucket.Bills to bills,
        Bucket.Investments to investments,
        Bucket.SetAside to setAside,
        Bucket.SpendingMoney to (salary - bills - investments - setAside).coerceAtLeast(0.0),
    )
    val whole = maxOf(salary, parts.values.sum())
    return BarParts(parts, whole, salaryEnd = if (whole > 0) salary / whole else 1.0)
}

/** The bar over the month page's Salary split: the month [split] splits, as its rows list it. */
internal fun splitBarParts(split: MonthSplit): BarParts =
    barParts(split.salary, split.bills.total, split.investments.total, split.setAside)

/**
 * The sheet's bar of the salary as the draft splits it: each bucket's [parts], in order, out of
 * the [whole], the salary or all the parts when they take more. [savedEnd] is where the saved set
 * aside ends on it, from 0 to 1, and [salaryEnd] where the salary does. What the spending money
 * left comes to [aDay] over the [daysLeft], none from the month's last day; and while the draft
 * changes it, what it [wasADay]. On the running month's last day, what's [leftToday] instead, and
 * what [wasLeftToday] while the draft changes it. Once more is spent than the spending money
 * leaves, how far [belowZero] it goes, and whether that's the draft's, [edited], rather than as saved.
 */
internal data class SplitBarFigures(
    val parts: Map<Bucket, Double>,
    val whole: Double,
    val savedEnd: Double,
    val aDay: Double?,
    val wasADay: Double?,
    val daysLeft: Int,
    val salaryEnd: Double = 1.0,
    val belowZero: Double? = null,
    val edited: Boolean = false,
    val leftToday: Double? = null,
    val wasLeftToday: Double? = null,
)

/**
 * The bar, once the draft has a salary. What's left a day is the split's own, with the draft's
 * salary and set aside: what was spent, and what a card charges later, come off it once.
 */
internal fun splitBar(split: MonthSplit, draft: BucketsDraft): SplitBarFigures? {
    if (draft.monthSalary <= 0) return null
    val bills = split.bills.total
    val investments = split.investments.total
    val bar = barParts(draft.monthSalary, bills, investments, draft.setAside)
    val drafted = split.copy(salary = draft.monthSalary, setAside = draft.setAside)
    val aDay = drafted.leftADay
    val was = split.leftADay
    val lastDay = split.current && split.daysLeft == 0
    val leftToday = drafted.left.takeIf { lastDay }
    return SplitBarFigures(
        parts = bar.parts,
        whole = bar.whole,
        savedEnd = ((bills + investments + split.setAside) / bar.whole).coerceIn(0.0, 1.0),
        aDay = aDay,
        wasADay = was.takeIf { aDay != null && was != null && abs(was - aDay) >= HalfCent },
        daysLeft = split.daysLeft,
        salaryEnd = bar.salaryEnd,
        belowZero = (-drafted.left).takeIf { it >= HalfCent },
        edited = abs(drafted.left - split.left) >= HalfCent,
        leftToday = leftToday,
        wasLeftToday = split.left.takeIf { leftToday != null && abs(it - leftToday) >= HalfCent },
    )
}

private const val BiggestCategories = 5
private const val Thousand = 1000

/** Two amounts closer than this read the same, written to the cent. */
internal const val HalfCent = 0.005
