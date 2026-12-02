package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.nivy.base.model.ColorStrength
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.After
import org.junit.Test
import kotlin.math.sqrt

class TintTest {
    @After
    fun tearDown() {
        ColorMode.strength = ColorStrength.SOFT
    }

    @Test
    fun `a tint is the color a sixth of the way over the surface`() {
        // when
        val tint = Palette.Nivy.tintOver(MediumWhite)

        // then
        tint shouldBe lerp(MediumWhite, Palette.Nivy, 0.16f)
    }

    @Test
    fun `a tint takes more of its color at each stronger setting, and at full it is the color`() {
        // when
        val tints = ColorStrength.entries.map { Palette.Nivy.tintOver(MediumWhite, it) }

        // then
        val apart = tints.map { distance(it, Palette.Nivy) }
        apart shouldBe apart.sortedDescending()
        apart.distinct().size shouldBe apart.size
        tints.last() shouldBe Palette.Nivy
    }

    @Test
    fun `tints are as strong as the settings say`() {
        // given
        ColorMode.strength = ColorStrength.STRONG

        // then
        Palette.Nivy.tintOver(MediumWhite) shouldBe Palette.Nivy.tintOver(MediumWhite, ColorStrength.STRONG)
        Palette.Nivy.headerTintOver(Black) shouldBe Palette.Nivy.headerTintOver(Black, ColorStrength.STRONG)
        Palette.Nivy.tinted(White) shouldBe Palette.Nivy.tinted(White, ColorStrength.STRONG)
    }

    @Test
    fun `at every strength, a header is the chips' tint on light themes and at least as strong on dark ones`() {
        for (strength in ColorStrength.entries) {
            withClue(strength) {
                Palette.Nivy.headerTintOver(White, strength) shouldBe Palette.Nivy.tintOver(White, strength)
                distance(Palette.Nivy.headerTintOver(Black, strength), Palette.Nivy) shouldBeLessThanOrEqual
                    distance(Palette.Nivy.tintOver(Black, strength), Palette.Nivy)
            }
        }
        Palette.Nivy.headerTintOver(Black, ColorStrength.FULL) shouldBe Palette.Nivy
    }

    @Test
    fun `text on a tint reads at 4,5 to 1 at every strength, or as well as white or black can on a mid-tone`() {
        for (strength in ColorStrength.entries) {
            for (card in listOf(MediumWhite, CardDark)) {
                for (color in PickerColors) {
                    // given
                    val tint = color.tintOver(card, strength)

                    // when
                    val text = color.onTint(tint)

                    // then
                    withClue("$color on $card, $strength") {
                        contrast(text, tint) shouldBeGreaterThanOrEqual
                            minOf(TextContrast, contrast(readableOn(tint), tint))
                    }
                }
            }
        }
    }

    @Test
    fun `text on a tint reads at 4,5 to 1, for every color the picker gives, on both themes' cards`() {
        for (card in listOf(MediumWhite, CardDark)) {
            for (color in PickerColors) {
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
        for (surface in listOf(White, Black, TrueBlack)) {
            for (color in PickerColors) {
                // given
                val header = color.headerTintOver(surface)

                // then
                withClue("$color on $surface") {
                    contrast(readableOn(header), header) shouldBeGreaterThanOrEqual TextContrast
                }
            }
        }
    }

    @Test
    fun `the color on its header reads at 4,5 to 1 at every strength, or as well as white or black can`() {
        for (strength in ColorStrength.entries) {
            for (surface in listOf(White, Black, TrueBlack)) {
                for (color in PickerColors) {
                    // given
                    val header = color.headerTintOver(surface, strength)

                    // when
                    val text = color.onTint(header)

                    // then
                    withClue("$color on $surface, $strength") {
                        contrast(text, header) shouldBeGreaterThanOrEqual
                            minOf(TextContrast, contrast(readableOn(header), header))
                    }
                }
            }
        }
    }

    @Test
    fun `the color on its header is a shade of its own hue, apart from the primary text`() {
        // given a green account's header, at each end of the strengths
        val color = Palette.Green.asItemColor()
        for (strength in listOf(ColorStrength.SOFT, ColorStrength.FULL)) {
            val header = color.headerTintOver(White, strength)

            // when
            val text = color.onTint(header)

            // then
            withClue(strength) {
                text shouldNotBe readableOn(header)
                hue(text).toDouble() shouldBe (hue(color).toDouble() plusOrMinus HueTolerance)
            }
        }
    }

    private fun hue(color: Color): Float =
        FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }[0]

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    // How far apart two colors are, in RGB.
    private fun distance(a: Color, b: Color): Float {
        val (red, green, blue) = Triple(a.red - b.red, a.green - b.green, a.blue - b.blue)
        return sqrt(red * red + green * green + blue * blue)
    }

    private companion object {
        const val TextContrast = 4.5
        const val HueTolerance = 10.0

        // Every color the picker gives: its hues, and the wheel's hues at every tone.
        val PickerColors = NIVY_COLOR_PICKER_HUES +
            (0 until 360 step 15).flatMap { hue -> (0..10).map { wheelColor(hue.toFloat(), it / 10f) } }
    }
}
