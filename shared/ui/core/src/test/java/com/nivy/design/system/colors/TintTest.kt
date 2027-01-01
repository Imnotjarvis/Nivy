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
import io.kotest.matchers.doubles.shouldBeLessThan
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
    fun `an icon in its color on that color, as the color picker's, stands out on every one, light or dark`() {
        for (color in ItemColors) {
            // when
            val icon = color.onTint(color)

            // then
            withClue(color) { contrast(icon, color) shouldBeGreaterThanOrEqual IconContrast }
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
    fun `on the dark theme's true black a tint starts a shade above it, so that it shows its color`() {
        for (strength in ColorStrength.entries) {
            for (color in PickerColors) {
                withClue("$color, $strength") {
                    color.tintOver(TrueBlack, strength) shouldBe color.tintOver(Black, strength)
                    color.headerTintOver(TrueBlack, strength) shouldBe color.headerTintOver(Black, strength)
                }
            }
        }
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
    fun `a header stands 1,15 to 1 or more off the page, for every palette and picker color, at every strength`() {
        for (strength in ColorStrength.entries) {
            for (surface in listOf(White, Black, TrueBlack)) {
                for (color in ItemColors) {
                    // when
                    val header = color.headerTintOver(surface, strength)

                    // then
                    withClue("$color on $surface, $strength") {
                        contrast(header, surface) shouldBeGreaterThanOrEqual HeaderContrast
                    }
                }
            }
        }
    }

    @Test
    fun `a header that already stands 1,15 to 1 off the page is the usual tint`() {
        // given a deep color on the light page and a bright one on the dark page, whose usual tints stand out
        val deep = Palette.NivyDark.asItemColor()
        val bright = Palette.Green.asItemColor()
        contrast(lerp(White, deep, 0.16f), White) shouldBeGreaterThanOrEqual HeaderContrast
        contrast(lerp(Black, bright, 0.3f), Black) shouldBeGreaterThanOrEqual HeaderContrast

        // when
        val onLight = deep.headerTintOver(White, ColorStrength.SOFT)
        val onDark = bright.headerTintOver(Black, ColorStrength.SOFT)

        // then
        onLight shouldBe lerp(White, deep, 0.16f)
        onDark shouldBe lerp(Black, bright, 0.3f)
    }

    @Test
    fun `a pale header goes as little further toward its color as it takes to stand off the page`() {
        // given the categories' Food, whose usual tint all but melts into the light page
        val food = Palette.GreenLight.asItemColor()
        val tint = lerp(White, food, 0.16f)
        contrast(tint, White) shouldBeLessThan HeaderContrast

        // when
        val header = food.headerTintOver(White, ColorStrength.SOFT)

        // then
        contrast(header, White) shouldBeGreaterThanOrEqual HeaderContrast
        contrast(header, White) shouldBeLessThan HeaderContrast + Overshoot
        distance(header, food) shouldBeLessThan distance(tint, food)
        distance(header, food) shouldBeGreaterThan 0f
    }

    @Test
    fun `a color itself too near the page goes on from it toward the page's text color, as little as it takes`() {
        // given a color almost as light as the light page, and one almost as dark as the dark page
        val light = Color(0xFFF2F4F3)
        val dark = CardDark
        contrast(light, White) shouldBeLessThan HeaderContrast
        contrast(dark, Black) shouldBeLessThan HeaderContrast

        // when
        val onLight = light.headerTintOver(White)
        val onDark = dark.headerTintOver(Black)

        // then
        contrast(onLight, White) shouldBeGreaterThanOrEqual HeaderContrast
        contrast(onLight, White) shouldBeLessThan HeaderContrast + Overshoot
        onLight.luminance() shouldBeLessThan light.luminance()
        contrast(onDark, Black) shouldBeGreaterThanOrEqual HeaderContrast
        contrast(onDark, Black) shouldBeLessThan HeaderContrast + Overshoot
        onDark.luminance() shouldBeGreaterThan dark.luminance()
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

    // How far apart two colors are, in RGB.
    private fun distance(a: Color, b: Color): Float {
        val (red, green, blue) = Triple(a.red - b.red, a.green - b.green, a.blue - b.blue)
        return sqrt(red * red + green * green + blue * blue)
    }

    private companion object {
        const val HueTolerance = 10.0

        // White or black comes to this at least on any color, and an icon needs no more than 3.
        const val IconContrast = 4.2

        // A header stands this far off the page at least, and comes no further than a hundredth past it.
        const val HeaderContrast = 1.15
        const val Overshoot = 0.01

        // Every color the picker gives: its hues, and the wheel's hues at every tone.
        val PickerColors = NIVY_COLOR_PICKER_HUES +
            (0 until 360 step 15).flatMap { hue -> (0..10).map { wheelColor(hue.toFloat(), it / 10f) } }

        // The palette's light and dark variants of its hues, and a light orange and a dark purple, teal, green
        // and brown beside them.
        val PaletteVariants = with(Palette) {
            listOf(
                NivyLight, BlueLight, Blue2Light, GreenLight, Green2Light, YellowLight, Orange3Light,
                RedLight, Red3Light, NivyDark, BlueDark, RedDark,
            )
        } + listOf(0xFFFFDEB3, 0xFF622680, 0xFF227373, 0xFF0A664F, 0xFF734B17).map { Color(it) }

        // Every palette and picker color as items draw it: softened in color, its grey in minimal colors.
        val ItemColors = (PickerColors + PaletteVariants).flatMap { listOf(it.asItemColor(), it.greyscale()) }
    }
}
