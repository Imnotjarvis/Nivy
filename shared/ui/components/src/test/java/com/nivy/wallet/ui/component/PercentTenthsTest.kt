package com.nivy.wallet.ui.component

import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** A share written in percent to a tenth, as the lists whose shares make up a whole write them. */
class PercentTenthsTest {
    private val locale = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(locale)
    }

    @Test
    fun `a share is written to a tenth of a percent`() {
        percentTenths(0.3334) shouldBe "33.3%"
        percentTenths(0.3336) shouldBe "33.4%"
        percentTenths(0.125) shouldBe "12.5%"
    }

    @Test
    fun `a whole percent keeps its tenth, so a column of them lines up`() {
        percentTenths(1.0) shouldBe "100.0%"
        percentTenths(0.5) shouldBe "50.0%"
        percentTenths(0.0) shouldBe "0.0%"
    }

    @Test
    fun `three equal thirds come to 99_9, not 99`() {
        val thirds = List(3) { percentTenths(1.0 / 3) }

        thirds shouldBe listOf("33.3%", "33.3%", "33.3%")
    }

    @Test
    fun `a share below zero keeps its sign, but nothing is never minus nothing`() {
        percentTenths(-0.052) shouldBe "-5.2%"
        percentTenths(-0.0004) shouldBe "0.0%"
    }

    @Test
    fun `the decimal mark is the phone's, as in amounts`() {
        Locale.setDefault(Locale.ITALY)

        percentTenths(0.3334) shouldBe "33,3%"
    }
}
