package com.nivy.reports.usecase

import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.getFromAccount
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.forecast.InAndCharged
import com.nivy.wallet.domain.pure.forecast.KnownAhead
import com.nivy.wallet.domain.pure.forecast.KnownStep
import java.time.Instant

/**
 * What's paid but dated after [now] in each of the [steps], as a card's purchases are until the
 * card charges them. The steps are the rest of the current month, then each month ahead. Its cash
 * is what all the [accounts]' balances move by, as the net worth counts them. Against it, what each
 * of the past [months] the outlook draws on held of the same: after its [matching] instant, and in
 * all of it. Nothing when nothing is dated after now.
 */
internal suspend fun TransactionRepository.knownAhead(
    steps: List<FromToTimeRange>,
    months: List<FromToTimeRange>,
    matching: List<Instant?>,
    now: Instant,
    accounts: List<Account>,
    rates: BaseCurrencyRates,
): KnownAhead {
    val after = now.plusMillis(1)
    val ids = accounts.map { it.id }.toSet()
    val ahead = paid(ids, after, steps.last().to())
    // Only a step something is dated in can move: a card charges a purchase after it's made.
    val dated = ahead.flatMap { listOfNotNull(it.time, it.metadata.purchaseDateTime) }.filter { !it.isBefore(after) }
    val moving = steps.withIndex().filter { (_, range) -> dated.any(range::includes) }
    if (moving.isEmpty()) return KnownAhead.None
    val known = moving.associate { (step, range) ->
        val from = maxOf(after, range.from())
        val cash = accounts.sumOf { rates.inBase(balance(it.id, from, range.to()), it.asset) }
        val moved = ahead.dated(from, range.to()).inAndCharged(rates)
        step to KnownStep(cash = cash, income = moved.income, card = moved.card)
    }
    val past = if (months.isEmpty()) emptyList() else paid(ids, months.first().from(), months.last().to())
    return KnownAhead(
        steps = known,
        // Nothing for a month that ended before its matching instant.
        rests = months.zip(matching) { range, instant ->
            instant?.let { past.dated(it.plusMillis(1), range.to()) }.orEmpty().inAndCharged(rates)
        },
        months = months.map { range -> past.dated(range.from(), range.to()).inAndCharged(rates) },
    )
}

// The paid transactions dated from [from] to [to], out of one of the [accounts].
private suspend fun TransactionRepository.paid(accounts: Set<AccountId>, from: Instant, to: Instant) =
    findAllBetween(from, to).filter { it.settled && it.getFromAccount() in accounts }

// Those of these transactions dated from [from] to [to].
private fun List<Transaction>.dated(from: Instant, to: Instant): List<Transaction> =
    filter { !it.time.isBefore(from) && !it.time.isAfter(to) }

// What of these transactions came in, and what cards charged, in the base currency: neither a loan's money.
private suspend fun List<Transaction>.inAndCharged(rates: BaseCurrencyRates): InAndCharged {
    val counted = filter { it.metadata.loanId == null && it.metadata.loanRecordId == null }
    val charged = counted.filterIsInstance<Expense>().filter { it.metadata.creditCard != null }
    return InAndCharged(
        income = counted.filterIsInstance<Income>().sumOf { rates.inBase(it.value) },
        card = charged.sumOf { rates.inBase(it.value) },
    )
}
