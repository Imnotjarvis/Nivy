package com.nivy.exchangerates

import androidx.compose.runtime.Immutable
import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableList

/**
 * The exchange rates page: the [rates] from [baseCurrency], a code, to every other currency there's one
 * for, null until they're read, as the code is "". [names] are those of the currencies Nivy knows, by
 * code, and [query] is what's searched for, "" for nothing.
 */
@Immutable
data class RatesState(
    val baseCurrency: String,
    val query: String,
    val rates: ImmutableList<SavedRate>?,
    val names: ImmutableMap<String, String>,
) {
    /** The rates set by hand that the search finds. */
    val manual: ImmutableList<RateUi> = found(byHand = true)

    /** The downloaded rates that the search finds. */
    val automatic: ImmutableList<RateUi> = found(byHand = false)

    private fun found(byHand: Boolean): ImmutableList<RateUi> = rates.orEmpty()
        .filter { it.byHand == byHand && isFound(it.rate.to, names[it.rate.to], query) }
        .map { it.rate }
        .toImmutableList()
}
