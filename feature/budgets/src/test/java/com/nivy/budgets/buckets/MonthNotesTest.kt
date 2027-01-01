package com.nivy.budgets.buckets

import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** What the month's buckets say beside their amounts, in the app's words, on the sample November. */
class MonthNotesTest : PageTapTest() {
    private val month = SampleSplit

    @Test
    fun `the legend counts the days left in the current month`() {
        // given: the sample on its last day, every day spent
        val lastDay = month.copy(spentByDay = List(30) { 10.0 }.toImmutableList())

        legendOf(month) shouldContain "15 days left"
        legendOf(lastDay) shouldContain "Last day"
        legendOf(lastDay.copy(current = false)).shouldNotContainAnyOf("0 days left", "Last day")
    }

    @Test
    fun `the bills' note says what's still due, or that all is paid`() {
        noteOf(Bucket.Bills, month) shouldBe "95.00 EUR still due"
        noteOf(Bucket.Bills, month.copy(bills = Bills(paid = 465.0, due = persistentListOf()))) shouldBe "All paid"
        noteOf(Bucket.Bills, month.copy(bills = Bills(paid = 0.0, due = persistentListOf()))) shouldBe
            "No planned payments"
    }

    @Test
    fun `the investments' note says what's still to move, or where it went`() {
        noteOf(Investments(300.0, 0.0, persistentListOf("Broker"))) shouldBe "Moved to Broker"
        noteOf(Investments(300.0, 100.0, persistentListOf("Broker"))) shouldBe "100.00 EUR still to move"
        noteOf(Investments(300.0, 0.0, persistentListOf("Broker", "Fund"))) shouldBe "Moved to 2 accounts"
        noteOf(Investments(0.0, 0.0, persistentListOf())) shouldBe "Nothing moved yet"
    }

    @Test
    fun `with as much back out of investments as went in, nothing moved`() {
        // The accounts it went into are still named, but nothing stayed in them.
        noteOf(Investments(0.0, 0.0, persistentListOf("Broker"))) shouldBe "Nothing moved yet"
    }

    // What the panel of the spending money left reads, its legend with it.
    private fun legendOf(split: MonthSplit): List<String> {
        tapThrough { NivyPreview(timeProvider = SampleToday) { SpendingMoneyLeftPanel(split, "EUR", carry = null) } }
        return words
    }

    private fun noteOf(investments: Investments) = noteOf(Bucket.Investments, month.copy(investments = investments))

    private fun noteOf(bucket: Bucket, split: MonthSplit): String? =
        wordsOn(SampleToday, paparazzi.context) { stepNote(bucket, split, "EUR") }
}
