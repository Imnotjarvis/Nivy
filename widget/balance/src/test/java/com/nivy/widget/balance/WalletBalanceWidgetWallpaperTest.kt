package com.nivy.widget.balance

import android.view.View
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.wallpaperColors
import com.nivy.ui.R
import com.nivy.ui.testing.Wallpaper
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.onWallpaper
import com.nivy.ui.testing.tint
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/**
 * The accent the launcher draws on the balance widget where the settings have the Wallpaper choice: Add
 * expense's fill. What else holds of that accent is in WidgetWallpaperTest, in widget:look.
 */
class WalletBalanceWidgetWallpaperTest {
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

                        // then
                        accentOf(widget(theme)) shouldBe if (dark) app.dark else app.light
                    }
                }
            }
        }
    }

    private fun widget(theme: Theme): RemoteViews =
        paparazzi.remoteViews(kept(UsualMonth), look = UsualLook.copy(palette = ColorPalette.WALLPAPER, theme = theme))

    /** The color of Add expense's fill as the launcher draws the [widget] now. */
    private fun accentOf(widget: RemoteViews): Color {
        val views = paparazzi.inflated(widget).all()
        val button = views.single { it.contentDescription == paparazzi.context.getString(R.string.add_expense) }
        // Glance draws its fill behind it, in the box around both.
        return (button.parent as View).all().filterIsInstance<ImageView>().first().tint()
    }

    private companion object {
        val ByDay = DeviceConfig.PIXEL_6_PRO
        val ByNight = ByDay.copy(nightMode = NightMode.NIGHT)
    }
}
