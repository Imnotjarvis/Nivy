package com.nivy.transactions

import com.nivy.base.model.AmountGroup
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * An account's page with its chart open while the app hides amounts, in light: asterisks for each, and
 * the chart's lines without the amounts at their ends; or only its balance, over a chart as ever.
 */
class AccountPageHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `snapshot an account's page with amounts hidden`() = snapshotHiding(AmountGroup.All)

    @Test
    fun `snapshot an account's page with only its balance hidden`() = snapshotHiding(setOf(AmountGroup.BALANCES))

    private fun snapshotHiding(groups: Set<AmountGroup>) {
        AmountPrivacy.groups = groups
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
