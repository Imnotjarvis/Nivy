package com.nivy.domain.usecase.insights

import com.nivy.data.model.primitive.ColorInt
import com.nivy.wallet.domain.pure.spending.ListedChanges
import com.nivy.wallet.domain.pure.spending.Runway
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * What Insights sends a model: a period's totals by bucket and figures over the period, then
 * today's figures, the same whatever the period, and nothing that names a transaction, an account,
 * a loan or a budget. Amounts are in [currency], the base currency, to the cent. The What's sent
 * sheet lists this same object, and [toJson] is what goes.
 *
 * @property monthStartDay the day of the month months start on.
 * @property period the days the totals are of, [buckets] those of them gone by today.
 * @property income what came in, a total a bucket.
 * @property spending what went out, a total a bucket: the fixed and chosen spending of
 * [bucketHabits], and a loan's money.
 * @property bucketHabits each bucket's purchases by choice and fixed spending, which go with the
 * period's [habits].
 * @property categories each category's spending, a total a bucket, the biggest first.
 * @property budgets the budgets over the period, each with what it spent in each bucket.
 * @property accounts how many accounts there are, and how many of them the totals count.
 * @property missingRates what was left out for want of an exchange rate, when anything was.
 * @property soFar this month so far, as of today, as are the [shifts], [split], [planned], [ahead],
 * [loans] and [balance], whatever the period.
 */
