package com.nivy.transactions

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.transactions.PageSample.Today24
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/** Bank's page in October, when nothing went in or out of it. */
@RunWith(TestParameterInjector::class)
class EmptyPeriodPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a month with nothing in it`() {
        val dark = theme == PaparazziTheme.Dark
        val october = TimePeriod(month = Month.monthsList()[9], year = 2026)
        snapshot(theme) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Today24) {
                NivyMaterial3Preview(dark) {
                    SamplePage(
                        PageSample.State.copy(
                            period = october,
                            content = PageSample.Content.copy(
                                period = october,
                                income = 0.0,
                                expenses = 0.0,
                                history = persistentListOf(),
                                chart = null,
                            ),
                        )
                    )
                }
            }
        }
    }
}
