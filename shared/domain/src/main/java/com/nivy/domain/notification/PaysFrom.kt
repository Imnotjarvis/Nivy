package com.nivy.domain.notification

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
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
import java.util.UUID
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

    /** The account a payment is put on, while that's a guess. */
    val guess: UUID? get() = account.id.value.takeIf { guessed }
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
     * What a payment that these apps [told] of is paid from, as the [sources] say. Null when no app is one of
     * them, or its account is gone.
     */
    internal suspend fun find(sources: Sources, told: List<ToldBy>): PaysFrom? {
        val said = sources.surestOf(told) ?: return null
        val from = find(AccountId(said.source.accountId), said.source.creditCardId?.let(::CreditCardId))
        return when {
            from != null -> from.copy(
                creditCard = from.creditCardAs(said.isCredit),
                guessed = said.by.guessed,
                ofWallet = said.by.ofWallet,
            )

            // The account of the bank that told of the card is gone.
            said.by == Says.CardsBank -> find(sources.asGiven, told)
            else -> null
        }
    }

    // The credit card it's paid with, once the card was called one, or a debit one: the one it had, else the
    // account's only one. A credit card account has nothing else to pay with.
    private suspend fun PaysFrom.creditCardAs(isCredit: Boolean?): CreditCard? = when (isCredit) {
        true -> creditCard ?: creditCardRepository.findAll().singleOrNull { it.account == account.id }
        false -> creditCard.takeIf { account.type == AccountType.CREDIT_CARD }
        null -> creditCard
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
