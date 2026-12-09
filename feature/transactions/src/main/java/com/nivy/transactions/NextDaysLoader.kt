package com.nivy.transactions

import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.temp.migration.getTransactionType
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.utils.nivyMinTime
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/**
 * Reads what's scheduled on an account for its page's [NextDays]: its planned payments not paid,
 * the transfers planned to it, and what's paid but dated after now, a card's charges on a day as
 * one. None of it depends on the period the page shows.
 */
class NextDaysLoader @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val creditCardRepository: CreditCardRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The [account]'s next days from its [balance] now, as its page has it, read off the main thread;
     * null for an account that has none ([hasNextDays]), or with nothing scheduled.
     */
    suspend fun load(account: Account, balance: Double): NextDays? {
        if (!hasNextDays(account.type)) return null
        return withContext(dispatchers.io) {
            val today = timeProvider.localDateNow()
            val end = with(timeConverter) { today.plusDays(NextDaysCount.toLong()).atStartOfDay().toUTC() }
            // Its own and the transfers planned to it, the overdue ones too.
            val due = transactionRepository.findAllDueToBetweenByAccount(nivyMinTime(), end, account.id)
            val planned = due.filterUpcoming(timeProvider).map { it.time to entry(account, it, it.time) }
            nextDays(
                currency = account.asset.code,
                today = today,
                balance = balance,
                scheduled = (planned + datedAhead(account, end)).sortedBy { it.first }.map { it.second },
                overdue = due.filterOverdue(timeProvider).map { entry(account, it, it.time) },
            )
        }
    }

    /**
     * What's paid and dated after now, to [end], each with when it comes: what the balance doesn't
     * have yet. A card's charges are one a day; a transfer paid with another account's card is in the
     * [account] from when it was made, as its balance counts it.
     */
    private suspend fun datedAhead(account: Account, end: Instant): List<Pair<Instant, NextDayEntry>> {
        val after = timeProvider.utcNow().plusMillis(1)
        val own = transactionRepository.findAllByAccountAndBetween(account.id, after, end).filter { it.settled }
        val received = transactionRepository.findAllToAccountAndBetween(account.id, after, end)
            .filter { it.settled && it is Transfer && it.toAccount == account.id }
        val cards = creditCardRepository.findByAccount(account.id).associateBy { it.id }
        val (charged, others) = own.partition { it !is Income && it.metadata.creditCard?.let(cards::get) != null }
        val charges = charged.groupBy { it.metadata.creditCard to it.time.localDate() }
            .mapNotNull { (cardAndDay, purchases) ->
                cards[cardAndDay.first]?.let { card -> purchases.first().time to charge(account, card, purchases) }
            }
        val transfersIn = received.map { transfer ->
            val made = transfer.metadata.purchaseDateTime ?: transfer.time
            made to entry(account, transfer, made)
        }
        return others.map { it.time to entry(account, it, it.time) } + transfersIn + charges
    }

    // A [card]'s [purchases] charged on one day, added up.
    private fun charge(account: Account, card: CreditCard, purchases: List<Transaction>) = NextDayEntry(
        day = purchases.first().time.localDate(),
        amount = purchases.sumOf { AccountValueFunctions.balance(it, account.id.value) }.toDouble(),
        title = card.name.value,
        type = TransactionType.EXPENSE,
        kind = NextDayKind.Card(purchases.size),
    )

    // The [transaction] as it moves the [account]'s balance, on the day of [time].
    private suspend fun entry(account: Account, transaction: Transaction, time: Instant): NextDayEntry {
        val transfer = transaction as? Transfer
        val out = transfer?.fromAccount == account.id
        val other = transfer?.let { if (out) it.toAccount else it.fromAccount }
            ?.let { accountRepository.findById(it) }
        return NextDayEntry(
            day = time.localDate(),
            amount = AccountValueFunctions.balance(transaction, account.id.value).toDouble(),
            title = transaction.title?.value
                ?: transaction.category?.let { categoryRepository.findById(it) }?.name?.value,
            type = transaction.getTransactionType(),
            kind = when {
                other != null -> NextDayKind.Transfer(other.name.value, out = out)
                transaction.settled -> NextDayKind.Entered
                else -> NextDayKind.Planned
            },
        )
    }

    private fun Instant.localDate() = with(timeConverter) { toLocalDate() }
}
