package com.nivy.wallet.ui.component

import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The amounts the stats screens write rounder than the app's formatters do, as they show and hidden. */
class StatsAmountsTest {
    private val locale = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        AmountPrivacy.hidden = false
        Locale.setDefault(locale)
    }

    @Test
    fun `a whole amount and a forecast's are hidden with the others, their minus kept`() {
        val amounts = listOf(8_449.6, -8_449.6, 0.0)
        amounts.map(::wholeAmount) shouldBe listOf("8,450", "-8,450", "0")
        amounts.map(::approxAmount) shouldBe listOf("8,450", "-8,450", "0")

        AmountPrivacy.hidden = true

        amounts.map(::wholeAmount) shouldBe listOf("****", "-****", "****")
        amounts.map(::approxAmount) shouldBe listOf("****", "-****", "****")
    }

    @Test
    fun `a size band's edge stays while amounts are hidden`() {
        AmountPrivacy.hidden = true

        listOf(5.0, 1_000.0, 12.5).map(::wholeOrCents) shouldBe listOf("5", "1,000", "12.50")
    }
}
