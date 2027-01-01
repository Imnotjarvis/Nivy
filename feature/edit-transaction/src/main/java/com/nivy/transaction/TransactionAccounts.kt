package com.nivy.transaction

import androidx.compose.runtime.Stable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.creditcard.chargeShiftTo
import com.nivy.domain.usecase.creditcard.minChargeShift
import com.nivy.wallet.ui.edit.core.EditorAccounts
import kotlinx.coroutines.CoroutineScope
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The transaction's accounts, as every editor has its item's, with what only a transaction has: what another
 * card, type or move does to the day its card charges it, and what the accounts hold read again once a
 * change to it moves money.
 */
@Stable
internal class TransactionAccounts(
    accountRepository: AccountRepository,
    creditCardRepository: CreditCardRepository,
    shownBalances: ShownBalancesUseCase,
    scope: CoroutineScope,
) : EditorAccounts(accountRepository, creditCardRepository, shownBalances, scope) {
    // The transaction as it was when the balances were last read.
    private var inBalances: TransactionDraft? = null

    /** Shows [transaction]'s accounts and card, and those of [all] to choose from. */
    fun show(transaction: TransactionDraft, all: List<Account>) {
        inBalances = null
        show(
            all = all,
            account = AccountId(transaction.accountId),
            toAccount = transaction.toAccountId?.let(::AccountId),
            creditCard = transaction.creditCardId?.let(::CreditCardId),
        )
    }

    /**
     * Reads what the accounts hold, unless [transaction] counts in it as it did the last time: it's saved
     * with every letter of its title, which moves no money.
     */
    fun readBalances(transaction: TransactionDraft) {
        val counted = transaction.copy(title = null, description = null, categoryId = null, leftOut = false)
        if (counted == inBalances) return
        inBalances = counted
        readBalances()
    }

    /** [draft] paid from [newAccount], with [newCard] if there's one. */
    fun payWith(draft: TransactionDraft, newAccount: Account, newCard: CreditCard?): TransactionDraft {
        val sameCard = newCard?.id == creditCard?.id
        payWith(newAccount, newCard)
        val paid = draft.copy(accountId = newAccount.id.value, creditCardId = newCard?.id?.value)
        // A move counts from a card's usual charge date, so another card starts without one.
        return if (sameCard) paid else paid.copy(chargeShift = 0, chargedAt = null)
    }

    /** [draft] as one of another [type]. */
    fun changeType(draft: TransactionDraft, type: TransactionType): TransactionDraft {
        changeType(type)
        return draft.copy(type = type, creditCardId = creditCard?.id?.value, chargeShift = 0, chargedAt = null)
    }

    /**
     * [draft] with its card's charge moved by [months] from the day it's on, [from]. The move is kept when the
     * date of the [purchase] changes; one earlier than the purchase allows counts as the earliest.
     */
    fun moveCharge(draft: TransactionDraft, months: Int, from: LocalDate, purchase: LocalDateTime): TransactionDraft {
        val card = creditCard ?: return draft
        val moved = card.chargeShiftTo(from, purchase) + months
        return draft.copy(chargeShift = moved.coerceAtLeast(card.minChargeShift(purchase)), chargedAt = null)
    }
}
