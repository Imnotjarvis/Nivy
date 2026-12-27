package com.nivy.domain.usecase.creditcard

import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.utils.nivyMaxTime
import javax.inject.Inject

/** Saves an account's credit cards, as its dialog has them. */
class AccountCardsUseCase @Inject constructor(
    private val creditCardRepository: CreditCardRepository,
    private val transactionRepository: TransactionRepository,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
    private val timeProvider: TimeProvider,
    private val databaseTransaction: DatabaseTransaction,
) {
    /**
     * Saves the [cards] of [accountId], and deletes the ones it had that aren't among them. What a card whose
     * charge or closing day changed hasn't charged yet is dated again by its new days, moved as the person
     * moved it, as its page says: a day gone by too, which charges it at once. What it charged already stays.
     */
    suspend fun save(accountId: AccountId, cards: List<CreditCard>) {
        // One database transaction: the purchases are never left on days their card no longer has.
        databaseTransaction.run {
            val before = creditCardRepository.findByAccount(accountId).associateBy { it.id }
            creditCardRepository.saveAccountCards(accountId, cards)
            val changed = cards.filter { card -> before[card.id]?.hasDaysOf(card) == false }.map { it.id }.toSet()
            if (changed.isNotEmpty()) {
                val uncharged = transactionRepository
                    .findAllBetween(timeProvider.utcNow().plusMillis(1), nivyMaxTime())
                    .filter { it.metadata.creditCard in changed }
                transactionRepository.saveMany(uncharged.map { creditCardChargeUseCase.dated(it) })
            }
        }
    }

    private fun CreditCard.hasDaysOf(other: CreditCard): Boolean =
        chargeDay == other.chargeDay && statementClosingDay == other.statementClosingDay
}
