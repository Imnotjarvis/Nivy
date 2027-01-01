package com.nivy.budgets

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toPersistentList
import org.junit.Test
import java.util.UUID

/** The buckets set up: from a period that isn't a month, before there's a salary, and on the amount pad. */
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

    @Test
    fun `the pad starts again as what's set aside is switched to a share, without what was typed on it`() {
        // given
        val saved = mutableListOf<BudgetScreenEvent>()

        // when: 400 of a salary of 2,000
        tapThrough(tap("400.00 EUR"), tap("7"), tap("%"), *keys("30"), tap("Enter"), tap("Save")) {
            NivyPreview(timeProvider = SampleToday) {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    BucketsSheet(
                        id = UUID(0, 1),
                        split = SampleSplit,
                        setAsideShare = null,
                        salary = SampleSplit.salary,
                        fromIncome = false,
                        carrySince = null,
                        firstMonth = null,
                        currency = "EUR",
                        dismiss = {},
                        onSave = { saved += it },
                    )
                }
            }
        }

        // then
        saved shouldBe listOf(BudgetScreenEvent.OnSaveBuckets(salary = 2_000.0, setAside = 600.0, share = 0.3))
    }
}
