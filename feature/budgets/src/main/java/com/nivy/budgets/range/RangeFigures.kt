package com.nivy.budgets.range

import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.SpendRow
import com.nivy.budgets.buckets.spendRows
import com.nivy.data.model.Budget
import com.nivy.wallet.ui.component.tenthsOfWhole
import kotlin.math.abs

// What the Budget tab shows of a range, worked out apart from how it's drawn. "A month" is an
// average: what an amount comes to over the months it's counted in.

/** What an [amount] over [months] of them comes to a month: none over no months. */
internal fun aMonth(amount: Double, months: Double): Double? = if (months > 0) amount / months else null

/**
 * The spending money kept in the range's whole parts, or gone over, below zero: [amount] [of] what
 * they had, and how many of the [parts] stayed [within] it.
 */
internal data class Kept(val amount: Double, val of: Double, val parts: Int, val within: Int)

/** Null without a whole part: nothing is finished yet, or the range cuts every month it touches. */
internal fun kept(range: BudgetRange): Kept? {
    val whole = range.parts.filter { it.whole }
    if (whole.isEmpty()) return null
    return Kept(
        amount = whole.sumOf { it.left },
        of = whole.sumOf { it.free },
        parts = whole.size,
        within = whole.count { it.left >= 0 },
    )
}

/**
 * The whole parts that went over their spending money, in the range's order: those the panel's
 * "Within your spending money" leaves out, named under it.
 */
internal fun wentOver(range: BudgetRange): List<RangePart> = range.parts.filter { it.whole && it.left < 0 }

/** What the range has left of its spending money, all its parts together: below zero once over. */
internal fun leftOverall(range: BudgetRange): Double = range.parts.sumOf { it.left }

/** All the range's spending money, the parts still to come too. */
internal fun freeOverall(range: BudgetRange): Double = range.parts.sumOf { it.free }

/** The range's months whose salary is known: all but those that wait for their income. */
private fun withSalary(range: BudgetRange): List<RangePart> = range.months.filter { !it.awaitsIncome }

/**
 * The months the salary's rows, and the tiles beside them, count: those [withSalary], so that what the
 * buckets took and what's left are all of the salary; or, while no month's is known, all of them, for what
 * went out before any came in.
 */
private fun ofSalary(range: BudgetRange): List<RangePart> = withSalary(range).ifEmpty { range.months }

/** A whole part and what it had left: below zero when it went over. */
internal data class PartLeft(val part: RangePart, val left: Double)

/**
 * How many times the budgets were kept, each budget in each whole part a time: [kept] [of] them,
 * [budgets] over as many whole [parts].
 */
internal data class BudgetsKept(val kept: Int, val of: Int, val budgets: Int, val parts: Int)

/**
 * The tiles' figures. What was spent a month so far, and what there is to spend a month; what was
 * put away, invested or set aside, and its share of the salary; the whole part that kept the most
 * and the one that kept the least, with two of them or more; the bills a month, and their share of
 * the salary; how often the budgets were kept. Null where there's nothing to say. The two shares
 * are as the salary's rows write them, in tenths of a percent ([salaryTenths]): what was put away
 * is the investments' row and the set aside one together, so a tile and its rows always agree. The
 * amounts are of the rows' months too ([ofSalary]).
 */
internal data class RangeTiles(
    val spentAMonth: Double?,
    val toSpendAMonth: Double?,
    val putAway: Double,
    val putAwayTenths: Int?,
    val best: PartLeft?,
    val tightest: PartLeft?,
    val billsAMonth: Double?,
    val billsTenths: Int?,
    val budgetsKept: BudgetsKept?,
)

internal fun rangeTiles(range: BudgetRange): RangeTiles {
    val months = ofSalary(range)
    val withSalary = withSalary(range)
    val tenths = salaryTenths(range)
    val whole = range.parts.filter { it.whole }.map { PartLeft(it, it.left) }
    val figures = budgetFigures(range)
    return RangeTiles(
        spentAMonth = aMonth(months.sumOf { it.spent }, months.sumOf { it.elapsed }),
        toSpendAMonth = aMonth(withSalary.sumOf { it.free }, withSalary.sumOf { it.months }),
        putAway = months.sumOf { it.investments + it.setAside },
        putAwayTenths = tenths?.let { it[Bucket.Investments.ordinal] + it[Bucket.SetAside.ordinal] },
        best = whole.takeIf { it.size >= 2 }?.maxBy { it.left },
        tightest = whole.takeIf { it.size >= 2 }?.minBy { it.left },
        billsAMonth = aMonth(months.sumOf { it.bills }, months.sumOf { it.months }),
        billsTenths = tenths?.get(Bucket.Bills.ordinal),
        budgetsKept = figures.takeIf { budgets -> budgets.any { it.whole > 0 } }?.let { budgets ->
            BudgetsKept(
                kept = budgets.sumOf { it.kept },
                of = budgets.sumOf { it.whole },
                budgets = budgets.size,
                parts = whole.size,
            )
        },
    )
}

