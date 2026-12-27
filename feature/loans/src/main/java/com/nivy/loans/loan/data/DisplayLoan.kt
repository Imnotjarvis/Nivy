package com.nivy.loans.loan.data

import com.nivy.data.model.Loan

/**
 * A loan as the list shows it: its [loanTotalAmount] and the [amountPaid] back of it, in its
 * account's [currencyCode], the share paid, [percentPaid], and whether it's [paidOff].
 */
data class DisplayLoan(
    val loan: Loan,
    val loanTotalAmount: Double,
    val amountPaid: Double,
    val currencyCode: String,
    val percentPaid: Double = 0.0,
    val paidOff: Boolean = false,
)
