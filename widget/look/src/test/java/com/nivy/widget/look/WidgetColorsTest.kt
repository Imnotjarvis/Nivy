package com.nivy.widget.look

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.readableOn
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

class WidgetColorsTest {
    private val nivy = ColorPalette.NIVY.colors()

    @Test
    fun `the light theme draws black on the app's white, whether the phone is light or dark`() {
        val colors = widgetColors(Theme.LIGHT, nivy, minimal = false)

        colors.night shouldBe colors.day
        colors.day shouldBe WidgetTones(
            surface = White,
            panel = MediumWhite,
            text = Black,
            gray = GrayOnLight,
            income = GreenOnLight,
            incomeButton = GreenOnLight,
            loss = RedOnLight,
            accent = nivy.accent.light,
            onAccent = White,
        )
    }

    @Test
    fun `the dark theme draws white on the app's true black, whether the phone is light or dark`() {
        val colors = widgetColors(Theme.DARK, nivy, minimal = false)

        colors.night shouldBe colors.day
        colors.day shouldBe WidgetTones(
            surface = TrueBlack,
            panel = CardDark,
            text = White,
            gray = GrayOnDark,
            income = GreenOnDark,
            incomeButton = GreenOnDark,
            loss = RedOnDark,
            accent = nivy.accent.dark,
            onAccent = White,
        )
    }

    @Test
    fun `AUTO follows the phone, light by day and dark by night`() {
        val colors = widgetColors(Theme.AUTO, nivy, minimal = false)

        colors.day shouldBe widgetColors(Theme.LIGHT, nivy, minimal = false).day
        colors.night shouldBe widgetColors(Theme.DARK, nivy, minimal = false).day
    }

    @Test
    fun `in minimal colors the accent and the income button take the text's color, and amounts keep theirs`() {
        val light = widgetColors(Theme.LIGHT, nivy, minimal = true).day
        val dark = widgetColors(Theme.DARK, nivy, minimal = true).day

        light.accent shouldBe Black
        light.onAccent shouldBe White
        light.incomeButton shouldBe Black
        light.income shouldBe GreenOnLight
        light.loss shouldBe RedOnLight
        // The app's darker grey of minimal colors, on the light theme.
        light.gray shouldBe GrayMinimal
        dark.accent shouldBe White
        dark.onAccent shouldBe Black
        dark.incomeButton shouldBe White
        dark.income shouldBe GreenOnDark
        dark.loss shouldBe RedOnDark
        dark.gray shouldBe GrayOnDark
    }

    @Test
    fun `the main button takes the accent of the palette the settings choose, and what's on it reads`() {
        ColorPalette.entries.forEach { palette ->
            withClue(palette) {
                // given
                val accent = palette.colors().accent

                // when
                val light = widgetColors(Theme.LIGHT, palette.colors(), minimal = false).day
                val dark = widgetColors(Theme.DARK, palette.colors(), minimal = false).day

                // then
                light.accent shouldBe accent.light
                light.onAccent shouldBe readableOn(accent.light)
                dark.accent shouldBe accent.dark
                dark.onAccent shouldBe readableOn(accent.dark)
            }
        }
    }

    private companion object {
        // The app's grays, its income's green and its red, on light and on dark.
        val GrayOnLight = Color(0xFF6B6A70)
        val GrayOnDark = Color(0xFF939199)
        val GrayMinimal = Color(0xFF666666)
        val GreenOnLight = Color(0xFF0C785D)
        val GreenOnDark = Color(0xFF7BD3AF)
        val RedOnLight = Color(0xFF892122)
        val RedOnDark = Color(0xFFD98579)
    }
}
