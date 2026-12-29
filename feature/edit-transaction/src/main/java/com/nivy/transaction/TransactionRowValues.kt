package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.wallet.domain.pure.transaction.transactionAmountKind
import com.nivy.wallet.ui.theme.modal.LoanAccountChange
import com.nivy.wallet.ui.theme.modal.workedOutAmount
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.rateText
import com.nivy.wallet.utils.unbroken

/**
 * A transfer's rate between two currencies, "1 EUR = 1.08 USD", to 5 significant digits as Exchange
 * rates writes one; "?" while there's none. On two lines, the second is "= 1.08 USD". Null when the
 * transfer has one currency, or isn't one.
 */
internal fun EditTransactionViewState.rateLabel(): String? {
    if (!isBetweenCurrencies) return null
    val to = customExchangeRateState.toCurrencyCode ?: currency
    val rate = customExchangeRateState.exchangeRate?.let { rateText(it, byHand = false) } ?: "?"
    return "1 $currency".unbroken() + " " + "= $rate $to".unbroken()
}

/**
 * What the other account receives of a transfer between two currencies, "108.00 USD": of the amount
 * being [typed] at its rate or, with none, of its own. It's [hidden] while that is, which it would tell.
 * Null for any other, and without a rate.
 */
internal fun EditTransactionViewState.receivedLabel(typed: Double?, hidden: Boolean): String? {
    if (!isBetweenCurrencies) return null
    val rate = customExchangeRateState
    val received = if (typed == null) rate.convertedAmount else rate.exchangeRate?.let { it * typed }
    return received?.let { workedOutAmount(it, rate.toCurrencyCode ?: currency, hidden) }
}

/**
 * What the transaction's amount is, to hide it by, as its row has it: by the type it has now, or mixed where
 * it tells a balance too, as the one a balance was adjusted with and the one a loan came to its account with.
 * Mixed too until it's read, as whether it's a loan's is known last.
 */
internal val EditTransactionViewState.amountKind: AmountKind
    get() {
        if (!loaded) return AmountKind.Mixed
        val isWholeLoan = displayLoanHelper.isLoan && !displayLoanHelper.isLoanRecord
        return transactionAmountKind(transactionType, initialTitle, isWholeLoan)
    }

/** What moving the loan, or the payment of one, this transaction is to [account], in another currency, does. */
internal fun EditTransactionViewState.loanAccountChange(account: Account, isAmountHidden: Boolean): LoanAccountChange {
    val loan = displayLoanHelper
    return LoanAccountChange(
        account = account,
        amount = amount,
        currency = currency,
        isAmountHidden = isAmountHidden,
        isPayment = loan.isLoanRecord,
        atRate = if (loan.isLoanRecord) {
            loan.currency != account.asset.code
        } else {
            loan.paymentCurrencies.any { it != account.asset.code }
        },
    )
}

/** Between two currencies, a transfer has a rate it's made at. */
internal val EditTransactionViewState.isBetweenCurrencies: Boolean
    get() = transactionType == TransactionType.TRANSFER && customExchangeRateState.showCard

/** When it was made shows, unless it's a payment to come. */
internal val EditTransactionViewState.showsDate: Boolean
    get() = dueDate == null || dateTime != null

/** A transaction without a date yet, and not planned, can be planned instead. */
internal val EditTransactionViewState.canBecomePlanned: Boolean
    get() = dueDate == null && dateTime == null
