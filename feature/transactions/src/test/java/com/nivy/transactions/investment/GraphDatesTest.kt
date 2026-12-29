package com.nivy.transactions.investment

import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.data.model.FromToTimeRange
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** The dates under an investment's graph, as of November 24, 2026: what's named, how, and where. */
class GraphDatesTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Test
    fun `three months and a year have their months, those with half their days or more`() {
        names(ValueRange.ThreeMonths, "2026-08-24T00:00:00Z", Today) shouldBe listOf("Sep", "Oct", "Nov")
        names(ValueRange.ThreeMonths, "2026-08-16T00:00:00Z", "2026-11-14T12:00:00Z") shouldBe
            listOf("Aug", "Sep", "Oct")
        // 14 days of November are too few at the end, 15 are enough, and so are 16 of August.
        names(ValueRange.ThreeMonths, "2026-08-16T00:00:00Z", "2026-11-15T12:00:00Z") shouldBe
            listOf("Aug", "Sep", "Oct", "Nov")
        names(ValueRange.Year, "2025-11-24T00:00:00Z", Today) shouldBe listOf(
            "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov",
        )
    }

    @Test
    fun `a year that starts and ends in the middle of a month names it once, at its end`() {
        names(ValueRange.Year, "2025-11-15T00:00:00Z", "2026-11-15T12:00:00Z") shouldBe listOf(
            "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov",
        )
    }

    @Test
    fun `a month's name is under the middle of the part of it there is`() {
        // given: 30 days, of which November has the last 20
        val dates = graphDates(ValueRange.ThreeMonths, range("2026-10-22T00:00:00Z", "2026-11-21T00:00:00Z"), Utc)

        dates.marks.map { it.day.monthValue } shouldBe listOf(11)
        dates.marks.single().place shouldBe (20f / 30 plusOrMinus 0.001f)
    }

    @Test
    fun `all of it has its two dates while it's short, its months up to 13, then the Januaries`() {
        fun all(from: String) = names(ValueRange.All, "${from}T10:00:00Z", Today)

        all("2026-11-10") shouldBe listOf("Nov 10", "Nov 24")
        all("2026-08-24") shouldBe listOf("Aug 24", "Sep 1", "Oct 1", "Nov 1", "Nov 24")
        // 93 days
        all("2026-08-23") shouldBe listOf("Sep", "Oct", "Nov")
        all("2026-02-10") shouldBe listOf("Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov")
        // 13 months: the last 12 of them
        all("2025-10-24").size shouldBe 12
        all("2025-10-23") shouldBe listOf("Oct 2025", "Jan 2026")
        all("2024-11-01") shouldBe listOf("Nov 2024", "Jan 2025", "Jan 2026")
        // over three years, the years alone
        all("2023-11-24") shouldBe listOf("Nov 2023", "Jan 2024", "Jan 2025", "Jan 2026")
        all("2023-11-23") shouldBe listOf("2023", "2024", "2025", "2026")
    }

    @Test
    fun `dates of one's own are at the graph's ends, however long it is`() {
        fun own(from: String, to: String) =
            names(ValueRange.Own(period(from, to)), "${from}T00:00:00Z", "${to}T23:59:59Z")

        own("2026-10-20", "2026-11-18") shouldBe listOf("Oct 20", "Nov 1", "Nov 18")
        own("2026-11-01", "2026-11-18") shouldBe listOf("Nov 1", "Nov 18")
        own("2025-12-20", "2026-01-10") shouldBe listOf("Dec 20, 2025", "Jan 1", "Jan 10")
        // 92 days between them, then more
        own("2026-06-10", "2026-09-10") shouldBe listOf("Jun 10", "Jul 1", "Aug 1", "Sep 1", "Sep 10")
        own("2026-06-10", "2026-09-11") shouldBe listOf("Jun 2026", "Sep 2026")
        own("2023-04-01", "2026-06-30") shouldBe
            listOf("Apr 2023", "Jan 2024", "Jan 2025", "Jan 2026", "Jun 2026")
        // Its own are at the edges, the others where they start.
        val dates = graphDates(TwoWeeks, range("2026-10-30T00:00:00Z", "2026-11-14T00:00:00Z"), Utc)
        dates.marks.map { it.place }.zip(listOf(0f, 2f / 15, 1f)) { place, expected ->
            place shouldBe (expected plusOrMinus 0.001f)
        }
        dates.ends shouldBe true
    }

    @Test
    fun `a single day is named once, and with nothing to draw the dates picked are`() {
        names(TwoWeeks, "2026-11-22T10:00:00Z", "2026-11-22T10:00:00Z") shouldBe listOf("Nov 22")
        names(TwoWeeks, "2026-11-22T00:00:00Z", "2026-11-22T23:59:59Z") shouldBe listOf("Nov 22")

        names(TwoWeeks, from = null, to = "2024-06-19T23:59:59Z") shouldBe listOf("Jun 19, 2024")
        names(TwoWeeks, from = "2027-01-03T00:00:00Z", to = null) shouldBe listOf("Jan 3, 2027")
        names(TwoWeeks, from = null, to = null) shouldBe emptyList()
    }

    @Test
    fun `the days are the phone's, where they start`() {
        // given: in Tokyo November 1 starts at 15:00 of the day before, in UTC
        val tokyo = StandardTimeConverter(HistorySample.clock("2026-11-24T12:00", zone = "Asia/Tokyo"))

        // when
        val dates = graphDates(TwoWeeks, range("2026-10-29T15:00:00Z", "2026-11-14T14:59:59Z"), tokyo)

        // then
        dates.marks.map { it.day.toString() } shouldBe listOf("2026-10-30", "2026-11-01", "2026-11-14")
        dates.marks[1].place shouldBe (2f / 16 plusOrMinus 0.001f)
    }

    @Test
    fun `between the two at the ends, as many as have room, evenly`() {
        fun shown(places: List<Float>, width: Int, label: Int = 40) =
            betweenEnds(places, places.map { label }, width, gap = 8)
        val fifths = listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)

        shown(fifths, width = 400) shouldBe listOf(0, 1, 2, 3, 4, 5)
        // The second is right beside the first, which starts at the edge, and so are the last two.
        shown(fifths, width = 300) shouldBe listOf(0, 2, 3, 5)
        // Those two are 6 apart.
        shown(fifths, width = 230) shouldBe listOf(0, 2, 5)
        shown(fifths, width = 88) shouldBe listOf(0, 5)
        shown(listOf(0f, 1f), width = 88) shouldBe listOf(0, 1)
        shown(listOf(0.5f), width = 88) shouldBe listOf(0)
        // One too near to an end goes, and the others stay.
        shown(listOf(0f, 0.05f, 0.5f, 0.98f, 1f), width = 400) shouldBe listOf(0, 2, 4)
        // None of those shown is nearer than the gap to the next, whatever the width.
        (90..600).forEach { width ->
            val lefts = shown(fifths, width).map { (fifths[it] * width - 20).coerceIn(0f, width - 40f) }
            withClue("$width wide: $lefts") { lefts.zipWithNext().all { (a, b) -> a + 48 <= b } shouldBe true }
        }
    }

    private fun names(range: ValueRange, from: String?, to: String?): List<String> {
        val dates = graphDates(range, range(from, to), Utc)
        return wordsOn(Now, paparazzi.context) { dates.marks.map { nameOf(it) } }
    }

    private fun range(from: String?, to: String?) = FromToTimeRange(from?.let(::at), to?.let(::at))

    private companion object {
        const val Today = "2026-11-24T12:00:00Z"
        val TwoWeeks = GraphSample.TwoWeeks
    }
}
