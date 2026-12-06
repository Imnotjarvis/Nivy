package com.nivy.design.system.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.nivy.base.model.ColorPalette
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.TextContrast
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.contrast
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.tagBlue
import com.nivy.design.system.colors.upcomingOrange
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** The tones glass gives the theme, and how it draws a fill, at every step of the setting. */
class GlassTonesTest {
    @After
    fun tearDown() {
        AppGlass.level = 0f
        AppGlass.theme = GlassTheme.LIGHT
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `off, a fill is drawn as it is, without a rim`() {
        for (theme in GlassTheme.entries) {
            for (color in listOf(MediumWhite, White, Black, Nivy, Color.Unspecified)) {
                glassFill(color, level = 0f, theme) shouldBe GlassFill(color, Color.Unspecified, Color.Unspecified)
            }
        }
        glassShown(Nivy) shouldBe Nivy
    }

    @Test
    fun `text reads at 4,5 to 1 on the page, a block and what sits on it, at every level, in every palette`() =
        everyLook { theme, level ->
            val tones = listOf(glassPage(theme), glassBlock(theme, level), glassInset(theme, level))
            for (tone in tones) {
                val inks = listOf(
                    if (ColorMode.dark) White else Black,
                    Gray,
                    incomeGreen(tone),
                    expenseRed(tone),
                    upcomingOrange(tone),
                    tagBlue(tone),
                )
                for (ink in inks) {
                    contrast(ink, tone) shouldBeGreaterThanOrEqual TextContrast
                }
            }
        }

    @Test
    fun `a block stays apart from the page and from what sits on it, at every level`() = everyLook { theme, level ->
        val block = glassBlock(theme, level)
        contrast(block, glassPage(theme)) shouldBeGreaterThanOrEqual BlockApart
        contrast(block, glassInset(theme, level)) shouldBeGreaterThanOrEqual BlockApart
    }

    @Test
    fun `lines and marks stand 3 to 1 on a block, at every level, in every palette`() = everyLook { theme, level ->
        for (mark in listOf(Orange, Blue)) {
            contrast(mark, glassBlock(theme, level)) shouldBeGreaterThanOrEqual MarkContrast
        }
    }

    @Test
    fun `the accent and second color stand out on the page as on today's`() = everyLook { theme, level ->
        val least = if (theme == GlassTheme.LIGHT) MarkContrast else MarkContrastOnDarkGlass
        for (fill in listOf(Nivy, Green)) {
            contrast(fill, glassPage(theme)) shouldBeGreaterThanOrEqual least
            contrast(fill, glassBlock(theme, level)) shouldBeGreaterThanOrEqual WhiteTextLimitOnDarkCards
        }
    }

    @Test
    fun `the theme's block color is drawn as a block's glass with its rim, and shows as that color on the page`() =
        everyLook { theme, level ->
            val fill = glassFill(glassBlock(theme, level), level, theme)

            fill.color shouldBe blockGlass(theme, level)
            fill.color.alpha shouldBeLessThan 1f
            fill.rimmed shouldBe true
            fill.color.compositeOver(glassPage(theme)) shouldBe glassBlock(theme, level)
        }

    @Test
    fun `the theme's surface color is drawn as a window in a block, without a rim`() = everyLook { theme, level ->
        val fill = glassFill(glassInset(theme, level), level, theme)

        fill.color shouldBe insetGlass(theme)
        fill.rimmed shouldBe false
        fill.color.compositeOver(glassBlock(theme, level)) shouldBe glassInset(theme, level)
    }

    @Test
    fun `any other color stays as it is, with a rim that comes with the level`() {
        val low = glassFill(Nivy, level = 0.1f, GlassTheme.LIGHT)
        val high = glassFill(Nivy, level = 1f, GlassTheme.LIGHT)

        low.color shouldBe Nivy
        high.color shouldBe Nivy
        low.rimTop.alpha shouldBeLessThan high.rimTop.alpha
        high.rimmed shouldBe true
    }

    @Test
    fun `where there's no fill to see, there's no rim`() {
        for (theme in GlassTheme.entries) {
            glassFill(Color.Transparent, level = 1f, theme).rimmed shouldBe false
            glassFill(Color.Unspecified, level = 1f, theme).rimmed shouldBe false
        }
    }

    @Test
    fun `a colored control is its color, the more see-through the higher the level`() {
        for (theme in GlassTheme.entries) {
            val low = tintGlass(Nivy, level = 0.05f, theme)
            val high = tintGlass(Nivy, level = 1f, theme)

            high.copy(alpha = 1f) shouldBe Nivy
            high.alpha shouldBeLessThan low.alpha
            high.alpha shouldBe (0.65f plusOrMinus 0.1f)
            glassFill(Nivy, level = 1f, theme, tinted = true).color shouldBe high
        }
    }

    @Test
    fun `a label picked on what a colored control shows reads at 4,5 to 1, at every level, in every palette`() =
        everyLook { theme, level ->
            AppGlass.theme = theme
            AppGlass.level = level
            val page = glassPage(theme)
            for (fill in listOf(Nivy, Green, Orange, Blue, incomeGreen(page), expenseRed(page))) {
                val shown = glassShown(fill)

                shown shouldBe tintGlass(fill, level, theme).compositeOver(glassBlock(theme, level))
                contrast(readableOn(shown), shown) shouldBeGreaterThanOrEqual TextContrast
            }
        }

    @Test
    fun `what floats is solid when off, never clearer than a fifth, and solid where nothing blurs`() {
        paneAlpha(level = 0f, blurred = true) shouldBe 1f
        paneAlpha(level = 1f, blurred = true) shouldBe (0.2f plusOrMinus 0.001f)
        paneAlpha(level = 1f, blurred = false) shouldBe 1f
    }

    @Test
    fun `a true black page stays black`() {
        glassPage(GlassTheme.BLACK) shouldBe TrueBlack
    }

    // Every palette but the wallpaper's, whose colors are the phone's, in each theme, at every
    // step of the setting above off.
    private fun everyLook(check: (GlassTheme, Float) -> Unit) {
        for (palette in ColorPalette.entries - ColorPalette.WALLPAPER) {
            for (theme in GlassTheme.entries) {
                ColorMode.palette = palette
                ColorMode.dark = theme != GlassTheme.LIGHT
                for (percent in 1..100) {
                    withClue("$palette, $theme, $percent%") { check(theme, percent / 100f) }
                }
            }
        }
    }

    private companion object {
        const val MarkContrast = 3.0
        const val MarkContrastOnDarkGlass = 2.95
        const val WhiteTextLimitOnDarkCards = 2.95

        // As far apart as today's light card and page, near enough: 1.08 to 1 and more.
        const val BlockApart = 1.07
    }
}
