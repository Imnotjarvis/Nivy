package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.nivy.base.model.ColorPalette
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import kotlin.math.pow
import kotlin.math.sqrt

/** The colors with one meaning: the same whatever the accent, and readable (WCAG 2) on both themes. */
class MeaningColorsTest {
    @After
    fun tearDown() {
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.wallpaper = null
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `they are the same whatever the accent, the wallpaper's too`() {
        // given
        val nivys = OnBothThemes.map { dark -> drawn(ColorPalette.NIVY, dark) }
        ColorMode.wallpaper = PinkColors

        for (palette in ColorPalette.entries) {
            // when
            val colors = OnBothThemes.map { dark -> drawn(palette, dark) }

            // then
            withClue(palette) { colors shouldBe nivys }
        }
    }

    private fun drawn(palette: ColorPalette, dark: Boolean) = run {
        ColorMode.palette = palette
        ColorMode.dark = dark
        listOf(Green, GreenLight, GreenDark, Orange, OrangeLight, OrangeDark) +
            listOf(White, Black).flatMap { listOf(upcomingOrange(it), tagBlue(it)) }
    }

    @Test
    fun `on light backgrounds a payment to come and tags read at 4,5 to 1`() {
        for (background in listOf(White, MediumWhite, BackgroundLight)) {
            contrast(upcomingOrange(background), background) shouldBeGreaterThanOrEqual TextContrast
            contrast(tagBlue(background), background) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `on dark backgrounds they are their own dark tones, and read at 4,5 to 1`() {
        for (background in listOf(Black, MediumBlack, TrueBlack, CardDark)) {
            upcomingOrange(background) shouldBe OrangeText.dark
            tagBlue(background) shouldBe BlueText.dark
            contrast(upcomingOrange(background), background) shouldBeGreaterThanOrEqual TextContrast
            contrast(tagBlue(background), background) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `lines, marks and fills stand 3 to 1 on their theme's cards`() {
        for (dark in OnBothThemes) {
            // given
            ColorMode.dark = dark
            val cards = if (dark) listOf(MediumBlack, CardDark) else listOf(MediumWhite, BackgroundLight)

            // then
            for (mark in listOf(Green, Orange)) {
                for (card in cards) contrast(mark, card) shouldBeGreaterThanOrEqual GraphicsContrast
            }
        }
    }

    @Test
    fun `content on the green reads at 4,5 to 1`() {
        for (dark in OnBothThemes) {
            ColorMode.dark = dark

            contrast(readableOn(Green), Green) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `no accent offered looks like one of them, nor like money in or a warning`() {
        for (dark in OnBothThemes) {
            // given
            ColorMode.dark = dark
            val card = if (dark) CardDark else MediumWhite
            val meanings =
                listOf(Green, Orange, upcomingOrange(card), tagBlue(card), incomeGreen(card), expenseRed(card))

            // Amber, the orange, is no longer offered, and the wallpaper's accent is the phone's.
            for (palette in ColorPalette.entries - ColorPalette.AMBER - ColorPalette.WALLPAPER) {
                // when
                ColorMode.palette = palette

                // then
                for (meaning in meanings) {
                    withClue("$palette, dark: $dark, $meaning") {
                        distance(Nivy, meaning) shouldBeGreaterThanOrEqual LeastApart
                    }
                }
            }
        }
    }

    private fun distance(one: Color, other: Color): Double {
        val (l, a, b) = one.convert(ColorSpaces.Oklab)
        val (otherL, otherA, otherB) = other.convert(ColorSpaces.Oklab)
        return sqrt((l - otherL).pow(2) + (a - otherA).pow(2) + (b - otherB).pow(2)).toDouble()
    }

    @Test
    fun `in minimal colors they are the text color`() {
        ColorMode.minimal = true

        listOf(Green, Orange, upcomingOrange(White), tagBlue(MediumWhite)).forEach { it shouldBe Black }
    }

    private companion object {
        val OnBothThemes = listOf(false, true)
        const val GraphicsContrast = 3.0

        // In OkLab: two colors 0.05 apart or less look the same at a glance.
        const val LeastApart = 0.08
    }
}
