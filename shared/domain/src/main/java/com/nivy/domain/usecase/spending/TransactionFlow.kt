package com.nivy.domain.usecase.spending

import com.nivy.base.time.TimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.domain.pure.data.PeriodMonth
import com.nivy.wallet.domain.pure.data.monthsBefore
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.RunwayMonths
import com.nivy.wallet.domain.pure.spending.runway
import com.nivy.wallet.domain.pure.spending.trackedWhole
import com.nivy.wallet.domain.pure.transaction.amountKind
import java.time.Instant
import java.time.LocalDate

/**
 * This transaction as a flow, in the base currency; null for a transfer, which stays within the
 * wallet, for one left out of the statistics, which no figure counts, and for an amount without a
 * rate to the base currency, which is left out rather than counted as one of nothing.
 */
suspend fun Transaction.toFlow(
    rates: BaseCurrencyRates,
    timeConverter: TimeConverter,
    categories: Map<CategoryId, Category>,
    accounts: Map<AccountId, Account> = emptyMap(),
): Flow? = if (metadata.leftOut) null else asFlow(rates, timeConverter, categories, accounts)

/**
 * The flow this transaction left out of the statistics would have been, as [toFlow] would count it
 * otherwise: what a figure says it left out. Null for any other transaction, and as [toFlow] has it.
 */
suspend fun Transaction.leftOutFlow(
    rates: BaseCurrencyRates,
    timeConverter: TimeConverter,
    categories: Map<CategoryId, Category>,
    accounts: Map<AccountId, Account> = emptyMap(),
): Flow? = if (metadata.leftOut) asFlow(rates, timeConverter, categories, accounts) else null

private suspend fun Transaction.asFlow(
    rates: BaseCurrencyRates,
    timeConverter: TimeConverter,
    categories: Map<CategoryId, Category>,
    accounts: Map<AccountId, Account>,
): Flow? {
    if (this is Transfer) return null
    val income = this is Income
    return rates.inBaseOrNull(getFromValue())?.let { amount ->
        Flow(
            amount = amount,
            income = income,
            day = with(timeConverter) { time.toLocalDate() },
            made = with(timeConverter) { (metadata.purchaseDateTime ?: time).toLocalDateTime() },
            title = title?.value,
            category = category?.let(categories::get),
            account = accounts[getFromAccount()],
            recurring = metadata.recurringRuleId != null,
            // A loan's money isn't a purchase.
            purchase = !income && metadata.loanId == null && metadata.loanRecordId == null,
            id = id,
            kind = amountKind,
        )
    }
}

/**
 * The transactions the stats screens count, from [from] to [to]: the paid ones, out of or into one
 * of the [accounts], which are those in the balance; none left out of the statistics.
 */
suspend fun TransactionRepository.paidBetween(from: Instant, to: Instant, accounts: Set<AccountId>): List<Transaction> =
    findAllBetween(from, to).filter { it.settled && it.getFromAccount() in accounts }.countedInStats()

/**
 * What went out in each of the [RunwayMonths] months before the one [today] is in, the latest first, for
 * the [runway]: every expense that counts in the statistics, of those [paid] in a month out of the accounts
 * in the balance. One begun before tracking did, on [trackedFrom], is left out ([trackedWhole]).
 */
suspend fun BaseCurrencyRates.monthlySpending(
    today: LocalDate,
    startDayOfMonth: Int,
    trackedFrom: LocalDate?,
    paid: suspend (PeriodMonth) -> List<Transaction>,
): List<Double> = monthsBefore(today, RunwayMonths, startDayOfMonth).reversed()
    .filter { trackedWhole(it.monthFirst, trackedFrom) }
    .map { month -> paid(month).countedInStats().filterIsInstance<Expense>().sumOf { inBase(it.value) } }

/**
 * What moves the [accounts]' balances from [from] to [to], each amount in the base currency with when:
 * a card's purchase on the day the card charges it.
 */
suspend fun TransactionRepository.balanceMoves(
    from: Instant,
    to: Instant,
    accounts: Collection<Account>,
    rates: BaseCurrencyRates,
): List<Pair<Instant, Double>> {
    val held = accounts.associateBy { it.id.value }
    return balanceChanges(from, to).mapNotNull { change ->
        held[change.accountId]?.let { change.time to rates.inBase(change.amount, it.asset) }
    }
}
