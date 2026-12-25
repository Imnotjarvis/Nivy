package com.nivy.transaction

import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.usecase.creditcard.defaultCreditCard
import com.nivy.navigation.EditTransactionScreen
import com.nivy.wallet.domain.pure.account.startingAccount
import java.util.UUID

/**
 * A new transaction's draft, on the screen's account or else the last one chosen, with the screen's
 * card or else the account's default one, and the title, the amount and the time it's filled in with.
 */
internal suspend fun newDraft(
    screen: EditTransactionScreen,
    accounts: List<Account>,
    allCreditCards: List<CreditCard>,
    appPreferences: AppPreferences,
): TransactionDraft {
    val accountId = defaultAccountId(
        screen = screen,
        accounts = accounts.filter { it.id.value != screen.toAccountId }.ifEmpty { accounts },
        appPreferences = appPreferences,
    )
    val card = screen.creditCardId?.let { id -> allCreditCards.find { it.id.value == id } }
        ?: accounts.find { it.id.value == accountId }?.let { defaultCreditCard(allCreditCards, it, screen.type) }
    return TransactionDraft(
        accountId = accountId,
        toAccountId = screen.toAccountId,
        categoryId = screen.categoryId,
        type = screen.type,
        amount = screen.amount ?: 0.0,
        toAmount = 0.0,
        title = screen.title,
        dateTime = screen.time,
        creditCardId = card?.id?.value,
    )
}

private suspend fun defaultAccountId(
    screen: EditTransactionScreen,
    accounts: List<Account>,
    appPreferences: AppPreferences,
): UUID {
    if (screen.accountId != null) {
        return screen.accountId!!
    }

    val lastSelectedId = appPreferences.lastSelectedAccountId()?.let { UUID.fromString(it) }
    // The editor opens only with accounts to choose from.
    return checkNotNull(accounts.startingAccount(lastSelectedId)).id.value
}
