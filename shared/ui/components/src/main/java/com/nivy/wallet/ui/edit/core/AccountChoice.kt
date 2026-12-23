package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.domain.usecase.creditcard.accountCreditCards
import com.nivy.domain.usecase.creditcard.defaultCreditCard
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate

/**
 * An account to choose on the [AccountSheet].
 *
 * @property balance what it holds, in its currency; null while that isn't known, or hidden.
 * @property cards its credit cards, to pay with instead.
 * @property ownCard the card a new expense on it is paid with: a credit card account's own.
 */
@Immutable
data class AccountChoice(
    val account: Account,
    val balance: Double? = null,
    val cards: ImmutableList<CreditCard> = persistentListOf(),
    val ownCard: CreditCard? = null,
)

/** When the card a transaction is paid with charges it, and whether that can be a month earlier. */
@Immutable
data class CardCharge(val day: LocalDate, val canMoveEarlier: Boolean)

/**
 * The [accounts] to choose from for an item of [type], each with what [balances] has of it and those of
 * [creditCards] it can be paid with: an income has none.
 */
fun accountChoices(
    accounts: List<Account>,
    balances: Map<AccountId, Double>,
    creditCards: List<CreditCard>,
    type: TransactionType,
): ImmutableList<AccountChoice> = accounts.map { account ->
    AccountChoice(
        account = account,
        balance = balances[account.id],
        cards = accountCreditCards(type, creditCards, account),
        ownCard = defaultCreditCard(creditCards, account, type),
    )
}.toImmutableList()

/** These accounts without their cards, as a transfer goes to an account itself. */
internal fun ImmutableList<AccountChoice>.withoutCards(): ImmutableList<AccountChoice> =
    map { it.copy(cards = persistentListOf(), ownCard = null) }.toImmutableList()
