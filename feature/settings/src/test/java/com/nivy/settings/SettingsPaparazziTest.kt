package com.nivy.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * The Settings screen: its top, the whole page, from the title to the last row, with Lock app on,
 * and the top on a phone 360 dp wide, where the longer names wrap, in light and dark, in both color
 * modes. Some of its switches on, some off. Drawn at twice the size of a dp on a phone as wide as a
 * Pixel 6 Pro, as the budgets' whole pages are: the whole page is one frame as tall as it, which
 * scaled down to fit would be too small to read.
 */
@OptIn(ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class SettingsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the top of settings`() = settings(Phone, lockApp = false)

    @Test
    fun `snapshot the whole of settings`() = settings(Phone.copy(screenHeight = WholePage), lockApp = true)

    @Test
    fun `snapshot the top of settings on a narrow phone`() = settings(Phone.copy(screenWidth = Narrow), lockApp = false)

    // Settings on [device], its date format's example on a stopped clock.
    private fun settings(device: DeviceConfig, lockApp: Boolean) {
        paparazzi.unsafeUpdateConfig(deviceConfig = device)
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    UI(
                        currencyCode = "EUR",
                        theme = if (dark) Theme.DARK else Theme.LIGHT,
                        lockApp = lockApp,
                        onSetCurrency = {},
                        featuresOn = FeaturesOn,
                    )
                }
            }
        }
    }

    private companion object {
        // A Pixel 6 Pro's screen, 411 by 891 dp, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 3,000 dp: taller than the whole page.
        const val WholePage = 6_000

        // 360 dp, a small phone's width.
        const val Narrow = 720

        // Of each kind, some on and some off: the total above the accounts and the searches on
        // Categories and of titles on, as they start, and compact accounts and account colors on.
        val FeaturesOn = persistentSetOf(
            SettingFeature.CompactAccounts,
            SettingFeature.AccountColors,
            SettingFeature.TotalAboveAccounts,
            SettingFeature.CategorySearch,
            SettingFeature.TitleSuggestions,
        )

        // November 7, 2026, noon, in UTC.
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}
