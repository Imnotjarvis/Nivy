package com.nivy.transactions

import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * An account's page with its chart open while the app hides amounts, in light: asterisks for each, and
 * the chart's lines without the amounts at their ends.
 */
class AccountPageHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot an account's page with amounts hidden`() {
        AmountPrivacy.hidden = true

        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = PageSample.Today24) {
                NivyMaterial3Preview(dark = false) {
                    SamplePage(PageSample.State.copy(periodChartExpanded = true))
                }
            }
        }
    }
}