/**
 * The buckets over the range's months [ofSalary], in the order they come out of it. The spending
 * money's is what was spent of it, a month so far; the others are a month over all of them, what's
 * still due or planned in them counted as on a month's page.
 */
internal fun bucketTotals(range: BudgetRange): List<SalaryBucket> {
    val parts = ofSalary(range)
    val months = parts.sumOf { it.months }
    val tenths = salaryTenths(range)
    fun total(bucket: Bucket, amount: Double, over: Double) =
        SalaryBucket(bucket, amount, aMonth(amount, over), tenths?.get(bucket.ordinal))
    return listOf(
        total(Bucket.Bills, parts.sumOf { it.bills }, months),
        total(Bucket.Investments, parts.sumOf { it.investments }, months),
        total(Bucket.SetAside, parts.sumOf { it.setAside }, months),
        total(Bucket.SpendingMoney, parts.sumOf { it.spent }, parts.sumOf { it.elapsed }),
    )
}

/** What's left of the range's salary, all its parts together. */
internal fun notSpent(range: BudgetRange): SalaryLeft {
    val left = leftOverall(range)
    val notOver = range.parts.filter { !it.over }
    val notOverLeft = notOver.sumOf { it.left }
    return SalaryLeft(
        amount = left,
        notOver = NotOver(notOverLeft, toCome = notOver.any { !it.started })
            .takeIf { notOverLeft > 0 && notOverLeft <= left },
        tenths = salaryTenths(range)?.last()?.let(::abs),
        awaitsIncome = range.awaitsIncome,
    )
}

/**
 * The range's salary as its rows write it, in tenths of a percent: the four buckets in their order,
 * the spending money's what was spent of it, then what's left, below zero once more was spent than
 * there was. The five are all of the salary, so they add up to a thousand: with something left, the
 * rows come to 100.0%; once over, the buckets come to 100.0% and what went over, as they should.
 * None without a salary.
 */
internal fun salaryTenths(range: BudgetRange): List<Int>? {
    val parts = ofSalary(range)
    val salary = parts.sumOf { it.salary }.takeIf { it > 0 } ?: return null
    val amounts = listOf(
        parts.sumOf { it.bills },
        parts.sumOf { it.investments },
        parts.sumOf { it.setAside },
        parts.sumOf { it.spent },
        leftOverall(range),
    )
    return tenthsOfWhole(amounts.map { it / salary })
}

/** The [most] biggest categories of what the range spent, as a month's have them, with what each comes to a month. */
internal fun whereItWent(range: BudgetRange, most: Int = ListedCategories): List<SpendRow> = spendRows(
    categories = range.whereItWent,
    spent = range.whereItWent.sumOf { it.amount },
    most = most,
    months = range.parts.sumOf { it.elapsed },
)

/**
 * A budget over the range: what each part [spent] of it and each part's [limits], the budget's
 * amount as many times as the part has months; in how many of the [whole] parts it was [kept]; and
 * what it took [aMonth] so far.
 */
internal data class BudgetFigure(
    val budget: Budget,
    val spent: List<Double>,
    val limits: List<Double>,
    val kept: Int,
    val whole: Int,
    val aMonth: Double?,
)

internal fun budgetFigures(range: BudgetRange): List<BudgetFigure> = range.budgets.map { (budget, spent) ->
    val limits = range.parts.map { budget.amount.value * it.months }
    val whole = range.parts.indices.filter { range.parts[it].whole }
    BudgetFigure(
        budget = budget,
        spent = spent,
        limits = limits,
        kept = whole.count { spent[it] <= limits[it] },
        whole = whole.size,
        aMonth = aMonth(spent.sum(), range.parts.sumOf { it.elapsed }),
    )
}

// A range lists more categories than a month does: it has room for the smaller ones to matter.
private const val ListedCategories = 8
