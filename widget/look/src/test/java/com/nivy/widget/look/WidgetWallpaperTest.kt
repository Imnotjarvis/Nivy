package com.nivy.widget.look

import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.contrastOf
import com.nivy.design.system.colors.wallpaperColors
import com.nivy.ui.testing.Wallpaper
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.onWallpaper
import com.nivy.ui.testing.tint
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Rule
import org.junit.Test

/** The accent the launcher draws on a widget in the Wallpaper choice, and what's on it. */
class WidgetWallpaperTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ByDay, appCompatEnabled = false)

    @Test
    fun `it's the app's accent for the wallpaper, in each theme by day and by night`() {
        for (phone in listOf(ByDay, ByNight)) {
            for (theme in Theme.entries) {
                paparazzi.onWallpaper(Wallpaper.GREEN, phone) {
                    withClue("$theme, by night: ${phone == ByNight}") {
                        // given
                        val app = wallpaperColors(paparazzi.context).accent
                        val dark = theme == Theme.DARK || theme == Theme.AUTO && phone == ByNight

                        // when
                        val (accent, onAccent) = colorsOf(widget(theme))

                        // then: white on its dark tone, black on its light one, both read well
                        accent shouldBe if (dark) app.dark else app.light
                        onAccent shouldBe if (dark) Black else White
                        contrastOf(onAccent, accent) shouldBeGreaterThanOrEqual 4.5
                    }
                }
            }
        }
    }

    @Test
    fun `a widget already drawn takes a new wallpaper's accent without the app`() {
        for (theme in Theme.entries) {
            withClue(theme) {
                // given
                val drawn = paparazzi.onWallpaper(Wallpaper.GREEN) { widget(theme) }
                val onGreen = paparazzi.onWallpaper(Wallpaper.GREEN) { colorsOf(drawn) }

                // when
                val onRed = paparazzi.onWallpaper(Wallpaper.RED) { colorsOf(drawn) }

                // then
                onRed shouldNotBe onGreen
                onRed shouldBe paparazzi.onWallpaper(Wallpaper.RED) { colorsOf(widget(theme)) }
            }
        }
    }

    @Test
    fun `minimal colors and the other palettes don't take the wallpaper's`() {
        paparazzi.onWallpaper(Wallpaper.GREEN) {
            colorsOf(widget(Theme.LIGHT, minimal = true)) shouldBe (Black to White)
            colorsOf(widget(Theme.LIGHT, palette = ColorPalette.PINK)) shouldBe
                (ColorPalette.PINK.colors().accent.light to White)
        }
    }

    // One glyph in the accent, and one in the color of what is on it.
    private fun widget(
        theme: Theme,
        minimal: Boolean = false,
        palette: ColorPalette = ColorPalette.WALLPAPER,
    ): RemoteViews = paparazzi.remoteViews {
        val colors = WidgetLook(theme, palette, minimal, cornerRadius = 16.dp).colors()
        WidgetGlyph(WidgetAdd.EXPENSE.glyph, 24.dp, colors.accent)
        WidgetGlyph(WidgetAdd.EXPENSE.glyph, 24.dp, colors.onAccent)
    }

    /** The accent and the color on it, as the launcher draws the [widget] now. */
    private fun colorsOf(widget: RemoteViews): Pair<Color, Color> {
        val (accent, onAccent) = paparazzi.inflated(widget).all().filterIsInstance<ImageView>().map { it.tint() }
        return accent to onAccent
    }

    private companion object {
        val ByDay = DeviceConfig.PIXEL_6_PRO
        val ByNight = ByDay.copy(nightMode = NightMode.NIGHT)
    }
}
