package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.pickable
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.defaultCreditCard
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject

/**
 * What a payment is paid from: an [account], or that account's [creditCard]. It's [guessed] while nobody
 * has said what the app, or the card in a wallet, pays from. [ofWallet] is the account given to a wallet,
 * whose cards can be any bank's: its payments start there, until the bank tells of them too.
 */
data class PaysFrom(
    val account: Account,
    val creditCard: CreditCard?,
    val guessed: Boolean,
    val ofWallet: Boolean = false,
) {
    /** What it's called: by the credit card's name when it's paid with one. */
    val name: String get() = (creditCard?.name ?: account.name).value

    /** Whether it can't be paid from another account. */
    val isCertain: Boolean get() = !guessed && !ofWallet
}

/** An [app] that told of a payment, and the last digits of the [card] it showed. */
internal data class ToldBy(val app: String, val card: String?)

// What a payment is paid from, by who says so: each is surer than the ones before.
private enum class Says { Wallet, CardByItsBank, NewBank, Bank, Card }

private val PaymentSourceEntity.says: Says
    get() = when {
        kind == PaymentSourceEntity.Card -> if (guessed) Says.CardByItsBank else Says.Card
        isWallet(id) -> Says.Wallet
        else -> if (guessed) Says.NewBank else Says.Bank
    }

/** Whether it's what its payments are paid from for certain: a person said so, and not of a wallet. */
internal val PaymentSourceEntity.isCertain: Boolean get() = says >= Says.Bank

/** Whether both are of the same app, or of the same card. */
internal fun PaymentSourceEntity.isOf(other: PaymentSourceEntity): Boolean = kind == other.kind && id == other.id

/**
 * What says where a payment that these apps [told] of is paid from: the card, once a person has given it an
 * account, else the bank's app, else what the bank said of that card before, else the wallet. When the bank's
 * app is on the same account as the wallet, and only the wallet on a credit card of it, it's that one.
 */
internal fun List<PaymentSourceEntity>.sourceOf(told: List<ToldBy>): PaymentSourceEntity? {
    val all = told.flatMap { sourcesOf(it) }
    val surest = all.maxByOrNull { it.says }
    if (surest == null || surest.creditCardId != null || surest.says == Says.Card) return surest
    val onCreditCard = all.find { it.creditCardId != null && !it.guessed && it.accountId == surest.accountId }
    return surest.copy(creditCardId = onCreditCard?.creditCardId)
}

/** The same for a payment that one app told of, or null when that isn't certain. */
internal fun List<PaymentSourceEntity>.certainSourceOf(told: ToldBy): PaymentSourceEntity? =
    sourceOf(listOf(told))?.takeIf { it.isCertain }

private fun List<PaymentSourceEntity>.sourcesOf(told: ToldBy): List<PaymentSourceEntity> {
    val app = find { it.kind == PaymentSourceEntity.App && it.id == told.app } ?: return emptyList()
    val card = find { it.kind == PaymentSourceEntity.Card && it.id == told.card }
    return listOfNotNull(card, app)
}

/** Finds what payments are paid from, by the apps that told of them and the cards those showed. */
class PaysFromUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val creditCardRepository: CreditCardRepository,
    private val transactionRepository: TransactionRepository,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * What a payment that [app] told of, with [card]'s last digits, is paid from, as the [sources] say.
     * Null when the app isn't one of them, or its account is gone.
     */
    suspend fun find(sources: List<PaymentSourceEntity>, app: String, card: String?): PaysFrom? =
        find(sources, listOf(ToldBy(app, card)))

    /** The same for a payment that several apps [told] of. */
    internal suspend fun find(sources: List<PaymentSourceEntity>, told: List<ToldBy>): PaysFrom? {
        val source = sources.sourceOf(told) ?: return null
        val from = find(AccountId(source.accountId), source.creditCardId?.let(::CreditCardId))
        return when {
            from != null -> {
                val ofWallet = source.says == Says.Wallet
                // Nobody has said what the card that a wallet shows pays from.
                val guessed = source.guessed || ofWallet && told.any { it.card != null }
                from.copy(guessed = guessed, ofWallet = ofWallet)
            }

            // The account that a card's bank said is gone: it's as if it had said nothing.
            source.says == Says.CardByItsBank -> find(sources.filterNot { it.isOf(source) }, told)
            else -> null
        }
    }

    /** The [account] and its [creditCard] as they are now, or null when the account is gone. */
    suspend fun find(account: AccountId, creditCard: CreditCardId?): PaysFrom? =
        accountRepository.findById(account)?.let { its ->
            val card = creditCard?.let { creditCardRepository.findById(it) }
            PaysFrom(its, card?.takeIf { it.account == account }, guessed = false)
        }

    /**
     * What a newly chosen app starts with: the account with the most expenses over the last 12 months,
     * else the first in the person's order, with its own card when it's a credit card account. Null
     * without accounts.
     */
    suspend fun usual(): PaysFrom? = withContext(dispatchers.io) {
        val now = timeProvider.utcNow()
        val expenses = transactionRepository.findAllBetween(now - ExpensesOver, now)
            .filterIsInstance<Expense>()
            .groupingBy { it.account }.eachCount()
        accountRepository.findAll().pickable().maxByOrNull { expenses[it.id] ?: 0 }?.let { account ->
            val card = defaultCreditCard(creditCardRepository.findAll(), account, TransactionType.EXPENSE)
            PaysFrom(account, card, guessed = true)
        }
    }

    private companion object {
        val ExpensesOver: Duration = Duration.ofDays(365)
    }
}
