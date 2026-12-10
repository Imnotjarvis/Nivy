package com.nivy.simulator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first car's months with 1,200 EUR bought on a card for it to charge in December, against
 * the usual 720 of everyday spending: December in detail, and the page's footnote under it.
 */
@RunWith(TestParameterInjector::class)
class SimulatorChargedLaterPaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a month with a card charge known ahead, and the footnote`(@TestParameter theme: PaparazziTheme) {
        val state = SimulatorSample.state(ahead = SimulatorSample.ChargedInDecember)
        snapshot(theme) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SimulatorSample.November9,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 24.dp),
                ) {
                    PressurePanel(
                        months = checkNotNull(state.projection).months,
                        selected = 0,
                        items = state.items,
                        currency = "EUR",
                        onSelect = {},
                    )
                    Spacer(Modifier.height(24.dp))
                    Footnote(incomeRepeats = true, datedAhead = true)
                }
            }
        }
    }
}
