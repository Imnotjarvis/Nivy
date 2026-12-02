package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test

class TintTest {
    @Test
    fun `a tint is the color a sixth of the way over the surface`() {
        // when
        val tint = Palette.Nivy.tintOver(MediumWhite)

        // then
        tint shouldBe lerp(MediumWhite, Palette.Nivy, 0.16f)
    }

    @Test
    fun `text on a tint reads at 4,5 to 1, for every color the picker gives, on both themes' cards`() {
        val colors = NIVY_COLOR_PICKER_HUES +
            (0 until 360 step 15).flatMap { hue -> (0..10).map { wheelColor(hue.toFloat(), it / 10f) } }
        for (card in listOf(MediumWhite, CardDark)) {
            for (color in colors) {
                // given
                val tint = color.tintOver(card)

                // when
                val text = color.onTint(tint)

                // then
                withClue("$color on $card") { contrast(text, tint) shouldBeGreaterThanOrEqual TextContrast }
            }
        }
    }

    @Test
    fun `text on a tint is the color itself where it already reads`() {
        // given a deep color on its light tint
        val tint = Palette.NivyDark.tintOver(MediumWhite)

        // then
        Palette.NivyDark.onTint(tint) shouldBe Palette.NivyDark
    }

    @Test
    fun `text on a tint goes deeper on a light tint and lighter on a dark one`() {
        // given a bright color, which reads on neither card's tint as it is
        val color = Palette.Yellow
        val onLight = color.onTint(color.tintOver(MediumWhite))
        // and a deep one
        val deep = Palette.NivyDark
        val onDark = deep.onTint(deep.tintOver(CardDark))

        // then
        onLight.luminance() shouldBeLessThan color.luminance()
        onDark.luminance() shouldBeGreaterThan deep.luminance()
    }

    @Test
    fun `a header's tint is the chips' on light themes and stronger on dark ones`() {
        // when
        val onLight = Palette.Nivy.headerTintOver(White)
        val onDark = Palette.Nivy.headerTintOver(Black)

        // then
        onLight shouldBe Palette.Nivy.tintOver(White)
        onDark shouldBe lerp(Black, Palette.Nivy, 0.3f)
    }

    @Test
    fun `text on a header reads at 4,5 to 1, for every color the picker gives, on both themes`() {
        val colors = NIVY_COLOR_PICKER_HUES +
            (0 until 360 step 15).flatMap { hue -> (0..10).map { wheelColor(hue.toFloat(), it / 10f) } }
        for (surface in listOf(White, Black, TrueBlack)) {
            for (color in colors) {
                // given
                val header = color.headerTintOver(surface)

                // then
                withClue("$color on $surface") {
                    contrast(readableOn(header), header) shouldBeGreaterThanOrEqual TextContrast
                }
            }
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private companion object {
        const val TextContrast = 4.5
    }
}
