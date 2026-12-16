package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.ColorMode
import org.junit.Before
import org.junit.Rule
import java.util.Locale

/**
 * A screenshot test on a phone with its status and navigation bars, unless [showSystemUi] is false:
 * the test's insets are none, so what sits along the bottom edge would show under the drawn
 * navigation bar. Each picture is taken with Compose free to compose again, whatever the tests
 * before left queued ([releaseComposeMainDispatcher]): what makes room for a part once it's
 * measured, as a dialog does for its row of buttons, is drawn as it settles, not a step before.
 * A picture is scaled down to 1,000 px tall, unless [useDeviceResolution]: then it keeps the frame's
 * pixels, for a frame much taller than a phone's, as a whole page that scrolls is drawn in, which
 * scaled down would be too small to read.
 */
open class PaparazziScreenshotTest(showSystemUi: Boolean = true, useDeviceResolution: Boolean = false) {

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        showSystemUi = showSystemUi,
        useDeviceResolution = useDeviceResolution,
        maxPercentDifference = 0.005
    )

    /** Snapshots [content] in [theme], and in minimal colors when [minimal] is true. */
    protected fun snapshot(theme: PaparazziTheme, minimal: Boolean = false, content: @Composable () -> Unit) {
        ColorMode.minimal = minimal
        releaseComposeMainDispatcher()
        try {
            paparazzi.snapshot {
                NivyMaterial3Theme(
                    dark = when (theme) {
                        PaparazziTheme.Light -> false
                        PaparazziTheme.Dark -> true
                    },
                    isTrueBlack = false
                ) {
                    content()
                }
            }
        } finally {
            ColorMode.minimal = false
        }
    }
}

enum class PaparazziTheme {
    Light, Dark
}
