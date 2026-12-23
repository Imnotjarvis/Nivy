package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.pickable
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.creditcard.defaultCreditCard
import com.nivy.domain.usecase.creditcard.minChargeShift
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.accountChoices
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * The editor's accounts: the transaction's own, with the card it's paid with and how its charge is moved,
 * and those there are to choose from, with what each holds and its cards. What they hold is read on
 * [scope], after the editor shows: until then, and while it's hidden, they show without it.
 */
@Stable
internal class EditorAccounts(
    private val accountRepository: AccountRepository,
    private val creditCardRepository: CreditCardRepository,
    private val shownBalances: ShownBalancesUseCase,
    private val scope: CoroutineScope,
) {
    /** What it's paid from, or what an income is added to. */
    var account by mutableStateOf<Account?>(null)
        private set

    /** Where a transfer goes. */
    var toAccount by mutableStateOf<Account?>(null)

    /** The card it's paid with; null when it's paid from the account itself. */
    var creditCard by mutableStateOf<CreditCard?>(null)
        private set

    /** How many months the card's charge is moved from the day it would fall on. */
    var chargeShift by mutableIntStateOf(0)
        private set

    private var toChoose by mutableStateOf<List<Account>>(emptyList())
    private var creditCards by mutableStateOf<List<CreditCard>>(emptyList())
    private var balances by mutableStateOf<Map<AccountId, Double>>(emptyMap())

    // The transaction as it was when the balances were last read.
    private var inBalances: TransactionDraft? = null
    private var reading: Job? = null

    /** The accounts to choose from, for a transaction of [type]. */
    @Composable
    fun choices(type: TransactionType): ImmutableList<AccountChoice> =
        remember(toChoose, balances, creditCards, type) { accountChoices(toChoose, balances, creditCards, type) }

    /** Reads every credit card, for a new transaction's draft too. */
    suspend fun readCreditCards(): List<CreditCard> = creditCardRepository.findAll().also { creditCards = it }

    /** Shows [transaction]'s accounts and card, and those of [all] to choose from. */
    suspend fun show(transaction: TransactionDraft, all: List<Account>) {
        reading?.cancel()
        inBalances = null
        balances = emptyMap()
        toChoose = all.pickable(listOf(AccountId(transaction.accountId), transaction.toAccountId?.let(::AccountId)))
        chargeShift = transaction.chargeShift
        creditCard = creditCards.find { it.id.value == transaction.creditCardId }
        account = accountRepository.findById(AccountId(transaction.accountId))!!
        toAccount = transaction.toAccountId?.let { accountRepository.findById(AccountId(it)) }
    }

    /** Reads the accounts and their cards again, once there's a new one. */
    suspend fun onAccountCreated() {
        toChoose = accountRepository.findAll().pickable(listOf(account?.id, toAccount?.id))
        readCreditCards()
        readBalances()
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

    private fun readBalances() {
        reading?.cancel()
        reading = scope.launch { balances = shownBalances.shownBalances(toChoose) }
    }

    /** Pays from [newAccount], with [newCard] if there's one. */
    fun payWith(newAccount: Account, newCard: CreditCard?) {
        account = newAccount
        // A move counts from a card's usual charge date, so another card starts without one.
        if (newCard?.id != creditCard?.id) chargeShift = 0
        creditCard = newCard
    }

    /** Another [type] starts with its own default card, which only an expense has. */
    fun changeType(type: TransactionType) {
        creditCard = account?.let { defaultCreditCard(creditCards, it, type) }
        chargeShift = 0
    }

    /**
     * Moves the card's charge by [months]; false without a card. The move is kept when the date of the
     * [purchase] changes; one earlier than the purchase allows counts as the earliest.
     */
    fun moveCharge(months: Int, purchase: LocalDateTime): Boolean {
        val earliest = creditCard?.minChargeShift(purchase) ?: return false
        chargeShift = (chargeShift.coerceAtLeast(earliest) + months).coerceAtLeast(earliest)
        return true
    }

    /** [draft] paid as it's chosen here. */
    fun payFor(draft: TransactionDraft): TransactionDraft = draft.copy(
        accountId = account?.id?.value ?: draft.accountId,
        creditCardId = creditCard?.id?.value,
        chargeShift = chargeShift,
    )
}
