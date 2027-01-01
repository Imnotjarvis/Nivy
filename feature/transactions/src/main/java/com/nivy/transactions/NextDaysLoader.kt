package com.nivy.transactions

import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.base.time.startOf
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getTransactionType
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.domain.pure.transaction.amountKind
import com.nivy.wallet.domain.pure.transaction.startOfToday
import com.nivy.wallet.utils.nivyMinTime
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/**
 * Reads what's scheduled on an account for its page's [NextDays]: its planned payments not paid, one
 * on a card on the day the card charges it, the transfers planned to it, and what's paid but dated
 * after now, a card's charges on a day as one. None of it depends on the period the page shows.
 */
class NextDaysLoader @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val creditCardRepository: CreditCardRepository,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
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
            val end = timeConverter.startOf(today.plusDays(NextDaysCount.toLong()))
            // Its own and the transfers planned to it, the overdue ones too, each with when it moves the
            // balance: a card's own payment when the card charges it, a transfer in when it's due.
            val unpaid = transactionRepository.findAllDueToBetweenByAccount(nivyMinTime(), end, account.id)
                .filter { !it.settled }
            val (overdue, planned) = creditCardChargeUseCase.oncePaid(unpaid)
                .map { (if (it.isTo(account)) it.made() else it.time) to it }
                .partition { (time, _) -> time.isBefore(startOfToday(timeProvider)) }
            val cards = creditCardRepository.findByAccount(account.id).associateBy { it.id }
            val ahead = planned.map { (time, payment) ->
                time to entry(account, payment, time).copy(card = payment.chargedBy(cards)?.name?.value)
            }
            nextDays(
                currency = account.asset.code,
                today = today,
                balance = balance,
                scheduled = (ahead + datedAhead(account, cards, end)).sortedBy { it.first }.map { it.second },
                overdue = overdue.map { (_, payment) -> entry(account, payment, payment.made()) },
            )
        }
    }

    /**
     * What's paid and dated after now, to [end], each with when it comes: what the balance doesn't
     * have yet. The charges of each of its [cards] are one a day; a transfer paid with another account's
     * card is in the [account] from when it was made, as its balance counts it.
     */
    private suspend fun datedAhead(
        account: Account,
        cards: Map<CreditCardId, CreditCard>,
        end: Instant,
    ): List<Pair<Instant, NextDayEntry>> {
        val after = timeProvider.utcNow().plusMillis(1)
        val own = transactionRepository.findAllByAccountAndBetween(account.id, after, end).filter { it.settled }
        val received = transactionRepository.findAllToAccountAndBetween(account.id, after, end)
            .filter { it.settled && it.isTo(account) }
        val (charged, others) = own.partition { it.chargedBy(cards) != null }
        val charges = charged.groupBy { it.metadata.creditCard to it.time.localDate(timeConverter) }
            .mapNotNull { (cardAndDay, purchases) ->
                cards[cardAndDay.first]?.let { card -> purchases.first().time to charge(account, card, purchases) }
            }
        val transfersIn = received.map { it.made() to entry(account, it, it.made()) }
        return others.map { it.time to entry(account, it, it.time) } + transfersIn + charges
    }

    // A [card]'s [purchases] charged on one day, added up.
    private fun charge(account: Account, card: CreditCard, purchases: List<Transaction>) = NextDayEntry(
        day = purchases.first().time.localDate(timeConverter),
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
            day = time.localDate(timeConverter),
            amount = AccountValueFunctions.balance(transaction, account.id.value).toDouble(),
            title = transaction.title?.value
                ?: transaction.category?.let { categoryRepository.findById(it) }?.name?.value,
            type = transaction.getTransactionType(),
            kind = when {
                other != null -> NextDayKind.Transfer(other.name.value, out = out)
                transaction.settled -> NextDayKind.Entered
                else -> NextDayKind.Planned
            },
            amountKind = transaction.amountKind,
        )
    }

    // The one of an account's [cards] that charges it; null when none does.
    private fun Transaction.chargedBy(cards: Map<CreditCardId, CreditCard>): CreditCard? =
        metadata.creditCard?.takeIf { this !is Income }?.let(cards::get)

    private fun Transaction.isTo(account: Account) = this is Transfer && toAccount == account.id

    // When it was made, or is due: a card charges it later.
    private fun Transaction.made(): Instant = metadata.purchaseDateTime ?: time
}
