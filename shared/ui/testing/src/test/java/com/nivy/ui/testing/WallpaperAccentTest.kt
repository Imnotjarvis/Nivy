package com.nivy.ui.testing

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.ColorPalette
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Nivy
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.shouldBeGreaterThan
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The Wallpaper choice in the app, on phones with a picture for wallpaper. */
class WallpaperAccentTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Before
    fun setUp() {
        ColorMode.palette = ColorPalette.WALLPAPER
    }

    @After
    fun tearDown() {
        ColorMode.palette = ColorPalette.NIVY
        ColorMode.wallpaper = null
        ColorMode.dark = false
    }

    @Test
    fun `the accent is a green wallpaper's green and a red one's red, on both themes`() {
        for (dark in listOf(false, true)) {
            // when
            val onGreen = accentOn(Wallpaper.GREEN, dark)
            val onRed = accentOn(Wallpaper.RED, dark)

            // then
            withClue("dark: $dark, on green: $onGreen, on red: $onRed") {
                onGreen.green shouldBeGreaterThan maxOf(onGreen.red, onGreen.blue)
                onRed.red shouldBeGreaterThan maxOf(onRed.green, onRed.blue)
            }
        }
    }

    private fun accentOn(wallpaper: Wallpaper, dark: Boolean): Color {
        var accent = Color.Unspecified
        paparazzi.onWallpaper(wallpaper) {
            paparazzi.snapshot { NivyMaterial3Theme(dark = dark) { accent = Nivy } }
        }
        return accent
    }
}
