package com.nivy.insights

import com.nivy.data.insights.SavedBucket
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * The labels under a chart over an answer's buckets: which slots are named, how, and which names have
 * room beside each other.
 */
class BucketLabelsTest : ComposeViewModelTest() {
    @Test
    fun `up to 12 months, each has its short name, one of them picked out or none`() {
        labels(months(from = YearMonth.of(2025, 12), count = 12), highlight = 7) shouldBe
            listOf("Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov")
        labels(months(from = YearMonth.of(2026, 11), count = 2)) shouldBe listOf("Nov", "Dec")
    }

    @Test
    fun `from 13 to 24 months, each has its initial, and the one picked out its short name`() {
        labels(months(from = YearMonth.of(2025, 12), count = 13), highlight = 7) shouldBe
            listOf("D", "J", "F", "M", "A", "M", "J", "Jul", "A", "S", "O", "N", "D")
        labels(months(from = YearMonth.of(2025, 1), count = 24)) shouldBe
            List(2) { listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D") }.flatten()
    }

    @Test
    fun `over more months, only each January's year is written, and the month picked out with its own`() {
        // given: December 2024 to December 2026, then December 2023 to December 2026
        val over25 = months(from = YearMonth.of(2024, 12), count = 25)
        val over37 = months(from = YearMonth.of(2023, 12), count = 37)

        // then
        named(labels(over25, highlight = 7)) shouldBe mapOf(1 to "2025", 7 to "Jul 2025", 13 to "2026")
        named(labels(over37)) shouldBe mapOf(1 to "2024", 13 to "2025", 25 to "2026")
        // and a January picked out is written as any other month
        named(labels(over37, highlight = 13)) shouldBe mapOf(1 to "2024", 13 to "Jan 2025", 25 to "2026")
    }

    @Test
    fun `days and years are labeled as bars of them are`() {
        // given: Dec 1 to 17, the 5th picked out, and 3 years
        val days = List(17) { index -> LocalDate.of(2026, 12, index + 1).let { SavedBucket("$it", "Day $it") } }
        val years = listOf("2024", "2025", "2026").map { SavedBucket(it, it) }

        // then
        named(labels(days, highlight = 4)) shouldBe mapOf(0 to "1", 4 to "5", 7 to "8", 16 to "17")
        labels(years) shouldBe listOf("2024", "2025", "2026")
    }

    @Test
    fun `buckets this version doesn't know how to count go by their names`() {
        val weeks = listOf(SavedBucket("2026-W50", "Dec 7 - 13"), SavedBucket("2026-W51", "Dec 14 - 20"))
        labels(weeks) shouldBe listOf("Dec 7 - 13", "Dec 14 - 20")
    }

    @Test
    fun `labels that all fit all have room, two of them as near as the gap`() {
        // given: slots 30 wide, their labels in the middle, 4 apart
        withRoom(List(5) { 26 }, width = 150, highlight = 2, gap = 4) shouldBe setOf(0, 1, 2, 3, 4)
    }

    @Test
    fun `where labels don't all fit, the one picked out stays, or the first, and every other one from it`() {
        // given: slots 30 wide, their labels 2 apart
        val wide = List(5) { 28 }

        // then
        withRoom(wide, width = 150, highlight = 1, gap = 4) shouldBe setOf(1, 3)
        withRoom(wide, width = 150, highlight = null, gap = 4) shouldBe setOf(0, 2, 4)
    }

    @Test
    fun `beside a name, only the initials it comes near go`() {
        // given: slots 30 wide, a name of 56 on the third, from 47 to 103, and initials of 8
        withRoom(listOf(8, 8, 56, 8, 8), width = 150, highlight = 2, gap = 4) shouldBe setOf(0, 2, 4)
        // and one of 40, from 55 to 95, 6 from each
        withRoom(listOf(8, 8, 40, 8, 8), width = 150, highlight = 2, gap = 4) shouldBe setOf(0, 1, 2, 3, 4)
    }

    @Test
    fun `a name on a chart's last slot is kept inside it, and the initials it then comes near go`() {
        // given: a name of 50 centered on 135, moved back to end at 150, from 100 on
        withRoom(listOf(8, 8, 8, 8, 50), width = 150, highlight = 4, gap = 4) shouldBe setOf(0, 1, 2, 4)
    }

    private fun labels(buckets: List<SavedBucket>, highlight: Int? = null): List<String> {
        var labels = emptyList<String>()
        runComposeTest(present = { slotLabels(buckets, highlight) }, context = paparazzi.context) { labels = this }
        return labels
    }

    private fun months(from: YearMonth, count: Int): List<SavedBucket> =
        List(count) { index -> from.plusMonths(index.toLong()).let { SavedBucket("$it", "Month $it") } }

    // The slots with a label, by index.
    private fun named(labels: List<String>): Map<Int, String> =
        labels.withIndex().filter { it.value.isNotEmpty() }.associate { it.index to it.value }
}