data class InsightsPayload(
    val today: LocalDate,
    val currency: String,
    val monthStartDay: Int,
    val period: InsightsPeriod,
    val grouping: InsightsGrouping,
    val buckets: List<InsightsBucket>,
    val income: List<Double>,
    val spending: List<Double>,
    val bucketHabits: BucketHabits,
    val categories: List<CategorySpending>,
    val habits: Habits?,
    val budgets: Budgets?,
    val accounts: AccountCounts,
    val missingRates: MissingRates?,
    val soFar: SoFar,
    val shifts: Shifts?,
    val split: SalarySplit?,
    val planned: Planned?,
    val ahead: BalanceAhead?,
    val loans: OpenLoans?,
    val balance: Balance,
) {
    /** The buckets the averages count, finished and whole. */
    val counted: Int get() = buckets.count { it.counted }

    /** [values]' average a bucket over the [counted] ones; null without any. */
    fun averageOf(values: List<Double>): Double? = if (counted == 0) {
        null
    } else {
        cents(buckets.indices.filter { buckets[it].counted }.sumOf { values[it] } / counted)
    }

    /** [values] over the whole period. */
    fun totalOf(values: List<Double>): Double = cents(values.sum())

    /** Income less spending, a bucket at a time. */
    val saved: List<Double> get() = income.indices.map { cents(income[it] - spending[it]) }

    /**
     * How each category's spending changed from one bucket to the next, the last two [counted]
     * ones: the categories that changed, the most first, at most [ListedChanges]. Null without two
     * such buckets, or without a category that changed.
     */
    val changes: CategoryChanges? by lazy { categoryChanges() }

    // The period's figures, by id, and today's, which [toJson] sends apart, under now.
    private val periodFigures: Map<String, Figure> by lazy { PayloadFigures(this).ofPeriod() }
    private val nowFigures: Map<String, Figure> by lazy { PayloadFigures(this).ofToday() }

    /** Every figure, by its id: the period's and today's, as [toJson] sends them. */
    val figures: Map<String, Figure> by lazy { periodFigures + nowFigures }

    /** Every series, by its id: a value a bucket, null where there's none, as a share of nothing. */
    val series: Map<String, Series> by lazy { PayloadFigures(this).series() }

    /**
     * What [id] names, for the phone to write: a figure, a series point ("spending.2026-11"), or a
     * bucket's name, by its key alone ("2026-11"). Null for anything else, or a point without a value.
     */
    fun lookup(id: String): FigureValue? = figures[id]?.value
        ?: buckets.firstOrNull { it.key == id }?.let { FigureValue.Text(it.name) }
        ?: point(id)

    /**
     * The payload as it's sent: the period's figures under figures, and today's under now, with the
     * day they're as of.
     */
    fun toJson(): String = buildJsonObject {
        put("version", Version)
        put("today", today.toString())
        put("currency", currency)
        put("monthStartDay", monthStartDay)
        put("period", days(period.first, period.last))
        put("grouping", grouping.key)
        put("buckets", strings(buckets.map { it.key }))
        put("bucketNames", strings(buckets.map { it.name }))
        put("notFinished", strings(buckets.filter { !it.finished }.map { it.key }))
        put("partly", strings(buckets.filter { it.finished && !it.whole }.map { it.key }))
        // The days of each bucket that isn't all there: one the period cuts, or the one running.
        put("bucketDays", JsonObject(buckets.filter { !it.counted }.associate { it.key to days(it.first, it.last) }))
        put("accounts", PayloadFigures(this@InsightsPayload).accounts())
        missingRates?.let { put("missingRates", it.toJson()) }
        put("categories", JsonObject(categories.associate { it.id to JsonPrimitive(it.name) }))
        put("series", JsonObject(series.mapValues { (_, values) -> values.toJson() }))
        put("figures", JsonObject(periodFigures.mapValues { (_, figure) -> figure.toJson() }))
        put(
            "now",
            buildJsonObject {
                put("asOf", today.toString())
                put("figures", JsonObject(nowFigures.mapValues { (_, figure) -> figure.toJson() }))
            },
        )
        put("ids", Ids)
    }.toString()

    // A series' value in a bucket, of the series' kind: "spending.2026-11", the series' id and the
    // bucket's key.
    private fun point(id: String): FigureValue? {
        val values = series[id.substringBeforeLast('.', missingDelimiterValue = "")] ?: return null
        val value = values.values.getOrNull(buckets.indexOfFirst { it.key == id.substringAfterLast('.') })
            ?: return null
        return when (values.kind) {
            SeriesKind.Amount -> FigureValue.Amount(value)
            SeriesKind.Share -> FigureValue.Share(value)
            SeriesKind.Count -> FigureValue.Count(value)
        }
    }

    // Each category's spending in the last two counted buckets, the categories that changed, by how
    // much, each change a share of the change in spending, where spending changed.
    private fun categoryChanges(): CategoryChanges? {
        val (from, to) = buckets.indices.filter { buckets[it].counted }.takeLast(2).takeIf { it.size == 2 }
            ?: return null
        val spendingChange = cents(spending[to] - spending[from])
        val items = categories
            .map { category ->
                val change = cents(category.values[to] - category.values[from])
                val share = if (spendingChange == 0.0) null else change / spendingChange
                CategoryChange(category.id, category.name, category.values[from], category.values[to], share)
            }
            .filter { it.now != it.was }
            .sortedByDescending { abs(it.now - it.was) }
            .take(ListedChanges)
        return CategoryChanges(buckets[from], buckets[to], spending = spendingChange, items = items)
            .takeIf { items.isNotEmpty() }
    }

    private companion object {
        const val Version = 5
        const val Ids = "A figure's id is its key, under figures or under now's figures. " +
            "A series point's id is the series id, a dot and the bucket's key, as spending.2026-11 or " +
            "budget.1.2026-11, and it's of the series' kind: an amount, unless the series says share or count. " +
            "A bucket's key alone is its name. change.N and shift.N are categories by how much their spending " +
            "changed, change.1 and shift.1 the most. budget.N is a budget's series, what it spent in each " +
            "bucket, and budget.N.amount, budget.N.limit and the others its figures."
    }
}

/**
 * A category's spending: its [id] in the payload ("c.1"), its [name], and a total a bucket. Its
 * [color] is for the phone to draw it in, null without a category, and is never sent.
 */
data class CategorySpending(
    val id: String,
    val name: String,
    val values: List<Double>,
    val color: ColorInt? = null,
)

/**
 * Each bucket's habits, as Trends counts a month's and Balance's habit tiles count them
 * (Spending.kt): how many [purchases] were made by choice, the [typical] one, the median, null in a
 * bucket without one, and what they came to, [chosen]; and the [fixed] spending, the bills and
 * subscriptions planned payments paid. A bucket's spending is its fixed and chosen spending and a
 * loan's money.
 */
data class BucketHabits(
    val purchases: List<Int>,
    val typical: List<Double?>,
    val fixed: List<Double>,
    val chosen: List<Double>,
)

/**
 * How each category's spending changed from the bucket [from] to the next, [to], the categories that
 * changed, the most first. [spending] is how much the spending changed, which each change's share is
 * of.
 */
