package com.nivy.design.system.colors

import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.After
import org.junit.Test

class MinimalToneTest {
    @After
    fun tearDown() {
        ColorMode.dark = false
    }

    @Test
    fun `each tone stands out from the cards' grey, on both themes`() {
        for ((dark, backdrop) in listOf(false to MediumWhite, true to MediumBlack)) {
            ColorMode.dark = dark
            for (rank in 0 until Tones) {
                contrast(minimalTone(rank), backdrop) shouldBeGreaterThanOrEqual GraphicsContrast
            }
        }
    }

    @Test
    fun `neighbouring parts differ and the tones repeat after three`() {
        for (rank in 0 until Tones) {
            minimalTone(rank) shouldNotBe minimalTone(rank + 1)
        }
        minimalTone(Tones) shouldBe minimalTone(0)
    }

    private companion object {
        const val Tones = 3
        const val GraphicsContrast = 3.0
    }
}
