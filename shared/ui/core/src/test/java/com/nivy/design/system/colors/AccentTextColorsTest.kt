package com.nivy.design.system.colors

import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test

class AccentTextColorsTest {
    @Test
    fun `on light backgrounds a payment to come and tags read at 4,5 to 1`() {
        for (background in listOf(White, MediumWhite, BackgroundLight)) {
            contrast(upcomingOrange(background), background) shouldBeGreaterThanOrEqual TextContrast
            contrast(tagBlue(background), background) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `on dark backgrounds they are the palette's own dark tones`() {
        for (background in listOf(Black, MediumBlack, TrueBlack, CardDark)) {
            upcomingOrange(background) shouldBe NivyColors.thirdText.dark
            tagBlue(background) shouldBe NivyColors.fourthText.dark
        }
    }

    @Test
    fun `in minimal colors they are the text color`() {
        ColorMode.minimal = true
        try {
            upcomingOrange(White) shouldBe Black
            tagBlue(MediumWhite) shouldBe Black
        } finally {
            ColorMode.minimal = false
        }
    }
}
