package com.nivy.exchangerates

import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class RateTextTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a downloaded rate has 5 significant digits`() {
        rateText(1.77214508, byHand = false) shouldBe "1.7721"
        rateText(0.93914521, byHand = false) shouldBe "0.93915"
        rateText(163.21470966, byHand = false) shouldBe "163.21"
        rateText(0.0000123456, byHand = false) shouldBe "0.000012346"
    }

    @Test
    fun `a downloaded rate has 2 decimals at least, and 12 at most`() {
        rateText(27318.44120035, byHand = false) shouldBe "27,318.44"
        rateText(1_234_567.0, byHand = false) shouldBe "1,234,567.00"
        rateText(1.0, byHand = false) shouldBe "1.00"
        rateText(1.95, byHand = false) shouldBe "1.95"
        rateText(0.00000000036412, byHand = false) shouldBe "0.000000000364"
    }

    @Test
    fun `a rate set by hand is as it was typed, with 2 decimals at least`() {
        rateText(1.95583, byHand = true) shouldBe "1.95583"
        rateText(1.1, byHand = true) shouldBe "1.10"
        rateText(27318.44120035, byHand = true) shouldBe "27,318.44120035"
        rateText(0.000000000001, byHand = true) shouldBe "0.000000000001"
    }

    @Test
    fun `a rate is in the phone's format`() {
        // given
        Locale.setDefault(Locale.GERMANY)

        // then
        rateText(27318.44120035, byHand = false) shouldBe "27.318,44"
        rateText(1.95583, byHand = true) shouldBe "1,95583"
    }
}
