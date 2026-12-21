package com.nivy.transactions.insights

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Account
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.transactions.DaysAhead
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDays
import com.nivy.transactions.daysAhead
import com.nivy.wallet.domain.data.NivyCurrency
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode

// What each panel the account page lends an answer shows: all it draws of one account, as the answer
// keeps it, taken from the page's own figures. Amounts in the account's currency, named with them.

/** The next [days] of the [account] named, as its page's Next 30 days has them, without the list. */
@Serializable
@Immutable
internal data class NextDaysShown(val account: String, val days: DaysAhead)

/**
 * The value of the investment [account] named, at the end of each of its last [months], over the money
 * invested then; and what it's worth [now], with the money [putIn], to the [currency]'s decimals.
 */
@Serializable
@Immutable
internal data class AccountValueShown(
    val account: String,
    val currency: String,
    val months: List<MonthValue>,
    val now: Double,
    val putIn: Double,
) {
    init {
        require(months.size >= LeastMonths) { "A line takes $LeastMonths months" }
    }
}

/** An [account]'s next [days], and their lowest close in the base currency, [lowestInBase]: null without a rate. */
internal class AccountDays(val account: Account, val days: NextDays, val lowestInBase: Double?)

/**
 * An investment account's [balance] now, and what that's worth in the base currency, [inBase]: null
 * without a rate.
 */
internal class InvestmentWorth(val balance: AccountBalanceDetails, val inBase: Double?)

/**
 * The next days of the one of the [accounts] an answer shows: the first to close below zero, and of
 * those that do on the same day, the one that goes lowest in the base currency, one without a rate
 * after the others. While none does, the one with the most scheduled. Of several alike, the first in
 * the order given; null without any.
 */
internal fun nextDaysShown(accounts: List<AccountDays>): NextDaysShown? {
    val shown = accounts.filter { it.days.firstBelow != null }
        .minWithOrNull(compareBy({ it.days.firstBelow }, { it.lowestInBase == null }, { it.lowestInBase }))
        ?: accounts.maxByOrNull { it.days.scheduled.size }
        ?: return null
    return NextDaysShown(account = shown.account.name.value, days = daysAhead(shown.days))
}

/**
 * The [investments] from the one worth the most now, in the base currency; those without a rate, which
 * can't be compared with them, come after, by their own amounts.
 */
internal fun largestFirst(investments: List<InvestmentWorth>): List<InvestmentWorth> = investments.sortedWith(
    compareBy<InvestmentWorth> { it.inBase == null }
        .thenByDescending { it.inBase ?: it.balance.balance.toDouble() }
)

/**
 * An investment's value over its last [months], and its [balance] against the money put in: null with
 * fewer than two months to draw a line between, as its page then has no chart either.
 */
internal fun accountValueShown(balance: AccountBalanceDetails, months: List<MonthValue>): AccountValueShown? {
    val gain = balance.gain
    if (gain == null || months.size < LeastMonths) return null
    val currency = balance.account.asset.code
    val decimals = NivyCurrency.getDecimalPlaces(currency)
    fun written(amount: BigDecimal): Double = amount.setScale(decimals, RoundingMode.HALF_EVEN).toDouble()
    return AccountValueShown(
        account = balance.account.name.value,
        currency = currency,
        months = months,
        now = written(balance.balance),
        putIn = written(balance.balance - gain),
    )
}

private const val LeastMonths = 2
