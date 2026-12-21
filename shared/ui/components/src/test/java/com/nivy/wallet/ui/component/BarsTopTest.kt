package com.nivy.wallet.ui.component

import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

class BarsTopTest {

    @Test
    fun `the bars reach a little under the top, and nothing to draw still has a scale`() {
        barsTop(listOf(500.0, 800.0, 200.0)) shouldBeGreaterThan 800.0
        barsTop(listOf(0.0, -40.0)) shouldBe 1.0
        barsTop(emptyList()) shouldBe 1.0
    }
}
