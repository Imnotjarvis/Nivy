package com.nivy.widget.balance

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.wallpaperColors
import com.nivy.domain.AppStarter
import com.nivy.ui.R
import com.nivy.ui.testing.Wallpaper
import com.nivy.ui.testing.onWallpaper
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/** The accent the launcher draws on the balance widget in the Wallpaper choice: the transfer button's glyph. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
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

    @Test
    fun `a widget already drawn takes a new wallpaper's accent without the app`() {
        for (theme in Theme.entries) {
            withClue(theme) {
                // given
                val drawn = paparazzi.onWallpaper(Wallpaper.GREEN) { widget(theme) }
                val onGreen = paparazzi.onWallpaper(Wallpaper.GREEN) { accentOf(drawn) }

                // when
                val onRed = paparazzi.onWallpaper(Wallpaper.RED) { accentOf(drawn) }

                // then
                onRed shouldNotBe onGreen
                onRed shouldBe paparazzi.onWallpaper(Wallpaper.RED) { accentOf(widget(theme)) }
            }
        }
    }

    @Test
    fun `minimal colors and the other palettes don't take the wallpaper's`() {
        paparazzi.onWallpaper(Wallpaper.GREEN) {
            accentOf(widget(Theme.LIGHT, minimal = true)) shouldBe Black
            accentOf(widget(Theme.LIGHT, palette = ColorPalette.PINK)) shouldBe ColorPalette.PINK.colors().accent.light
        }
    }

    private fun widget(
        theme: Theme,
        minimal: Boolean = false,
        palette: ColorPalette = ColorPalette.WALLPAPER,
    ): RemoteViews {
        val kept = mutablePreferencesOf().apply {
            store(Shown.copy(theme = theme, palette = palette, minimalColors = minimal))
        }
        val starter = mockk<AppStarter> {
            every { homeIntent() } returns Intent()
            every { addTransactionIntent(any()) } returns Intent()
        }
        val widget = WalletBalanceWidget(getAppStarter = { starter })
        return runBlocking {
            GlanceRemoteViews()
                .compose(paparazzi.context, DpSize(320.dp, 200.dp), state = kept) { widget.Kept() }
        }.remoteViews
    }

    /** The color of the transfer button's glyph as the launcher draws the [widget] now. */
    private fun accentOf(widget: RemoteViews): Color {
        val context = paparazzi.context
        val views = widget.apply(context, FrameLayout(context)).all()
        val button = views.single { it.contentDescription == context.getString(R.string.add_transfer) }
        // Its round fill's drawn first, its glyph on it.
        val tint = checkNotNull(button.all().filterIsInstance<ImageView>().last().colorFilter)
        val color = tint.javaClass.getDeclaredMethod("getColor").apply { isAccessible = true }.invoke(tint) as Int
        return Color(color)
    }

    private fun View.all(): List<View> = listOf(this) +
        if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private companion object {
        val ByDay = DeviceConfig.PIXEL_6_PRO
        val ByNight = ByDay.copy(nightMode = NightMode.NIGHT)
        val Shown = WalletBalanceWidgetNumbers.Shown(
            appLocked = false,
            currency = "EUR",
            balance = 100.0,
            income = 20.0,
            expense = 10.0,
            period = "December",
            hideAmounts = false,
            numberFormat = NumberDisplayFormat.PHONE,
            theme = Theme.AUTO,
            palette = ColorPalette.WALLPAPER,
            minimalColors = false,
        )
    }
}
