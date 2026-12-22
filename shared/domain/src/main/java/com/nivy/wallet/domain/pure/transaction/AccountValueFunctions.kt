package com.nivy.wallet.domain.pure.transaction

import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import java.math.BigDecimal
import java.util.UUID

/**
 * What a transaction does to an account: its [balance], and the income, expenses and transfers in and
 * out the statistics count, for which a transaction left out of them counts for nothing.
 */
object AccountValueFunctions {
    fun balance(
        transaction: Transaction,
        accountId: UUID
    ): BigDecimal = with(transaction) {
        when (this) {
            is Transfer -> handleTransfer(accountId)
            is Expense -> amount().negate()
            is Income -> amount()
        }
    }

    // Out of the account, or into it. A transfer to its own account can't be read (TransactionMapper).
    private fun Transfer.handleTransfer(accountId: UUID): BigDecimal = when (accountId) {
        fromAccount.value -> amount().negate()
        toAccount.value -> toValue.amount.value.toBigDecimal()
        else -> BigDecimal.ZERO
    }

    fun income(
        transaction: Transaction,
        accountId: UUID
    ): BigDecimal = with(transaction) {
        if (!metadata.leftOut && this.getFromAccount().value == accountId && this is Income) {
            amount()
        } else {
            BigDecimal.ZERO
        }
    }

    fun transferIncome(
        transaction: Transaction,
        accountId: UUID
    ): BigDecimal = with(transaction) {
        if (!metadata.leftOut && this is Transfer && this.toAccount.value == accountId) {
            this.toValue.amount.value.toBigDecimal()
        } else {
            BigDecimal.ZERO
        }
    }

    fun expense(
        transaction: Transaction,
        accountId: UUID
    ): BigDecimal = with(transaction) {
        if (!metadata.leftOut && this.getFromAccount().value == accountId && this is Expense) {
            amount()
        } else {
            BigDecimal.ZERO
        }
    }

    fun transferExpense(
        transaction: Transaction,
        accountId: UUID
    ): BigDecimal = with(transaction) {
        if (!metadata.leftOut && this.getFromAccount().value == accountId && this is Transfer) {
            amount()
        } else {
            BigDecimal.ZERO
        }
    }

    private fun Transaction.amount(): BigDecimal = getFromValue().amount.value.toBigDecimal()
}
