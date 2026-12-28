package com.nivy.widget.transaction

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import com.android.resources.NightMode
import com.nivy.base.model.Theme
import com.nivy.ui.testing.inArabic
import com.nivy.ui.testing.onHomeScreen
import com.nivy.widget.look.WidgetLook
import org.junit.Rule
import org.junit.Test

/**
 * The add widgets as a launcher draws them, on a home screen's background: glyphs in one two cells wide,
 * glyphs and words in one three or four cells wide, in the look the settings choose.
 */
class AddWidgetPaparazziTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        renderingMode = RenderingMode.SHRINK,
        appCompatEnabled = false,
        // As a launcher does, unlike the app.
        supportsRtl = true,
        maxPercentDifference = 0.005,
    )

    // It can't be made this narrow any more, but one that was stays so.
    @Test
    fun `snapshot the add widget one cell wide`() = snapshot(DpSize(64.dp, 102.dp))

    @Test
    fun `snapshot the add widget two cells wide on a grid of five`() = snapshot(DpSize(130.dp, 102.dp))

    @Test
    fun `snapshot the add widget two cells wide`() = snapshot(TwoCells)

    @Test
    fun `snapshot the add widget two cells wide in the dark theme`() =
        snapshot(TwoCells, UsualLook.copy(theme = Theme.DARK))

    @Test
    fun `snapshot the add widget three cells wide`() = snapshot(DpSize(276.dp, 102.dp))

    @Test
    fun `snapshot the add widget four cells wide`() = snapshot(FourCells)

    @Test
    fun `snapshot the add widget four cells wide in the dark theme`() =
        snapshot(FourCells, UsualLook.copy(theme = Theme.DARK))

    // In the theme that follows the phone, on a phone set to dark.
    @Test
    fun `snapshot the add widget four cells wide on a phone set to dark`() {
        phone(DeviceConfig.PIXEL_6_PRO.copy(nightMode = NightMode.NIGHT))
        snapshot(FourCells, UsualLook.copy(theme = Theme.AUTO))
    }

    @Test
    fun `snapshot the add widget four cells wide in minimal colors`() =
        snapshot(FourCells, UsualLook.copy(minimal = true))

    @Test
    fun `snapshot the add widget four cells wide in minimal colors in the dark theme`() =
        snapshot(FourCells, UsualLook.copy(theme = Theme.DARK, minimal = true))

    @Test
    fun `snapshot the add widget two cells high`() = snapshot(DpSize(360.dp, 220.dp))

    // As a phone on its side has it: too low for the words under the glyphs.
    @Test
    fun `snapshot the add widget in low cells`() = snapshot(DpSize(370.dp, 60.dp))

    // The blocks are further in, so that they stay as far from the widget's curve as from its edges.
    @Test
    fun `snapshot the add widget two cells wide with the corners of a larger radius`() =
        snapshot(TwoCells, UsualLook.copy(cornerRadius = 48.dp))

    @Test
    fun `snapshot the add widget four cells wide with the corners of a larger radius`() =
        snapshot(FourCells, UsualLook.copy(cornerRadius = 48.dp))

    @Test
    fun `snapshot the add widget four cells wide with square corners`() =
        snapshot(FourCells, UsualLook.copy(cornerRadius = 0.dp))

    @Test
    fun `snapshot the add widget four cells wide at a larger font size`() {
        phone(DeviceConfig.PIXEL_6_PRO.copy(fontScale = 1.3f))
        snapshot(FourCells)
    }

    // No word fits then: the glyphs are left.
    @Test
    fun `snapshot the add widget four cells wide at the largest font size`() {
        phone(DeviceConfig.PIXEL_6_PRO.copy(fontScale = 2f))
        snapshot(FourCells)
    }

    // The launcher begins at the right: the expense's button is there. The words are the app's, in English.
    @Test
    fun `snapshot the add widget four cells wide on a phone set to Arabic`() =
        paparazzi.inArabic { snapshot(FourCells) }

    private fun phone(config: DeviceConfig) = paparazzi.unsafeUpdateConfig(deviceConfig = config)

    private fun snapshot(size: DpSize, look: WidgetLook = UsualLook) =
        paparazzi.snapshot(paparazzi.onHomeScreen(paparazzi.addWidget(size, look), size))

    private companion object {
        val TwoCells = DpSize(172.dp, 102.dp)
        val FourCells = DpSize(360.dp, 102.dp)
    }
}
