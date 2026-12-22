package com.nivy.exchangerates

import com.nivy.wallet.domain.data.NivyCurrency
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap

/** The names of the currencies Nivy knows, by code, in the phone's language. */
internal fun currencyNames(): ImmutableMap<String, String> =
    NivyCurrency.getAvailable().associate { it.code to it.name }.toImmutableMap()

/** Whether a search for [query] finds a currency: its [code] or its [name] holds it, whatever the case. */
internal fun isFound(code: String, name: String?, query: String): Boolean {
    val text = query.trim()
    return code.contains(text, ignoreCase = true) || name?.contains(text, ignoreCase = true) == true
}

/**
 * The codes of the currencies a rate can be added for, in order: those in [names] that a search for
 * [query] finds, but the base currency.
 */
internal fun addableCurrencies(names: Map<String, String>, baseCurrency: String, query: String): List<String> =
    names.keys.filter { it != baseCurrency && isFound(it, names[it], query) }.sorted()
