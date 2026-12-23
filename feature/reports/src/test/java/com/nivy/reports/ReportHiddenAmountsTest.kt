package com.nivy.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.design.system.colors.Palette
import com.nivy.report.ReportSample
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/**
 * Reports with its amounts hidden: none can be read on the page, the scope's bounds among them, nor in its
 * filter's sheet, except one just typed there.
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
    fun `the filter's sheet hides the bounds it opened with`() {
        amountsLeftOn { Sheet(Bounded) } shouldBe emptySet()

        said shouldContainAll listOf("At least **** EUR", "At most **** EUR")
    }

    @Test
    fun `another bound typed in the filter's sheet shows, and the other stays hidden`() {
        AmountPrivacy.hidden = true

        tapThrough(tap("At least **** EUR"), tap("7"), tap("5"), tap("Enter")) { Sheet(Bounded) }

        words shouldContainAll listOf("At least 75.00 EUR", "At most **** EUR")
    }

    @Composable
    private fun Sheet(filter: ReportFilter) = NivyPreview {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) {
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

    @Composable
    private fun Page(state: ReportScreenState) {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = state) }
    }

    private companion object {
        val Bounded = ReportFilter.emptyFilter().copy(minAmount = 50.0, maxAmount = 2_000.0)
    }
}
