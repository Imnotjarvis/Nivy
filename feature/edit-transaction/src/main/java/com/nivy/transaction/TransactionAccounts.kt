package com.nivy.transaction

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The transaction's accounts, as every editor has its item's, with what only a transaction has: how its
 * card's charge is moved, and what the accounts hold read again once a change to it moves money.
 */
@Stable
internal class TransactionAccounts(
    accountRepository: AccountRepository,
    creditCardRepository: CreditCardRepository,
    shownBalances: ShownBalancesUseCase,
    scope: CoroutineScope,
) : EditorAccounts(accountRepository, creditCardRepository, shownBalances, scope) {
    /** How many months the card's charge is moved from the day it would fall on. */
    var chargeShift by mutableIntStateOf(0)
        private set

    /** When its card charges it, as it was saved; null once a change has the card's days as they are now date it. */
    var chargedAt by mutableStateOf<Instant?>(null)
        private set

    // The transaction as it was when the balances were last read.
    private var inBalances: TransactionDraft? = null

    /** Shows [transaction]'s accounts and card, and those of [all] to choose from. */
    fun show(transaction: TransactionDraft, all: List<Account>) {
        inBalances = null
        chargeShift = transaction.chargeShift
        chargedAt = transaction.chargedAt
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

    override fun payWith(newAccount: Account, newCard: CreditCard?) {
        // A move counts from a card's usual charge date, so another card starts without one.
        if (newCard?.id != creditCard?.id) {
            chargeShift = 0
            chargedAt = null
        }
        super.payWith(newAccount, newCard)
    }

    override fun changeType(type: TransactionType) {
        super.changeType(type)
        chargeShift = 0
        chargedAt = null
    }

    /** It's made at another time, charged at [chargedAt], or, without one, by the card's days as they are now. */
    fun changeDate(chargedAt: Instant?) {
        this.chargedAt = chargedAt
    }

    /**
     * Moves the card's charge by [months] from the day it's on, [from]. The move is kept when the date of the
     * [purchase] changes; one earlier than the purchase allows counts as the earliest.
     */
    fun moveCharge(months: Int, from: LocalDate, purchase: LocalDateTime) {
        val card = creditCard ?: return
        chargeShift = (card.chargeShiftTo(from, purchase) + months).coerceAtLeast(card.minChargeShift(purchase))
        chargedAt = null
    }

    /** [draft] paid as it's chosen here. */
    fun payFor(draft: TransactionDraft): TransactionDraft = draft.copy(
        accountId = account?.id?.value ?: draft.accountId,
        creditCardId = creditCard?.id?.value,
        chargeShift = chargeShift,
        chargedAt = chargedAt,
    )
}
