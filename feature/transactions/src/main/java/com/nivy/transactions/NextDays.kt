package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.math.RoundingMode
import java.time.LocalDate

// An account's next days: its balance from today on, day by day, as what's scheduled on it moves it.

/** How many days an account's page looks ahead: today and the 29 after it. */
const val NextDaysCount = 30

/** Whether an account of [type] has next days: one paid from has, an investment or a credit card hasn't. */
fun hasNextDays(type: AccountType): Boolean = type in PaidFrom

/** What moves an account's balance on a day, as the note under its title says. */
@Immutable
sealed interface NextDayKind {
    /** A planned payment, not paid yet. */
    data object Planned : NextDayKind

    /** A transfer from the [account] named, or to it when the money goes [out]. */
    data class Transfer(val account: String, val out: Boolean) : NextDayKind

    /** What a card charges on a day: its [purchases] added up, under the card's name. */
    data class Card(val purchases: Int) : NextDayKind

    /** A transaction entered already, dated ahead. */
    data object Entered : NextDayKind
}

/**
 * What moves an account's balance on [day]: [amount], in above zero and out below, in its
 * currency. It goes by its [title], its category's name when it has none; with neither, by its
 * [type]. One not paid yet that a card charges that day has the [card]'s name. [amountKind] is what its
 * amount is, to hide it by.
 */
@Immutable
data class NextDayEntry(
    val day: LocalDate,
    val amount: Double,
    val title: String?,
    val type: TransactionType,
    val kind: NextDayKind,
    val card: String? = null,
    val amountKind: AmountKind = type.amountKind,
)

/**
 * An account's balance over its next days, in its [currency]: each day's [closes] from [today],
 * as what's [scheduled] moves it, and what's [overdue]: not paid, though it was due before today, and
 * on a card, charged before today too. Of that, what goes out counts today; what comes in doesn't, as
 * it could make a bill look covered.
 */
@Immutable
data class NextDays(
    val currency: String,
    val today: LocalDate,
    val closes: ImmutableList<Double>,
    val scheduled: ImmutableList<NextDayEntry>,
    val overdue: ImmutableList<NextDayEntry>,
) {
    /** The days, today first. */
    val days: List<LocalDate> = List(closes.size) { today.plusDays(it.toLong()) }

    /** The first day that closes below zero, by its place from today; null when none does. */
    val firstBelow: Int? = closes.indexOfFirst { it < 0 }.takeIf { it >= 0 }

    /** The first day at the lowest close. */
    val lowest: Int = closes.indices.minByOrNull { closes[it] } ?: 0

    /**
     * When a day goes below zero, what keeps every day at zero or above when it's added by the first
     * one: the lowest close, turned round.
     */
    val need: Double? = firstBelow?.let { -closes[lowest] }

    /** The day the notes tell of: the first below zero, else the lowest. */
    val noted: Int = firstBelow ?: lowest

    /** What's overdue coming in, which isn't counted. */
    val overdueIn: List<NextDayEntry> = overdue.filter { it.amount > 0 }

    /** What counts on the day at [index]: what's scheduled on it, and today, what's overdue going out. */
    fun counted(index: Int): List<NextDayEntry> =
        scheduled.filter { it.day == day(index) } + if (index == 0) overdue.filter { it.amount < 0 } else emptyList()

    /** The largest payment out on the [noted] day, the first of two as large; null when nothing goes out then. */
    val largestOut: NextDayEntry? get() = counted(noted).filter { it.amount < 0 }.minByOrNull { it.amount }

    /** How many more count on the [noted] day than its [largestOut]. */
    val othersThatDay: Int get() = (counted(noted).size - 1).coerceAtLeast(0)

    /** The day at [index], from today. */
    fun day(index: Int): LocalDate = today.plusDays(index.toLong())
}

/**
 * The next days from [today] of an account in [currency], from its [balance] now: what's [scheduled]
 * counts on its day, today to the last of the [NextDaysCount], and what's [overdue] going out
 * counts today. A day's entries are added up before its close is judged, as their order in the
 * day isn't known, and closes are to the currency's decimals: one of 0.00 isn't below zero. None
 * when nothing is scheduled in those days and nothing is overdue.
 */
fun nextDays(
    currency: String,
    today: LocalDate,
    balance: Double,
    scheduled: List<NextDayEntry>,
    overdue: List<NextDayEntry>,
): NextDays? {
    val last = today.plusDays(NextDaysCount - 1L)
    val ahead = scheduled.filter { it.day in today..last }.sortedBy { it.day }
    if (ahead.isEmpty() && overdue.isEmpty()) return null
    val decimals = NivyCurrency.getDecimalPlaces(currency)
    val byDay = ahead.groupBy { it.day }
    // Added up as written, not as doubles are: 10.00 less 2.06 and 7.94 is 0.00, not a hair under.
    var close = balance.toBigDecimal() + overdue.filter { it.amount < 0 }.sumOf { it.amount.toBigDecimal() }
    val closes = List(NextDaysCount) { index ->
        close += byDay[today.plusDays(index.toLong())].orEmpty().sumOf { it.amount.toBigDecimal() }
        close.setScale(decimals, RoundingMode.HALF_EVEN).toDouble()
    }
    return NextDays(
        currency = currency,
        today = today,
        closes = closes.toImmutableList(),
        scheduled = ahead.toImmutableList(),
        overdue = overdue.sortedBy { it.day }.toImmutableList(),
    )
}

private val PaidFrom = setOf(AccountType.CASH, AccountType.BANK, AccountType.SAVINGS, AccountType.OTHER)
