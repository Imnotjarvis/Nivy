package com.nivy.simulator.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.data.insights.PanelKind
import com.nivy.simulator.SimulatorSample
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * The panels the simulator lends Insights' answers, under each other as an answer has them, each drawn
 * from what it keeps, over the year from December 2026: 250 EUR more a month, and one purchase of 1,400
 * keeping 3,000; then 250 less a month, a purchase with no price or floor, and one keeping more than the
 * savings have, whatever it costs. In light and dark, in both color modes. Drawn at twice the size of a
 * dp on a phone as wide as a Pixel 6 Pro, in a frame as tall as they are, above a navigation bar of three
 * buttons.
 */
@RunWith(TestParameterInjector::class)
class SimulatorScreenPanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot 250 more a month, and a purchase of 1,400`() = panels(
        lent(
            PanelKind.Pressure to PanelInput(change = 250.0),
            PanelKind.Room to PanelInput(change = 1_400.0, against = 3_000.0),
            PanelKind.WhatIfSavings to PanelInput(change = 250.0),
        ),
        height = MoreAMonth,
    )

    @Test
    fun `snapshot 250 less a month, a purchase with no price, and one with no room for it`() = panels(
        lent(
            PanelKind.Pressure to PanelInput(change = -250.0),
            PanelKind.Room to PanelInput(),
            PanelKind.Room to PanelInput(change = 1_400.0, against = 11_000.0),
            PanelKind.WhatIfSavings to PanelInput(change = -250.0),
        ),
        height = OtherStates,
    )

    // The [asked] kinds of panel, each drawn from what an answer to a question of November 9th keeps of it for
    // the amounts it gives.
    private fun lent(vararg asked: Pair<PanelKind, PanelInput>): List<@Composable () -> Unit> {
        val screen = SimulatorScreenPanels(
            simulatorUseCase = mockk<SimulatorUseCase> {
                coEvery { monthsAhead(any(), any()) } returns SimulatorSample.Ahead
            },
            timeProvider = SimulatorSample.November9,
        )
        val days = LocalDate.of(2026, 9, 1)..LocalDate.of(2026, 11, 9)
        return runBlocking {
            val ready = screen.ready(PanelsAsked(days, startDayOfMonth = 1, "EUR")).associateBy { it.kind }
            asked.map { (kind, input) ->
                val kept = checkNotNull(ready.getValue(kind).data(input))
                checkNotNull(screen.panels.first { it.kind == kind }.drawing(kept))
            }
        }
    }

    // [drawn] under each other, 16 dp apart, in a frame [height] pixels tall.
    private fun panels(drawn: List<@Composable () -> Unit>, height: Int) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SimulatorSample.November9,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    drawn.forEach { panel -> panel() }
                }
            }
        }
    }

    private companion object {
        // A Pixel 6 Pro's screen, 411 dp wide, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 1,285.5 dp: three panels, 16 dp under the frame's top and 16 dp over the navigation bar.
        const val MoreAMonth = 2_571

        // 1,615 dp: four.
        const val OtherStates = 3_230
    }
}
