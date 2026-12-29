package com.nivy.wallet.domain.logic

import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.ui.R

/**
 * Has [show] say which rates are missing and where to add them: the same words wherever a loan, a payment
 * or their account can't be saved.
 */
suspend fun NoLoanExchangeRate.sayWhy(show: suspend (message: Int, args: Array<out Any>) -> Unit) = show(
    if (missing.size == 1) R.string.msg_no_loan_exchange_rate else R.string.msg_no_loan_exchange_rates,
    missing.map { it.code }.toTypedArray(),
)
