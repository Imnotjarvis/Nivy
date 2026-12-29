package com.nivy.transactions.investment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.transactions.SamplePage
import com.nivy.transactions.investment.GraphSample.FiveYears
import com.nivy.transactions.investment.GraphSample.Gaining
import com.nivy.transactions.investment.GraphSample.LargeLosing
import com.nivy.transactions.investment.GraphSample.Losing
import com.nivy.transactions.investment.GraphSample.TooEarly
import com.nivy.transactions.investment.GraphSample.TwoWeeks
import com.nivy.transactions.investment.GraphSample.TwoYears
import com.nivy.transactions.investment.GraphSample.WithCash
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The graph of an investment's value, on its page: over all of it, a year and three months, the last with an update
 * held, in light and dark and in both color modes; then the other cases, in light and dark.
 */
@RunWith(TestParameterInjector::class)
class ValueGraphPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot all of it, a year of it and three months, with a finger on them`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = panels(theme, colors, height = 1_350) {
        SampleGraph(Gaining, ValueRange.All)
        SampleGraph(Gaining, ValueRange.Year)
        SampleGraph(Gaining, ValueRange.ThreeMonths, held = 2)
    }

    @Test
    fun `snapshot a loss, with its cash, and five years of them`(@TestParameter theme: PaparazziTheme) =
        panels(theme, height = 1_350) {
            SampleGraph(Losing, ValueRange.ThreeMonths)
            SampleGraph(WithCash, ValueRange.All)
            SampleGraph(FiveYears, ValueRange.All)
        }

    @Test
    fun `snapshot dates of one's own, a few and many, and before there was anything`(
        @TestParameter theme: PaparazziTheme,
    ) = panels(theme, height = 1_350) {
        SampleGraph(Gaining, TwoWeeks)
        SampleGraph(Gaining, TwoYears)
        SampleGraph(Gaining, TooEarly)
    }

    @Test
    fun `snapshot large amounts on a narrow phone, in large text`() =
        panels(width = 360, height = 3_000, textSize = 2f) {
            SampleGraph(LargeLosing, ValueRange.Year)
            SampleGraph(LargeLosing, ValueRange.All, held = 3)
            SampleGraph(LargeLosing, TwoWeeks)
        }

    @Test
    fun `snapshot an investment's page`(@TestParameter theme: PaparazziTheme) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = 3_000))
        snapshot(theme) {
            NivyPreview(theme = theme.ofTheApp(), timeProvider = Now) {
                NivyMaterial3Preview(theme == PaparazziTheme.Dark) { SamplePage(GraphSample.GainingPage) }
            }
        }
    }

    // Each panel as the page has it, on its surface, on a phone this [width] and [height] in dp.
    private fun panels(
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        width: Int = 411,
        height: Int,
        textSize: Float = 1f,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        val phone = phoneAt2x(width = width * 2, height = height * 2).copy(fontScale = textSize)
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = theme.ofTheApp(), timeProvider = Now) {
                NivyMaterial3Preview(theme == PaparazziTheme.Dark) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        content = content,
                    )
                }
            }
        }
    }

    private fun PaparazziTheme.ofTheApp() = if (this == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT
}
