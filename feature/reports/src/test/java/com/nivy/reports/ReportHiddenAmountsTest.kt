package com.nivy.reports

import androidx.compose.runtime.Composable
import com.nivy.design.system.colors.Palette
import com.nivy.report.ReportSample
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/**
 * Reports with its amounts hidden: none can be read on the page, the scope's bounds among them, while its
 * filter's sheet, where they were typed, shows them.
 */
class ReportHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on a report, with transfers or without`() {
        listOf(ReportSample.Results, ReportSample.WithTransfer, ReportSample.TransfersCounted).forEach { state ->
            // when
            val left = amountsLeftOn { Page(state) }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `the bounds in a report's scope are hidden, and the rest of it stays`() {
        // when
        val left = amountsLeftOn { Page(ReportSample.Narrowed) }

        // then
        left shouldBe emptySet()
        said.first { "deposit" in it } shouldContain "****\u00A0to\u00A0****\u00A0EUR"
    }

    @Test
    fun `the filter's sheet shows the bounds typed in it`() {
        // given
        val filter = ReportFilter.emptyFilter().copy(minAmount = 50.0, maxAmount = 2_000.0)

        // when
        val left = amountsLeftOn {
            NivyPreview {
                FilterSheet(
                    visible = true,
                    baseCurrency = "EUR",
                    accounts = listOf(previewAccount("Bank", color = Palette.Blue, currency = "EUR")),
                    categories = listOf(previewCategory("Food")),
                    allTags = persistentListOf(),
                    filter = filter,
                    onClose = {},
                    onSetFilter = {},
                    onTagSearch = {},
                )
            }
        }

        // then
        left shouldBe setOf("At least 50.00 EUR", "At most 2,000.00 EUR")
        said shouldContainAll left
    }

    @Composable
    private fun Page(state: ReportScreenState) {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = state) }
    }
}