data class CategoryChanges(
    val from: InsightsBucket,
    val to: InsightsBucket,
    val spending: Double,
    val items: List<CategoryChange>,
)

/**
 * A category's spending in the two buckets, by its [id] in the payload ("c.1"), [was] and [now],
 * and its change as a [share] of the change in spending: below 0 or over 1 where categories moved
 * apart, null where spending didn't change.
 */
data class CategoryChange(val id: String, val name: String, val was: Double, val now: Double, val share: Double?)

/**
 * The period's habits, counted as Balance's habit tiles count them (Spending.kt): the purchases
 * made by choice, and the fixed ones, the bills and subscriptions planned payments paid.
 *
 * @property purchasesAverage the purchases by choice a counted bucket, on average.
 * @property typical the typical purchase by choice, the median.
 * @property weekendShare the share of the spending by choice made on a Saturday or a Sunday.
 * @property busiest the weekday with the most spending by choice, its name.
 * @property trackedDays the period's days gone by today.
 * @property noSpendDays of the [trackedDays], those without a purchase by choice.
 */
data class Habits(
    val purchases: Int,
    val purchasesAverage: Double?,
    val typical: Double?,
    val weekendShare: Double?,
    val busiest: String?,
    val trackedDays: Int,
    val noSpendDays: Int,
    val fixed: Double,
    val chosen: Double,
    val biggest: BiggestPurchase?,
)

/** The biggest purchase by choice: its [amount], its category's name and its [day], written. */
data class BiggestPurchase(val amount: Double, val category: String, val day: String)

/** The budgets over the period, and the finished [months] of it that were all in it. */
data class Budgets(val months: Int, val items: List<BudgetFigures>)

/**
 * A budget over the period: its [id] in the payload ("budget.1"), its [name], its categories'
 * names, its [amount] a month as it's set today, the [limit] it allows for the period's months, what
 * was [spent], and in how many of the finished months it went over; and what it spent in each
 * bucket, [byBucket], counted as [spent] is. It counts the expenses of [everyAccount], as Budgets
 * does, or of the accounts it's set to.
 */
data class BudgetFigures(
    val id: String,
    val name: String,
    val amount: Double,
    val limit: Double,
    val spent: Double,
    val overMonths: Int,
    val byBucket: List<Double>,
    val everyAccount: Boolean = true,
) {
    /** What's left of the limit; below zero when it went over. */
    val left: Double get() = cents(limit - spent)
}

/**
 * How many accounts there are, [all] of them, and how many are [inBalance], those the totals count
 * but for budgets, planned payments and loans: counts, never names.
 */
data class AccountCounts(val inBalance: Int, val all: Int)

/**
 * The amounts left out for want of an exchange rate, which count as nothing: the [currencies]
 * without one among all the payload counts, the balances' too; how many of the period's income and
 * expenses were in them, [leftOut], and the keys of the [buckets] those are in, oldest first.
 */
data class MissingRates(val currencies: List<String>, val leftOut: Int, val buckets: List<String>)

/**
 * This month so far, as Balance's pace counts it: every purchase out of the accounts in the
 * balance, bills and subscriptions included, but not a loan's money, from the month's [first] day
 * to today, its [last], both counted. [lastMonth] is the month before by the same day, when there's
 * one to set it against.
 */
data class SoFar(val first: LocalDate, val last: LocalDate, val spent: Double, val lastMonth: SameDayLastMonth?) {
    /** How many days it has, today's too. */
    val days: Int get() = ChronoUnit.DAYS.between(first, last).toInt() + 1
}

/**
 * The month before this one by the same day, counted as [SoFar] is: what was [spent] from its
 * [first] day to the [day] as many days into it as today is into this month, written [dayName].
 * Only when it has that many days, and tracking had started by its first.
 */
data class SameDayLastMonth(val first: LocalDate, val day: LocalDate, val dayName: String, val spent: Double)

/**
 * The categories whose spending changed the most, as Trends counts its biggest changes: a month on
 * average over the last 3 full months before this one, [after], against the 3 before those,
 * [before]. Every purchase out of the accounts in the balance counts, bills and subscriptions
 * included, not a loan's money. Only when tracking had started by the first of the 6.
 */
data class Shifts(val before: ShiftMonths, val after: ShiftMonths, val items: List<ShiftFigures>)

