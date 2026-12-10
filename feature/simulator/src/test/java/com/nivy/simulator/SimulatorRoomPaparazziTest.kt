package com.nivy.simulator

import androidx.compose.foundation.ScrollState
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
import com.nivy.data.model.SimulationItem
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How much a laptop of 1,400 EUR in March 2027 can cost, a year ahead with nothing else: as it
 * first shows; then in the dark only, a finger held where the line climbs, a floor of 3,000 EUR, a
 * floor that even a price of nothing goes under, and under the savings on a phone 360 dp wide. Then
 * the first car's expenses, keeping 3,000 EUR, a chip for each: its loan judged over five years a
 * year ahead, as it first shows; in the dark only, its fuel a year and five years ahead, its yearly
 * insurance, a finger held where the loan's line climbs, and the chips scrolled to the fuel on a
 * phone 360 dp wide.
 */
@RunWith(TestParameterInjector::class)
class SimulatorRoomPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    private val laptop = listOf(SimulatorSample.Laptop)
    private val projection = checkNotNull(SimulatorSample.state(items = laptop).projection)

    @Test
    fun `snapshot the laptop`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) {
        page(theme, colors) { Panel() }
    }

    @Test
    fun `snapshot a finger held where the line climbs`() {
        // At 12,000, the risk of dipping below zero is 40%.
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
                start = SimulatorSample.Ahead.start,
                guide = null,
                currency = "EUR",
            )
            Spacer(Modifier.height(16.dp))
            Panel(floor = 3_000.0)
        }
    }

    @Test
    fun `snapshot the car loan over five years, a year ahead`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) {
        page(theme, colors) { Car() }
    }

    @Test
    fun `snapshot the fuel a year ahead`() {
        page { Car(explored = Fuel) }
    }

    @Test
    fun `snapshot the fuel five years ahead`() {
        page { Car(explored = Fuel, range = SimulatorRange.FiveYears) }
    }

    @Test
    fun `snapshot the car insurance, every year`() {
        page { Car(explored = Insurance) }
    }

    @Test
    fun `snapshot a finger held where the loan's line climbs`() {
        // At 35,900, a stop of 250 from the down payment of 4,900, the risk of dipping below 3,000 EUR is 49%.
        page { Car(held = 35_900.0) }
    }

    @Test
    fun `snapshot the chips scrolled on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        page { Car(explored = Fuel, chips = rememberScrollState(Int.MAX_VALUE)) }
    }

    // The laptop's panel, keeping [floor], a finger [held] on it or none.
    @Composable
    private fun Panel(floor: Double = 0.0, held: Double? = null) {
        Room(SimulatorSample.state(items = laptop, floor = floor), held)
    }

    // The first car's panel keeping 3,000 EUR, [range] chosen, the item [explored] or the costliest.
    @Composable
    private fun Car(
        explored: SimulationItem? = null,
        range: SimulatorRange = SimulatorRange.OneYear,
        held: Double? = null,
        chips: ScrollState = rememberScrollState(),
    ) {
        Room(SimulatorSample.state(range = range, floor = 3_000.0, explored = explored?.id), held, chips)
    }

    @Composable
    private fun Room(state: SimulatorState, held: Double?, chips: ScrollState = rememberScrollState()) {
        RoomPanel(
            room = checkNotNull(state.room),
            currency = "EUR",
            held = held,
            onHold = {},
            onExplore = {},
            onFloor = {},
            chips = chips,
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

        val Insurance = SimulatorSample.Items[1]
        val Fuel = SimulatorSample.Items[2]
    }
}
