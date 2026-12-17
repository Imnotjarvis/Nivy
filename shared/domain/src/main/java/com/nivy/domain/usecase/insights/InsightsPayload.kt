package com.nivy.domain.usecase.insights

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

/**
 * What Insights sends a model: a period's totals by bucket, figures over the period, and nothing
 * that names a transaction, an account, a loan or a budget. Amounts are in [currency], the base
 * currency, to the cent. The What's sent sheet lists this same object, and [toJson] is what goes.
 *
 * @property period the days the totals are of, [buckets] those of them gone by today.
 * @property income what came in, a total a bucket.
 * @property spending what went out, a total a bucket.
 * @property categories each category's spending, a total a bucket, the biggest first.
 */
data class InsightsPayload(
    val today: LocalDate,
    val currency: String,
    val period: InsightsPeriod,
    val grouping: InsightsGrouping,
    val buckets: List<InsightsBucket>,
    val income: List<Double>,
    val spending: List<Double>,
    val categories: List<CategorySpending>,
    val habits: Habits?,
    val budgets: Budgets?,
    val split: SalarySplit?,
    val planned: Planned?,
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

    /** Every figure, by its id, as [toJson] sends them. */
    val figures: Map<String, Figure> by lazy { PayloadFigures(this).all() }

    /** Every series, by its id: a value a bucket, null where there's none, as a share of nothing. */
    val series: Map<String, Series> by lazy { PayloadFigures(this).series() }

    /**
     * What [id] names, for the phone to write: a figure, a series point ("spending.2026-11"), or a
     * bucket's name, by its key alone ("2026-11"). Null for anything else, or a point without a value.
     */
    fun lookup(id: String): FigureValue? = figures[id]?.value
        ?: buckets.firstOrNull { it.key == id }?.let { FigureValue.Text(it.name) }
        ?: point(id)

    /** The payload as it's sent. */
    fun toJson(): String = buildJsonObject {
        put("version", Version)
        put("today", today.toString())
        put("currency", currency)
        put(
            "period",
            buildJsonObject {
                put("from", period.first.toString())
                put("to", period.last.toString())
            },
        )
        put("grouping", grouping.key)
        put("buckets", strings(buckets.map { it.key }))
        put("bucketNames", strings(buckets.map { it.name }))
        put("notFinished", strings(buckets.filter { !it.finished }.map { it.key }))
        put("partly", strings(buckets.filter { it.finished && !it.whole }.map { it.key }))
        put("categories", JsonObject(categories.associate { it.id to JsonPrimitive(it.name) }))
        put("series", JsonObject(series.mapValues { (_, values) -> values.toJson() }))
        put("figures", JsonObject(figures.mapValues { (_, figure) -> figure.toJson() }))
        put("ids", Ids)
    }.toString()

    // A series' value in a bucket: "spending.2026-11", the series' id and the bucket's key.
    private fun point(id: String): FigureValue? {
        val values = series[id.substringBeforeLast('.', missingDelimiterValue = "")] ?: return null
        val value = values.values.getOrNull(buckets.indexOfFirst { it.key == id.substringAfterLast('.') })
        return when {
            value == null -> null
            values.share -> FigureValue.Share(value)
            else -> FigureValue.Amount(value)
        }
    }

    private companion object {
        const val Version = 1
        const val Ids = "A series point's id is the series id, a dot and the bucket's key, as spending.2026-11. " +
            "A bucket's key alone is its name."
    }
}

/** A category's spending: its [id] in the payload ("c.1"), its [name], and a total a bucket. */
data class CategorySpending(val id: String, val name: String, val values: List<Double>)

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
 * names, the [limit] it allows for the period's months, what was [spent], and in how many of the
 * finished months it went over.
 */
data class BudgetFigures(val id: String, val name: String, val limit: Double, val spent: Double, val overMonths: Int) {
    /** What's left of the limit; below zero when it went over. */
    val left: Double get() = cents(limit - spent)
}

/** This [month]'s salary split, as Budgets splits it. */
data class SalarySplit(
    val month: String,
    val salary: Double,
    val bills: Double,
    val setAside: Double,
    val investments: Double,
    val spendingMoney: Double,
) {
    /** What's set aside, as a share of the salary. */
    val setAsideShare: Double get() = share(setAside, salary) ?: 0.0
}

/**
 * What's planned from tomorrow to the month's last day, [until], as Balance counts what's planned
 * by then: the payments out and in, each how many and their total.
 */
data class Planned(val until: String, val outCount: Int, val outTotal: Double, val inCount: Int, val inTotal: Double)

/** What's left of the open loans, borrowed ([owe]) and lent ([owed]), each with how many. */
data class OpenLoans(val owe: Double, val oweCount: Int, val owed: Double, val owedCount: Int)

/**
 * The balance of the accounts in it, [now], and the [monthlySpending] it's set against: the average
 * of the period's finished months, when there's one.
 */
data class Balance(val now: Double, val monthlySpending: Double?) {
    /** How many months of [monthlySpending] the balance covers. */
    val monthsCovered: Double? get() = monthlySpending?.takeIf { it > 0 }?.let { now / it }
}

/** A figure: [what] it is, in words for the model, and its [value]. */
data class Figure(val what: String, val value: FigureValue)

/** A series: [what] it is, a value a bucket, and whether they're [share]s rather than amounts. */
data class Series(val what: String, val values: List<Double?>, val share: Boolean = false)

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

private fun Series.toJson(): JsonObject = buildJsonObject {
    put("what", what)
    if (share) put("kind", "share")
    put("values", buildJsonArray { values.forEach { add(number(it, if (share) ShareDecimals else 2)) } })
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
