package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.BelowToday
import com.nivy.transactions.insights.LentSample.KeptAbove
import com.nivy.transactions.insights.LentSample.Refund
import com.nivy.transactions.insights.LentSample.Scheduled
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Main Bank's next 30 days on December 9, 2026, at noon, with 50 EUR in it: Electricity takes it below
 * zero tomorrow, and a refund that's overdue isn't counted; in light and dark, in both color modes.
 * Then in the dark only: kept above zero by a transfer in today, already below zero today, a finger
 * held on its red day, its list open, and on a phone 360 dp wide.
 */
@RunWith(TestParameterInjector::class)
class NextDaysPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot below zero tomorrow, an overdue refund not counted`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = panel(theme, colors) { Panel(BelowTomorrow) }

    @Test
    fun `snapshot kept above zero by a transfer in today`() = panel { Panel(KeptAbove) }

    @Test
    fun `snapshot already below zero today`() = panel { Panel(BelowToday) }

    @Test
    fun `snapshot a finger held on the red day`() = panel { Panel(BelowTomorrow, held = 1) }

    @Test
    fun `snapshot what's scheduled, open`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = TallPhone)
        panel { Panel(BelowTomorrow, open = true) }
    }

    @Test
    fun `snapshot on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        panel { Panel(BelowTomorrow) }
    }

    @Composable
    private fun Panel(nextDays: NextDays, held: Int? = null, open: Boolean = false) {
        NextDaysPanel(nextDays = nextDays, held = held, onHold = {}, open = open, onOpenChange = {})
    }

    private fun panel(
        theme: PaparazziTheme = PaparazziTheme.Dark,
        colors: Colors = Colors.Default,
        content: @Composable () -> Unit,
    ) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Asked) {
                NivyMaterial3Preview(dark) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 16.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }

    private companion object {
        val BelowTomorrow = ahead(50.0, Scheduled, overdue = listOf(Refund))

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp; and as wide as it, tall enough for the list.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
        val TallPhone = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = 4_200)
    }
}
