package com.nivy.exchangerates

import com.nivy.exchangerates.data.RateUi
import com.nivy.exchangerates.data.SavedRate
import kotlinx.collections.immutable.toImmutableList

/** What 1 EUR buys, the same in every picture: two rates set by hand, the others as downloaded. */
internal object RateSamples {
    private val ByHand = listOf("BGN" to 1.95583, "USD" to 1.09)

    private val Downloaded = listOf(
        "AUD" to 1.77214508,
        "BRL" to 6.30918237,
        "CHF" to 0.93914521,
        "CZK" to 25.11402871,
        "DKK" to 7.46043112,
        "GBP" to 0.84123775,
        "HUF" to 409.32158804,
        "JPY" to 163.21470966,
        "NOK" to 11.81209345,
        "PLN" to 4.26154402,
        "SEK" to 11.02437718,
        "TRY" to 52.10821153,
        "VND" to 27318.44120035,
    )

    fun state(
        byHand: List<Pair<String, Double>> = ByHand,
        downloaded: List<Pair<String, Double>> = Downloaded,
        query: String = "",
    ) = RatesState(
        baseCurrency = "EUR",
        query = query,
        rates = (saved(byHand, byHand = true) + saved(downloaded, byHand = false)).toImmutableList(),
        names = currencyNames(),
    )

    private fun saved(rates: List<Pair<String, Double>>, byHand: Boolean) =
        rates.map { (currency, rate) -> SavedRate(RateUi("EUR", currency, rate), byHand) }
}
