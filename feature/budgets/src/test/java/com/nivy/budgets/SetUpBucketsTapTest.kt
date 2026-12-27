package com.nivy.budgets

import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toPersistentList
import org.junit.Test

/** The buckets set up from a period that isn't a month, before there's a salary. */
class SetUpBucketsTapTest : PageTapTest() {
    @Test
    fun `from several months, the sheet has the running month's bills, and keeps what was set aside`() {
        // given: 560 of bills and 400 set aside
        val parts = SampleRange.parts.map { it.copy(salary = 0.0) }.toPersistentList()
        val state = SampleRangeState.copy(
            range = SampleRange.copy(parts = parts, months = parts),
            setUpSplit = SampleSplit.copy(salary = 0.0),
            setAsideShare = null,
        )
        val events = mutableListOf<BudgetScreenEvent>()

        // when
        tapThrough(tap("Set up buckets"), tap("Save")) {
            NivyPreview(timeProvider = SampleToday) {
                UI(state = state, onEvent = { events += it })
            }
        }

        // then
        lastOf("Set aside") shouldContainAll listOf("560.00 EUR", "400.00 EUR")
        events shouldBe listOf(BudgetScreenEvent.OnSaveBuckets(salary = 0.0, setAside = 400.0, share = null))
    }
}
