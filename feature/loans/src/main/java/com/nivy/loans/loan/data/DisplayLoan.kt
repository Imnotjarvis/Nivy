package com.nivy.loans.loan.data

import com.nivy.data.model.Loan
import com.nivy.wallet.utils.getDefaultFIATCurrency
import com.nivy.wallet.domain.data.Reorderable

/**
 * A loan as the list shows it: its [loanTotalAmount] and the [amountPaid] back of it, in its
 * account's [currencyCode], the share paid, [percentPaid], and whether it's [paidOff].
 */
data class DisplayLoan(
    val loan: Loan,
    val loanTotalAmount: Double,
    val amountPaid: Double,
    val currencyCode: String? = getDefaultFIATCurrency().currencyCode,
    val percentPaid: Double = 0.0,
    val paidOff: Boolean = false,
) : Reorderable {
    override fun getItemOrderNum(): Double {
        return loan.orderNum
    }

    override fun withNewOrderNum(newOrderNum: Double): Reorderable {
        return this.copy(
            loan = loan.copy(
                orderNum = newOrderNum
            )
        )
    }
}
