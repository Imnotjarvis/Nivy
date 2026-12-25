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
 * has said what the app, or the card in a wallet, pays from.
 */
data class PaysFrom(val account: Account, val creditCard: CreditCard?, val guessed: Boolean) {
    /** What it's called: by the credit card's name when it's paid with one. */
    val name: String get() = (creditCard?.name ?: account.name).value
}

/** What says where a payment that [app] told of is paid from: its [card], once it has an account, else the app. */
internal fun List<PaymentSourceEntity>.sourceOf(app: String, card: String?): PaymentSourceEntity? {
    val chosen = find { it.kind == PaymentSourceEntity.App && it.id == app }
    val its = card?.let { digits -> find { it.kind == PaymentSourceEntity.Card && it.id == digits } }
    return if (chosen == null) null else its ?: chosen
}

/** The same, or null while it's a guess. */
internal fun List<PaymentSourceEntity>.knownSource(app: String, card: String?): PaymentSourceEntity? =
    sourceOf(app, card)?.takeUnless { it.isGuess(card) }

// A wallet's cards are any bank's, and a bank's own are its account's.
private fun PaymentSourceEntity.isGuess(card: String?) =
    guessed || kind == PaymentSourceEntity.App && card != null && isWallet(id)

/** Finds what the payments of an app, or of a card in its notifications, are paid from. */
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
        sources.sourceOf(app, card)?.let { find(it, guessed = it.isGuess(card)) }

    /** The [source]'s account and credit card as they are now, or null when the account is gone. */
    suspend fun find(source: PaymentSourceEntity, guessed: Boolean): PaysFrom? =
        find(AccountId(source.accountId), source.creditCardId?.let(::CreditCardId))?.copy(guessed = guessed)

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
