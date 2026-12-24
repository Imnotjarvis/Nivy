package com.nivy.wallet.ui.component.amount

import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.numberFormat
import java.math.RoundingMode

/**
 * What an amount that's typed can be: of [currency], empty for a rate or a count, with as many as
 * [decimals], and below zero or not.
 */
class AmountRules(
    val currency: String,
    val decimals: Int = 2,
    val canBeBelowZero: Boolean = false,
    /** How a number that isn't typed is written: the one it opens on, and what a sum comes to. */
    val asText: (Double) -> String = { it.formatAmount(currency, decimals) },
) {
    /** Crypto has decimals whatever [decimals] says, as `formatInputAmount` lets them in. */
    val takesDecimals: Boolean
        get() = decimals > 0 || NivyCurrency.fromCode(currency)?.isCrypto == true
}

/**
 * As the app writes an amount of [currency] or, without one, as a rate is written: with the decimals
 * it has up to [decimals], and 2 at least where it can have them. Never hidden: it's what's being typed.
 */
internal fun Double.formatAmount(currency: String, decimals: Int): String =
    if (currency.isNotEmpty()) {
        formatAlways(currency)
    } else {
        numberFormat("#,##0").apply {
            minimumFractionDigits = minOf(decimals, 2)
            maximumFractionDigits = decimals
        }
            // Rounded before it's written: a number too small to show would be -0.00.
            .format(toBigDecimal().setScale(decimals, RoundingMode.HALF_UP))
    }
