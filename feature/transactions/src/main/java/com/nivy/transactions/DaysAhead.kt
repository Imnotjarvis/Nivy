package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerLocalDate
import com.nivy.base.model.TransactionType
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.abs

// What the strip of an account's next days and the notes under it show, apart from the list of what's
// scheduled. An answer keeps it as it is.

/**
 * An account's [NextDays] as their strip and its notes show them, in the account's [currency]: each
 * day's [closes] from [today], and the days something counts on, [marked]. A day goes by its place
 * from today. The notes tell of the day [noted]: the first below zero, with what's [need]ed by then to
 * keep every day at zero or above, even the [lowest]; or, when no day is, the lowest. They say what's
 * [due] that day, and which income is overdue and not counted, [overdueIn].
 */
@Serializable
@Immutable
internal data class DaysAhead(
    val currency: String,
    @Serializable(with = KSerializerLocalDate::class) val today: LocalDate,
    val closes: List<Double>,
    val marked: List<Int>,
    val noted: Int,
    val lowest: Int,
    val need: Double? = null,
    val due: DueOut? = null,
    val overdueIn: OverdueIn? = null,
) {
    init {
        require(closes.size == NextDaysCount) { "Each of the days has its close" }
        require(noted in closes.indices && lowest in closes.indices) { "The notes tell of these days" }
    }

    /** The day at [index], from today. */
    fun day(index: Int): LocalDate = today.plusDays(index.toLong())
}

/** A payment by its [title], or by its [type] without one, and its [amount], above zero in or out. */
@Serializable
@Immutable
internal data class NamedPayment(val type: TransactionType, val amount: Double, val title: String? = null)

/**
 * The largest [payment] out on a day, and how many [others] count on it: what a [card] charges that
 * day, or one that's [overdue], which counts today.
 */
@Serializable
@Immutable
internal data class DueOut(
    val payment: NamedPayment,
    val others: Int = 0,
    val card: Boolean = false,
    val overdue: Boolean = false,
)

/** The overdue income that isn't counted: how many payments, and the [only] one when it's one. */
@Serializable
@Immutable
internal data class OverdueIn(val count: Int, val only: NamedPayment? = null)

/** What the strip of the [nextDays] and its notes show. */
internal fun daysAhead(nextDays: NextDays): DaysAhead = DaysAhead(
    currency = nextDays.currency,
    today = nextDays.today,
    closes = nextDays.closes,
    marked = nextDays.closes.indices.filter { nextDays.counted(it).isNotEmpty() },
    noted = nextDays.noted,
    lowest = nextDays.lowest,
    need = nextDays.need,
    due = nextDays.largestOut?.let { largest ->
        DueOut(
            // What a card charges goes by the card's name, paid already or not.
            payment = NamedPayment(largest.type, abs(largest.amount), largest.card ?: largest.title),
            others = nextDays.othersThatDay,
            card = largest.kind is NextDayKind.Card || largest.card != null,
            overdue = largest in nextDays.overdue,
        )
    },
    overdueIn = nextDays.overdueIn.takeIf { it.isNotEmpty() }?.let { income ->
        OverdueIn(count = income.size, only = income.singleOrNull()?.let(::named))
    },
)

// The [entry] by its name and amount.
private fun named(entry: NextDayEntry) = NamedPayment(entry.type, abs(entry.amount), entry.title)
