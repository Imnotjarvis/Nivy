package com.nivy.domain.usecase.spending

import com.nivy.base.time.TimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.domain.pure.spending.Flow
import java.time.Instant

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
 * What's still due by [to] as the balance after planned payments counts it: from [monthStart], the
 * running month's start, overdue too; nothing by a day that's over, before [startOfToday]. A range up
 * to now ends today: asked a moment later, what's due by its end is the same.
 */
suspend fun TransactionRepository.dueBy(to: Instant, monthStart: Instant, startOfToday: Instant): List<Transaction> =
    if (to.isBefore(startOfToday)) emptyList() else findAllDueToBetween(monthStart, to).filter { !it.settled }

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
