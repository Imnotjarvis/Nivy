package com.nivy.insights

import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * What the answer's panels write and keep in sight on their own: the labels under bars that never
 * give way, so large text drops a label rather than crowd one, and a share set aside as it was typed.
 */
class AnswerPanelsTest {
    @Before
    fun setUp() {
        // Shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `under six months, the month picked out stays, and every other month from it`() {
        staying(SixMonths, highlight = 4) shouldBe setOf(0, 2, 4)
        staying(SixMonths, highlight = 3) shouldBe setOf(1, 3, 5)
    }

    @Test
    fun `with no month picked out, the first stays, and every other month from it`() {
        staying(SixMonths, highlight = null) shouldBe setOf(0, 2, 4)
    }

    @Test
    fun `over twelve months named every other one, the month picked out stays, and its neighbours may give way`() {
        // given: January to December, named as Trends names them, and August picked out
        val labels = listOf("Jan", "", "Mar", "", "May", "", "Jul", "Aug", "Sep", "", "Nov", "")

        // then: January, May, August and November stay; March, July and September give way where
        // they'd come near one of them
        staying(labels, highlight = 7) shouldBe setOf(0, 4, 7, 10)
    }

    @Test
    fun `a share set aside is written as it was typed, without decimals it doesn't have`() {
        ratePercent(0.4) shouldBe "40%"
        ratePercent(0.07) shouldBe "7%"
        ratePercent(1.0) shouldBe "100%"
        ratePercent(0.125) shouldBe "12.5%"
        ratePercent(0.1225) shouldBe "12.25%"
    }

    private companion object {
        val SixMonths = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
}