/**
 * Months that follow each other, from the [first] day of the first to the [last] of the last, and
 * their [name] as the app writes them: "June to August", or their days where months start on
 * another day than the 1st, "May 27 - Aug 26".
 */
data class ShiftMonths(val first: LocalDate, val last: LocalDate, val name: String)

/**
 * A category's spending a month on average, [before] and [after], and the [change] as a share of
 * what it was, as Trends counts it: null when it was nothing.
 */
data class ShiftFigures(val name: String, val before: Double, val after: Double, val change: Double?)

/**
 * This [month]'s salary split, as Budgets splits it, and what's been spent of its [spendingMoney],
 * as the Budgets tab and the Balance screen's month count it.
 *
 * @property spent what was spent by choice: the purchases out of the accounts in the balance that
 * aren't bills, subscriptions or a loan's money, so far and charged later in the month.
 * @property chargedLater of [spent], what's already spent but charged later in the month, as a card
 * charges it.
 * @property over how far earlier months went over, where Budgets carries them over; null when they
 * didn't, as what they saved adds nothing to what's left, or when nothing carries over.
 * @property left the [spendingMoney] less what was [spent] and what earlier months went [over]:
 * below zero when they come to more.
 * @property daysLeft the month's days after today.
 * @property leftADay what's [left] for each of the [daysLeft]; null on the month's last day.
 */
data class SalarySplit(
    val month: String,
    val salary: Double,
    val bills: Double,
    val setAside: Double,
    val investments: Double,
    val spendingMoney: Double,
    val spent: Double,
    val chargedLater: Double,
    val over: MonthsOver?,
    val left: Double,
    val daysLeft: Int,
    val leftADay: Double?,
) {
    /** What's set aside, as a share of the salary. */
    val setAsideShare: Double get() = share(setAside, salary) ?: 0.0

    /**
     * The split with [share] of the salary set aside, 0.4 for 40%, and the rest as it is: the
     * spending money what's left of the salary after bills, investments and what's set aside, and
     * what's left of that after what was [spent] and what earlier months went [over], for each of
     * the [daysLeft] too, as [setAsideAt] works them out. Below zero stays below zero.
     */
    fun atSetAsideShare(share: Double): SalarySplit {
        val at = setAsideAt(
            salary = salary,
            bills = bills,
            investments = investments,
            spent = spent,
            over = over?.amount ?: 0.0,
            share = share,
        )
        return copy(
            setAside = at.setAside,
            spendingMoney = at.spendingMoney,
            left = at.left,
            leftADay = if (daysLeft > 0) cents(at.left / daysLeft) else null,
        )
    }
}

/**
 * How far the months from [first] to the one before this, [last], went over their spending money in
 * all, what others among them kept taken off: the [amount], above zero. [name] is the months', as
 * the payload names months.
 */
data class MonthsOver(val amount: Double, val first: YearMonth, val last: YearMonth, val name: String)

/**
 * What a share of the salary set aside comes to: what's [setAside], the [spendingMoney] that
 * leaves, and what's [left] of it after what was spent and what earlier months went over, below
 * zero when they come to more; each to the cent.
 */
data class ShareSetAside(val setAside: Double, val spendingMoney: Double, val left: Double)

/**
 * [share] of the [salary] set aside, 0.4 for 40%, each amount to the cent and worked out from those
 * before it: what that sets aside, the spending money it leaves, the salary less the [bills], the
 * [investments] and what's set aside, and what's left of that after what was [spent] and what
 * earlier months went [over], below zero when they come to more. The one rule for a share of the
 * salary set aside: an answer's split works out the share asked by it, and its slider each share it
 * stops at.
 */
fun setAsideAt(
    salary: Double,
    bills: Double,
    investments: Double,
    spent: Double,
    over: Double,
    share: Double,
): ShareSetAside {
    val setAside = cents(salary * share)
    val spendingMoney = cents(salary - bills - investments - setAside)
    return ShareSetAside(
        setAside = setAside,
        spendingMoney = spendingMoney,
        left = cents(spendingMoney - spent - over),
    )
}

/**
 * What's planned from tomorrow to the month's last day, [until], as Balance counts what's planned
 * by then: the payments out and in, each how many and their total.
 */
data class Planned(val until: String, val outCount: Int, val outTotal: Double, val inCount: Int, val inTotal: Double)

