package com.nivy.transactions.investment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.transactions.SamplePage
import com.nivy.transactions.investment.GraphSample.FiveYears
import com.nivy.transactions.investment.GraphSample.Gaining
import com.nivy.transactions.investment.GraphSample.LargeLosing
import com.nivy.transactions.investment.GraphSample.Losing
import com.nivy.transactions.investment.GraphSample.TooEarly
import com.nivy.transactions.investment.GraphSample.TwoWeeks
import com.nivy.transactions.investment.GraphSample.TwoYears
import com.nivy.transactions.investment.GraphSample.WithCash
import com.nivy.ui.testing.PaparazziTheme
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The graph of an investment's value, on its page: over all of it, a year and three months, the last with an update
 * held, in light and dark and in both color modes; then the other cases, in light and dark.
 */
@RunWith(TestParameterInjector::class)
class ValueGraphPaparazziTest : InvestmentPaparazziTest() {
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
    fun `snapshot an investment's page`(@TestParameter theme: PaparazziTheme) =
        page(theme, height = 1_850) { SamplePage(GraphSample.GainingPage) }

    private fun panels(
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        width: Int = 411,
        height: Int,
        textSize: Float = 1f,
        content: @Composable ColumnScope.() -> Unit,
    ) = page(theme, colors, width, height, textSize) {
        Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(16.dp), content = content)
    }
}
