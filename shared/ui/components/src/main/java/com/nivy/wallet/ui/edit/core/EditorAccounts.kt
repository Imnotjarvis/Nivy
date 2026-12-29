package com.nivy.wallet.ui.edit.core

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.pickable
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.creditcard.defaultCreditCard
import com.nivy.ui.R
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * An editor's accounts: its item's own, with the card it's paid with, and those there are to choose from,
 * with what each holds and its cards. What they hold is read on [scope], after the editor shows: until
 * then they show without it.
 */
@Stable
open class EditorAccounts(
    private val accountRepository: AccountRepository,
    private val creditCardRepository: CreditCardRepository,
    private val shownBalances: ShownBalancesUseCase,
    private val scope: CoroutineScope,
) {
    /** What the item is paid from, or what an income is added to. */
    var account by mutableStateOf<Account?>(null)
        private set

    /** Where a transfer goes. */
    var toAccount by mutableStateOf<Account?>(null)

    /** The card it's paid with; null when it's paid from the account itself. */
    var creditCard by mutableStateOf<CreditCard?>(null)
        private set

    private var toChoose by mutableStateOf<List<Account>>(emptyList())
    private var creditCards by mutableStateOf<List<CreditCard>>(emptyList())
    private var balances by mutableStateOf<Map<AccountId, Double>>(emptyMap())
    private var reading: Job? = null

    /** The accounts to choose from, for an item of [type]. */
    @Composable
    fun choices(type: TransactionType): ImmutableList<AccountChoice> =
        remember(toChoose, balances, creditCards, type) { accountChoices(toChoose, balances, creditCards, type) }

    /** Reads every credit card, before an item is shown. */
    suspend fun readCreditCards(): List<CreditCard> = creditCardRepository.findAll().also { creditCards = it }

    /** Shows a saved item's [account], the one it goes to and its card, and those of [all] to choose from. */
    fun show(all: List<Account>, account: AccountId, toAccount: AccountId?, creditCard: CreditCardId?) {
        reading?.cancel()
        balances = emptyMap()
        this.account = all.find { it.id == account }
        this.toAccount = all.find { it.id == toAccount }
        this.creditCard = creditCards.find { it.id == creditCard }
        toChoose = all.toChoose()
    }

    /**
     * Shows a new item's, those of them it's opened with. Without an account, or on an archived one, it's on
     * the first there is; without one of that account's cards, it's paid as a new expense on it is.
     */
    fun showNew(all: List<Account>, type: TransactionType, account: UUID?, toAccount: UUID?, creditCard: UUID?) {
        val pickable = all.pickable().ifEmpty { all }
        val from = pickable.find { it.id.value == account } ?: pickable.first()
        val card = creditCards.find { it.id.value == creditCard && it.account == from.id }
            ?: defaultCreditCard(creditCards, from, type)
        show(all, from.id, pickable.find { it.id.value == toAccount }?.id, card?.id)
    }

    /** Why an item of [type] can't be saved on them, or null: a transfer goes to an account other than its own. */
    @StringRes
    fun refusal(type: TransactionType): Int? = when {
        type != TransactionType.TRANSFER -> null
        toAccount == null -> R.string.msg_select_account_to_transfer
        toAccount?.id == account?.id -> R.string.msg_source_account_destination_account_same_for_transfer
        else -> null
    }

    /** Reads the accounts and their cards again, once there's a new one. */
    suspend fun onAccountCreated() {
        toChoose = accountRepository.findAll().toChoose()
        readCreditCards()
        readBalances()
    }

    /** Reads what the accounts hold. */
    fun readBalances() {
        reading?.cancel()
        reading = scope.launch { balances = shownBalances.shownBalances(toChoose) }
    }

    /** Pays from [newAccount], with [newCard] if there's one. */
    open fun payWith(newAccount: Account, newCard: CreditCard?) {
        account = newAccount
        creditCard = newCard
    }

    /** Another [type] starts with its own default card, which only an expense has. */
    open fun changeType(type: TransactionType) {
        creditCard = account?.let { defaultCreditCard(creditCards, it, type) }
    }

    // An archived account isn't there to choose, unless it's the item's own, or every one is archived.
    private fun List<Account>.toChoose(): List<Account> =
        if (pickable().isEmpty()) this else pickable(listOf(account?.id, toAccount?.id))
}