/**
 * The balance of the accounts in it from today to the month's last day, [until], written, as the
 * Balance screen's month counts each day ahead: the balance at the day's end, which holds what's
 * already paid but charged on a later day, with the planned payments of every account due by then,
 * those overdue this month too. Nothing else that's still to be spent counts. [end] is the balance
 * on the month's last day, and [lowest] the lowest it goes after today, when that's below today's.
 */
data class BalanceAhead(val until: String, val end: Double, val lowest: LowestBalance?)

/** The lowest the balance goes ahead: its [amount], and the [day] it's at it first, written. */
data class LowestBalance(val amount: Double, val day: String)

/** What's left of the open loans, borrowed ([owe]) and lent ([owed]), each with how many. */
data class OpenLoans(val owe: Double, val oweCount: Int, val owed: Double, val owedCount: Int)

/**
 * The balance of the accounts in it today, [now], and how long it lasts, as Balance's runway counts
 * it: at the average spending of the last full months before this one that had any. No [runway]
 * with nothing in the balance, or no spending in those months.
 */
data class Balance(val now: Double, val runway: Runway?) {
    /** The spending a month the balance is set against. */
    val monthlySpending: Double? get() = runway?.monthly

    /** How many months of [monthlySpending] the balance covers. */
    val monthsCovered: Double? get() = runway?.months

    /** How many of those months had spending, which [monthlySpending] is the average of. */
    val monthsAveraged: Int? get() = runway?.over
}

/** A figure: [what] it is, in words for the model, and its [value]. */
data class Figure(val what: String, val value: FigureValue)

/** A series: [what] it is, a value a bucket, and what [kind] of value they are. */
data class Series(val what: String, val values: List<Double?>, val kind: SeriesKind = SeriesKind.Amount)

/** What a series' values are, which its points are as figures: amounts, shares or counts. */
enum class SeriesKind {
    Amount,
    Share,
    Count,
}

/** A figure's value, as the phone writes it. */
sealed interface FigureValue {
    /** An amount in the base currency, written with its code. */
    data class Amount(val value: Double) : FigureValue

    /** A share, 0.267 for 26.7%, written as a percent to its tenth. */
    data class Share(val value: Double) : FigureValue

    /** A count, written whole. */
    data class Count(val value: Double) : FigureValue

    /** Words, written as they are. */
    data class Text(val value: String) : FigureValue
}

/** [amount] to the cent. */
fun cents(amount: Double): Double = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toDouble()

/** [part] as a share of [whole], null without a whole. */
fun share(part: Double, whole: Double): Double? = if (whole > 0) part / whole else null

private fun strings(values: List<String>): JsonArray = buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }

// The days from [first] to [last], both counted.
private fun days(first: LocalDate, last: LocalDate): JsonObject = buildJsonObject {
    put("from", first.toString())
    put("to", last.toString())
}

private fun MissingRates.toJson(): JsonObject = buildJsonObject {
    put("currencies", strings(currencies))
    put("leftOut", leftOut)
    put("buckets", strings(buckets))
}

// A series as it goes: amounts are what a series is unless it says it's of shares or counts.
private fun Series.toJson(): JsonObject = buildJsonObject {
    put("what", what)
    when (kind) {
        SeriesKind.Amount -> Unit
        SeriesKind.Share -> put("kind", "share")
        SeriesKind.Count -> put("kind", "count")
    }
    val decimals = when (kind) {
        SeriesKind.Amount -> 2
        SeriesKind.Share -> ShareDecimals
        SeriesKind.Count -> CountDecimals
    }
    put("values", buildJsonArray { values.forEach { add(number(it, decimals)) } })
}

private fun Figure.toJson(): JsonObject = buildJsonObject {
    put("what", what)
    when (value) {
        is FigureValue.Amount -> put("amount", number(value.value, 2))
        is FigureValue.Share -> put("share", number(value.value, ShareDecimals))
        is FigureValue.Count -> put("count", number(value.value, CountDecimals))
        is FigureValue.Text -> put("text", value.value)
    }
}

// A number as JSON writes it, never in an exponent's form, to [decimals] places at most.
private fun number(value: Double?, decimals: Int): JsonPrimitive = if (value == null) {
    JsonNull
} else {
    val rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros()
    JsonPrimitive(BigDecimal(rounded.toPlainString()))
}

private const val ShareDecimals = 4
private const val CountDecimals = 1
