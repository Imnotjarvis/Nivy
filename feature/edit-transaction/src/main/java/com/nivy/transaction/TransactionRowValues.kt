package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatDecimals
import com.nivy.wallet.utils.unbroken

/**
 * A transfer's rate between two currencies, "1 EUR = 1.08 USD", in as many decimals as the other
 * currency has; "?" while there's none. On two lines, the second is "= 1.08 USD". Null when the
 * transfer has one currency, or isn't one.
 */
internal fun EditTransactionViewState.rateLabel(): String? {
    if (!isBetweenCurrencies) return null
    val to = customExchangeRateState.toCurrencyCode ?: currency
    val rate = customExchangeRateState.exchangeRate?.formatDecimals(NivyCurrency.getDecimalPlaces(to)) ?: "?"
    return "1 $currency".unbroken() + " " + "= $rate $to".unbroken()
}

/**
 * What the other account receives of a transfer between two currencies, "108.00 USD": of the amount
 * being [typed] at its rate or, with none, of its own. Null for any other, and without a rate.
 */
internal fun EditTransactionViewState.receivedLabel(typed: Double?): String? {
    if (!isBetweenCurrencies) return null
    val rate = customExchangeRateState
    val received = if (typed == null) rate.convertedAmount else rate.exchangeRate?.let { it * typed }
    return received?.let { amountAndCode(it, rate.toCurrencyCode ?: currency) }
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
