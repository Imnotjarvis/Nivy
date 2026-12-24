package com.nivy.exchangerates

import com.nivy.wallet.utils.numberFormat
import kotlin.math.floor
import kotlin.math.log10

/**
 * [rate] as its row and its sheet write it, in the app's number format with 2 decimals at least: one set
 * [byHand] as it was typed, a downloaded one to 5 significant digits (1.7721, 0.000012346).
 */
internal fun rateText(rate: Double, byHand: Boolean): String {
    val decimals = if (byHand) {
        MaxRateDecimals
    } else {
        // The power of ten its first digit stands for: 0 in 1.7721, 2 in 163.21, -5 in 0.000012346.
        val first = floor(log10(rate)).toInt()
        (SignificantDigits - 1 - first).coerceIn(MinRateDecimals, MaxRateDecimals)
    }
    return numberFormat("#,##0.00" + "#".repeat(decimals - MinRateDecimals)).format(rate)
}

/** The most decimals a rate is typed or written with. */
internal const val MaxRateDecimals = 12

private const val MinRateDecimals = 2
private const val SignificantDigits = 5
