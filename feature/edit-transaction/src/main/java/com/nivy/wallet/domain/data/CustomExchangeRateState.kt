package com.nivy.wallet.domain.data

import androidx.compose.runtime.Immutable

@Immutable
data class CustomExchangeRateState(
    val showCard: Boolean = false,
    val toCurrencyCode: String? = null,
    val fromCurrencyCode: String? = null,
    // Null while there is no rate for the pair: the transfer can't be saved until one is entered.
    val exchangeRate: Double? = null,
    val convertedAmount: Double? = null,
    // The rate is only the one a transfer still to pay was planned at, as the day has none.
    val asPlanned: Boolean = false,
) {
    /** Whether a transfer needs a rate entered before it's paid or copied: it's never made at the planned one. */
    val needsRateToPay: Boolean get() = showCard && (exchangeRate == null || asPlanned)
}
