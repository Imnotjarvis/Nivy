package com.nivy.wallet.data

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf

/** The loan a transaction is of, or is a payment of: its name, its [currency] and those of its payments. */
@Immutable
data class EditTransactionDisplayLoan(
    val isLoan: Boolean = false,
    val isLoanRecord: Boolean = false,
    val loanName: String? = null,
    val currency: String? = null,
    val paymentCurrencies: ImmutableSet<String> = persistentSetOf(),
)
