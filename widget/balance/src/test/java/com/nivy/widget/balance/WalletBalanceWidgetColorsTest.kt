package com.nivy.widget.balance

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import io.kotest.matchers.shouldBe
import org.junit.Test

class WalletBalanceWidgetColorsTest {
    private val nivy = ColorPalette.NIVY.colors()

    @Test
    fun `the light theme draws black on the app's white, whether the phone is light or dark`() {
        val colors = widgetColors(Theme.LIGHT, nivy, minimal = false)

        colors.night shouldBe colors.day
        colors.day shouldBe WidgetTones(
            surface = White,
            text = Black,
            gray = GrayOnLight,
            button = MediumWhite,
            income = GreenOnLight,
            expense = RedOnLight,
            accent = nivy.accent.light,
        )
    }

    @Test
    fun `the dark theme draws white on the app's black, whether the phone is light or dark`() {
        val colors = widgetColors(Theme.DARK, nivy, minimal = false)

        colors.night shouldBe colors.day
        colors.day shouldBe WidgetTones(
            surface = Black,
            text = White,
            gray = GrayOnDark,
            button = CardDark,
            income = GreenOnDark,
            expense = RedOnDark,
            accent = nivy.accent.dark,
        )
    }

    @Test
    fun `AMOLED dark is the dark theme on true black, its buttons in the cards' grey`() {
        val colors = widgetColors(Theme.AMOLED_DARK, nivy, minimal = false)

        colors.night shouldBe colors.day
        colors.day shouldBe widgetColors(Theme.DARK, nivy, minimal = false).day.copy(surface = TrueBlack)
    }

    @Test
    fun `AUTO follows the phone, light by day and dark by night`() {
        val colors = widgetColors(Theme.AUTO, nivy, minimal = false)

        colors.day shouldBe widgetColors(Theme.LIGHT, nivy, minimal = false).day
        colors.night shouldBe widgetColors(Theme.DARK, nivy, minimal = false).day
    }

    @Test
    fun `in minimal colors the accent is the text's color, and income and expenses keep their green and red`() {
        val light = widgetColors(Theme.LIGHT, nivy, minimal = true).day
        val dark = widgetColors(Theme.DARK, nivy, minimal = true).day

        light.accent shouldBe Black
        light.income shouldBe GreenOnLight
        light.expense shouldBe RedOnLight
        // The app's darker grey of minimal colors, on the light theme.
        light.gray shouldBe GrayMinimal
        dark.accent shouldBe White
        dark.income shouldBe GreenOnDark
        dark.expense shouldBe RedOnDark
        dark.gray shouldBe GrayOnDark
    }

    @Test
    fun `the transfer button takes the accent of the palette the settings choose`() {
        val sunset = ColorPalette.SUNSET.colors()

        widgetColors(Theme.LIGHT, sunset, minimal = false).day.accent shouldBe sunset.accent.light
        widgetColors(Theme.DARK, sunset, minimal = false).day.accent shouldBe sunset.accent.dark
    }

    private companion object {
        // The app's greys and its income's green and expenses' red, on light and on dark.
        val GrayOnLight = Color(0xFF6B6A70)
        val GrayOnDark = Color(0xFF939199)
        val GrayMinimal = Color(0xFF666666)
        val GreenOnLight = Color(0xFF0C785D)
        val RedOnLight = Color(0xFF892122)
        val GreenOnDark = Color(0xFF7BD3AF)
        val RedOnDark = Color(0xFFD98579)
    }
}
