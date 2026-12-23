package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import javax.inject.Inject

/** Sums planned payment rules in one currency. */
class PlannedPaymentAmountsUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val exchangeUseCase: ExchangeUseCase,
) {
    /** The sum of the rules' amounts. */
    suspend fun total(rules: List<PlannedPaymentRule>, currency: AssetCode): Double =
        rules.sumOf { amountIn(it, currency) }

    /** What the rules bring in or cost per month: each recurring rule's amount spread over a month. */
    suspend fun monthlyTotal(rules: List<PlannedPaymentRule>, currency: AssetCode): Double =
        rules.sumOf { it.monthlyAmount(amountIn(it, currency)) }

    /**
     * Without a rate, the amount is left out (counts as 0), as in every other total. Without its
     * account, it's taken to be in [currency], as it always has.
     */
    private suspend fun amountIn(rule: PlannedPaymentRule, currency: AssetCode): Double {
        val asset = accountRepository.findById(rule.account)?.asset ?: return rule.amount.value
        return exchangeUseCase.convert(PositiveValue(rule.amount, asset), to = currency)
            .getOrNull()?.amount?.value ?: 0.0
    }
}

/**
 * What the rule brings in or costs per month: its [amount], its own unless given, as in another
 * currency, spread over a month. A one-time rule's is the whole amount.
 */
fun PlannedPaymentRule.monthlyAmount(amount: Double = this.amount.value): Double {
    val interval = interval ?: return amount
    val n = interval.n.value
    return when (interval.type) {
        IntervalType.DAY -> amount * AvgDaysInMonth / n
        IntervalType.WEEK -> amount * AvgDaysInMonth / DaysInWeek / n
        IntervalType.MONTH -> amount / n
        IntervalType.YEAR -> amount / (MonthsInYear * n)
    }
}

private const val AvgDaysInMonth = 30.436875
private const val DaysInWeek = 7
private const val MonthsInYear = 12
