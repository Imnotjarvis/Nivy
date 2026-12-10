package com.nivy.wallet.ui.component

import kotlin.math.roundToInt

/**
 * How likely [count] of a simulation's [total] runs is, as the forecasts write it: a whole percent,
 * a half rounded up, as "13%". A simulation can promise neither end, so a count that rounds to 0%,
 * or none, is "under 1%", and one that rounds to 100%, or all of them, "over 99%". [capitalized],
 * it starts a sentence: "Under 1%".
 */
fun likelihood(count: Int, total: Int, capitalized: Boolean = false): String {
    val percent = if (total > 0) (count * Hundred / total).roundToInt() else 0
    val text = when {
        percent < 1 -> "under 1%"
        percent > MostSaid -> "over $MostSaid%"
        else -> "$percent%"
    }
    return if (capitalized) text.replaceFirstChar { it.uppercaseChar() } else text
}

private const val Hundred = 100.0

// The highest whole percent said as it is: one more would promise every run.
private const val MostSaid = 99
