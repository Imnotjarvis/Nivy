package com.nivy.report

import com.nivy.base.model.TransactionType
import com.nivy.reports.ReportScreenEvent
import com.nivy.reports.UI
import com.nivy.reports.usecase.ReportCharts
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What Reports asks before it skips every overdue payment in the report. */
class ReportSkipAllTest : PageTapTest() {
    private val overdue = listOf(9, 2).map { day ->
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = ReportSample.Results.accounts.first(),
            amount = 45.0,
            time = Instant.parse("2026-12-0${day}T09:00:00Z"),
            settled = false,
            title = "Cleaning",
            id = UUID(1, day.toLong()),
        )
    }.toImmutableList()
    private val sent = mutableListOf<ReportScreenEvent>()

    @Test
    fun `it says how many it skips, and skips them only then`() {
        // when
        onTheReport(
            tap("Skip all"),
            {
                words shouldContainAll listOf(
                    "Confirm skipping all",
                    "Are you sure you want to skip the 2 overdue payments listed?",
                )
                sent shouldBe emptyList()
                // The question's, over the page's.
                tap("Skip all")()
            },
        )

        // then
        sent shouldBe listOf(ReportScreenEvent.SkipTransactions(overdue))
        words shouldNotContain "Confirm skipping all"
    }

    @Test
    fun `closed with ×, it skips none`() {
        // when
        onTheReport(tap("Skip all"), closeSheet())

        // then
        sent shouldBe emptyList()
        read.flatten() shouldContain "Confirm skipping all"
        words shouldNotContain "Confirm skipping all"
    }

    private fun onTheReport(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview(timeProvider = ReportSample.December14) {
            UI(
                // Without its charts, for what's overdue to be on the screen.
                state = ReportSample.Results.copy(
                    charts = ReportCharts(),
                    overdueTransactions = overdue,
                    overdueExpanded = true,
                ),
                onEventHandler = { sent += it },
            )
        }
    }
}
