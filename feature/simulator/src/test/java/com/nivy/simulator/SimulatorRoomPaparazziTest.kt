package com.nivy.simulator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How much a laptop of 1,400 EUR in March 2027 can cost, a year ahead with nothing else: as it
 * first shows; then in the dark only, a finger held where the line climbs, a floor of 3,000 EUR, a
 * floor that even a price of nothing goes under, and under the savings on a phone 360 dp wide.
 */
@RunWith(TestParameterInjector::class)
class SimulatorRoomPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    private val state = SimulatorSample.state(items = listOf(SimulatorSample.Laptop))
    private val projection = checkNotNull(state.projection)
    private val oneOff = checkNotNull(projection.oneOff)

    @Test
    fun `snapshot the laptop`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) {
        page(theme, colors) { Panel() }
    }

    @Test
    fun `snapshot a finger held where the line climbs`() {
        // 40 runs of 100 go under nothing at 12,000.
        page { Panel(held = 12_000.0) }
    }

    @Test
    fun `snapshot a floor of 3,000`() {
        page { Panel(floor = 3_000.0) }
    }

    @Test
    fun `snapshot a floor even a price of nothing goes under`() {
        page { Panel(floor = 11_000.0) }
    }

    @Test
    fun `snapshot under the savings on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        page {
            SavingsPanel(
                projection = projection,
                planned = true,
                now = SimulatorSample.Ahead.now,
                start = SimulatorSample.Ahead.start,
                guide = null,
                currency = "EUR",
            )
            Spacer(Modifier.height(16.dp))
            Panel(floor = 3_000.0)
        }
    }

    @Composable
    private fun Panel(floor: Double = 0.0, held: Double? = null) {
        RoomPanel(
            oneOff = oneOff,
            title = SimulatorSample.Laptop.title.value,
            floor = floor,
            currency = "EUR",
            held = held,
            onHold = {},
            onFloor = {},
        )
    }

    private fun page(
        theme: PaparazziTheme = PaparazziTheme.Dark,
        colors: Colors = Colors.Default,
        content: @Composable () -> Unit,
    ) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SimulatorSample.November9,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 24.dp),
                ) {
                    content()
                }
            }
        }
    }

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp, and tall enough for both panels.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260, screenHeight = 3_500)
    }
}
