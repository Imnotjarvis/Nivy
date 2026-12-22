package com.nivy.exchangerates

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What a rate can be added for. */
class AddableCurrenciesTest {
    private val phoneLanguage = Locale.getDefault()

    private val names = mapOf(
        "USD" to "US Dollar",
        "EUR" to "Euro",
        "AUD" to "Australian Dollar",
        "GBP" to "British Pound",
        "BTC" to "Bitcoin",
    )

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `every currency but the base is offered, by code`() {
        addableCurrencies(names, baseCurrency = "EUR", query = "") shouldBe listOf("AUD", "BTC", "GBP", "USD")
    }

    @Test
    fun `a search offers those whose code or name holds it, whatever the case, never the base`() {
        addableCurrencies(names, baseCurrency = "EUR", query = " gb ") shouldBe listOf("GBP")
        addableCurrencies(names, baseCurrency = "EUR", query = "DOLLAR") shouldBe listOf("AUD", "USD")
        addableCurrencies(names, baseCurrency = "EUR", query = "euro") shouldBe emptyList()
        addableCurrencies(names, baseCurrency = "EUR", query = "xyz") shouldBe emptyList()
    }

    @Test
    fun `a currency is found by its code whatever language the phone is in`() {
        // given: in Turkish, I lowercases to a dotless i, so "INR" isn't "inr" there
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))

        // when
        val offered = addableCurrencies(currencyNames(), baseCurrency = "EUR", query = "inr")

        // then
        offered shouldContain "INR"
    }

    @Test
    fun `the currencies Nivy knows are the countries' and the crypto ones, with their names`() {
        // when
        val known = currencyNames()

        // then
        known["CHF"] shouldBe "Swiss Franc"
        known["BTC"] shouldBe "Bitcoin"
        addableCurrencies(known, baseCurrency = "CHF", query = "") shouldNotContain "CHF"
        addableCurrencies(known, baseCurrency = "CHF", query = "").size shouldBe known.size - 1
    }
}
