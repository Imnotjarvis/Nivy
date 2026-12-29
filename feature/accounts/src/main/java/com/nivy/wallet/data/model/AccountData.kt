package com.nivy.wallet.data.model

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.ImmutableList

/**
 * @property creditCards the account's credit cards, with what each owes.
 * @property gain for an investment account with a value entered, how much its value is above (or
 * below) the money put in, which is [balance] less it.
 * @property cash of that money, what isn't invested, when the last value has some cash.
 * @property expensesKind what the month's expenses are, to hide them by, and [incomeKind] its income.
 */
@Immutable
data class AccountData(
    val account: Account,
    val balance: Double,
    val balanceBaseCurrency: Double?,
    val monthlyExpenses: Double,
    val monthlyIncome: Double,
    val creditCards: ImmutableList<CreditCardUse>,
    val gain: Double? = null,
    val cash: Double? = null,
    val expensesKind: AmountKind = AmountKind.Spending,
    val incomeKind: AmountKind = AmountKind.Income,
)

/** What a credit [card] owes: the purchases it hasn't charged yet, in its account's currency. */
@Immutable
data class CreditCardUse(
    val card: CreditCard,
    val used: Double,
)
