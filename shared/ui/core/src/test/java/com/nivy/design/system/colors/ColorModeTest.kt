package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

class ColorModeTest {
    @After
    fun tearDown() {
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `outside minimal colors the app's own colors are drawn as they are`() {
        Green shouldBe GreenTones.light
        Nivy shouldBe NivyColors.accent.light
    }

    @Test
    fun `a saved item color is drawn 40 percent less saturated, its hue and lightness kept`() {
        listOf(Palette.Nivy, Palette.Green, Palette.Yellow, Palette.Red3, Palette.NivyDark).forEach { picked ->
            // when
            val shown = picked.toArgb().toComposeColor()

            // then
            val (hue, saturation, lightness) = hsl(picked)
            val (shownHue, shownSaturation, shownLightness) = hsl(shown)
            shownHue.toDouble() shouldBe (hue.toDouble() plusOrMinus Degree)
            shownSaturation.toDouble() shouldBe (saturation * 0.6 plusOrMinus Tolerance)
            shownLightness.toDouble() shouldBe (lightness.toDouble() plusOrMinus Tolerance)
        }
        // A grey picked has no saturation to lose.
        val grey = Color(0xFF808080)
        grey.toArgb().toComposeColor().toArgb() shouldBe grey.toArgb()
    }

    @Test
    fun `in minimal colors, hues are the theme's text color`() {
        ColorMode.minimal = true

        Green shouldBe Black
        Nivy shouldBe Black
        Orange shouldBe Black

        ColorMode.dark = true

        Green shouldBe White
        Nivy shouldBe White
    }

    @Test
    fun `in minimal colors, hues keep their transparency`() {
        ColorMode.minimal = true

        Green.copy(alpha = 0.5f).alpha.toDouble() shouldBe (0.5 plusOrMinus Tolerance)
        Palette.Green.copy(alpha = 0.5f).shown().alpha.toDouble() shouldBe (0.5 plusOrMinus Tolerance)
    }

    @Test
    fun `in minimal colors, a saved item color is its grey, as light as the color, on both themes`() {
        ColorMode.minimal = true

        for (dark in listOf(false, true)) {
            ColorMode.dark = dark
            listOf(Palette.Nivy, Palette.Yellow, Palette.NivyDark).forEach { color ->
                val grey = color.toArgb().toComposeColor()
                grey.red shouldBe grey.green
                grey.green shouldBe grey.blue
                grey.luminance().toDouble() shouldBe (color.luminance().toDouble() plusOrMinus Tolerance)
            }
        }
        accountColor(Palette.Nivy.toArgb()) shouldBe Palette.Nivy.toArgb().toComposeColor()
        categoryColor(Palette.Nivy.toArgb()) shouldBe Palette.Nivy.toArgb().toComposeColor()
    }

    @Test
    fun `in minimal colors, items stay apart as their colors are lighter or darker`() {
        ColorMode.minimal = true

        val greys = listOf(Palette.NivyDark, Palette.Nivy, Palette.Blue, Palette.Yellow)
            .map { it.toArgb().toComposeColor().luminance() }

        greys shouldBe greys.sorted()
        greys.distinct().size shouldBe greys.size
    }

    @Test
    fun `in minimal colors, a grey picked shows as itself`() {
        ColorMode.minimal = true

        (0..10).map { wheelGrey(it / 10f) }.forEach { grey ->
            val shown = grey.toArgb().toComposeColor()
            shown.red.toDouble() shouldBe (grey.red.toDouble() plusOrMinus Channel)
            shown.alpha shouldBe grey.alpha
        }
    }

    @Test
    fun `imported accounts and categories take the palette's hues as they are, also in minimal colors`() {
        ColorMode.minimal = true

        NIVY_COLOR_PICKER_HUES.first() shouldBe Palette.Nivy
        NIVY_COLOR_PICKER_HUES.last() shouldBe Palette.Red3
    }

    @Test
    fun `in minimal colors, text on the text color is the background's`() {
        ColorMode.minimal = true

        readableOn(Green) shouldBe White
        Green.dynamicContrast() shouldBe White
        readableOn(White) shouldBe Black
        readableOn(Black) shouldBe White

        ColorMode.dark = true

        readableOn(Green) shouldBe Black
    }

    @Test
    fun `a grey's shade that stands out on it stays grey, white on a dark one and darker on a light one`() {
        val greys = (0..10).map { wheelGrey(it / 10f) } + Color(0xFF4E4E4E) + Color(0xFF808080)
        for (grey in greys) {
            // when
            val shade = grey.dynamicContrast()

            // then
            withClue(grey) {
                shade.isGrey() shouldBe true
                if (readableOn(grey) == White) {
                    shade shouldBe Color.White
                } else {
                    shade.luminance() shouldBeLessThan grey.luminance()
                }
                contrast(shade, grey) shouldBeGreaterThanOrEqual ShadeContrast
            }
        }
    }

    @Test
    fun `text on a fill is the more readable of white and black, in every color mode`() {
        // The brand purple keeps white text; a bright green takes black (9:1 where white is 2:1).
        readableOn(Palette.Nivy) shouldBe White
        readableOn(Palette.Green) shouldBe Black

        // On any color the picker's wheel gives, every hue at every tone, at least 4.2:1.
        (0 until 360 step 10).flatMap { hue -> (0..20).map { wheelColor(hue.toFloat(), it / 20f) } }.forEach { fill ->
            contrast(readableOn(fill), fill) shouldBeGreaterThanOrEqual 4.2
        }
    }

    @Test
    fun `white content on a fill follows the rule, other tints stay unless the fill went grey`() {
        // A bright green button's white text turns black; on the app's indigo it stays white.
        readableTint(Palette.Green, White) shouldBe Black
        readableTint(Nivy, White) shouldBe White
        // A tint chosen for its color stays, as does anything on a translucent fill.
        readableTint(White, Green) shouldBe Green
        readableTint(Nivy.copy(alpha = 0.5f), White) shouldBe White

        ColorMode.minimal = true

        // A button asking for black content on the (black) text color still gets white.
        readableTint(Green, Black) shouldBe White
        // The warnings' red keeps its hue; its white icon follows the rule: black (5.5:1).
        readableTint(Palette.Red, White) shouldBe Black

        ColorMode.dark = true

        // On dark themes the text color is white: white content on it turns black.
        readableTint(Green, White) shouldBe Black
    }

    @Test
    fun `on the light theme, secondary text reads at 4,5 to 1`() {
        // when
        val gray = Gray

        // then
        for (background in LightBackgrounds) contrast(gray, background) shouldBeGreaterThanOrEqual TextContrast
    }

    @Test
    fun `in minimal colors on the light theme, secondary text reads at 4,5 to 1`() {
        // given
        ColorMode.minimal = true

        // when
        val gray = Gray

        // then
        for (background in LightBackgrounds) contrast(gray, background) shouldBeGreaterThanOrEqual TextContrast
    }

    @Test
    fun `on the dark theme, secondary text keeps its grey, also in minimal colors`() {
        // given
        ColorMode.dark = true

        // when
        val default = Gray
        ColorMode.minimal = true
        val minimal = Gray

        // then
        default shouldBe Color(0xFF939199)
        minimal shouldBe Color(0xFF939199)
    }

    private fun hsl(color: Color): FloatArray = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }

    private companion object {
        const val Tolerance = 0.01
        const val Degree = 1.0

        // A grey's shade stands this far off it at least: about as far as a vivid color's own does.
        const val ShadeContrast = 2.4

        // Where light-theme text sits: the page, White, and the cards' grey.
        val LightBackgrounds = listOf(White, MediumWhite, BackgroundLight)

        // Half of one of a channel's 256 steps.
        const val Channel = 0.5 / 255
    }
}
