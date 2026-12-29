package com.nivy.transactions.investment

import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.data.model.FromToTimeRange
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
        // 14 days of November are too few at the end, 15 are enough, and so are 16 of August.
        names(ValueRange.ThreeMonths, "2026-08-16T00:00:00Z", "2026-11-14T12:00:00Z") shouldBe
            listOf("Aug", "Sep", "Oct")
        names(ValueRange.ThreeMonths, "2026-08-16T00:00:00Z", "2026-11-15T12:00:00Z") shouldBe
            listOf("Aug", "Sep", "Oct", "Nov")
        // A year that starts and ends in the middle of a month names it once, at its end.
        names(ValueRange.Year, "2025-11-15T00:00:00Z", "2026-11-15T12:00:00Z") shouldBe listOf(
            "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov",
        )
    }

    @Test
    fun `a month's name is under the middle of the part of it there is`() {
        // given: 30 days, of which November has the last 20
        val dates = graphDates(ValueRange.ThreeMonths, range("2026-10-22T00:00:00Z", "2026-11-21T00:00:00Z"), Utc)

        dates.marks.single().place shouldBe (20f / 30 plusOrMinus 0.001f)
    }

    @Test
    fun `all of it has its two dates while it's short, its months up to 13, then the Januaries`() {
        fun all(from: String) = names(ValueRange.All, "${from}T10:00:00Z", Today)

        all("2026-08-24") shouldBe listOf("Aug 24", "Sep 1", "Oct 1", "Nov 1", "Nov 24")
        // 93 days
        all("2026-08-23") shouldBe listOf("Sep", "Oct", "Nov")
        // 13 months: the last 12 of them
        all("2025-10-24").size shouldBe 12
        all("2025-10-23") shouldBe listOf("Oct 2025", "Jan 2026")
        // over three years, the years alone
        all("2023-11-24") shouldBe listOf("Nov 2023", "Jan 2024", "Jan 2025", "Jan 2026")
        all("2023-11-23") shouldBe listOf("2023", "2024", "2025", "2026")
    }

    @Test
    fun `dates of one's own are at the graph's ends, however long it is`() {
        fun own(from: String, to: String) =
            names(ValueRange.Own(period(from, to)), "${from}T00:00:00Z", "${to}T23:59:59Z")

        own("2025-12-20", "2026-01-10") shouldBe listOf("Dec 20, 2025", "Jan 1", "Jan 10")
        // 92 days between them, then more
        own("2026-06-10", "2026-09-10") shouldBe listOf("Jun 10", "Jul 1", "Aug 1", "Sep 1", "Sep 10")
        own("2026-06-10", "2026-09-11") shouldBe listOf("Jun 2026", "Sep 2026")
        own("2024-04-01", "2026-06-30") shouldBe listOf("Apr 2024", "Jan 2025", "Jan 2026", "Jun 2026")
        // Its own are at the edges, the others where they start.
        val dates = graphDates(TwoWeeks, range("2026-10-30T00:00:00Z", "2026-11-14T00:00:00Z"), Utc)
        dates.marks.map { it.place }.zip(listOf(0f, 2f / 15, 1f)) { place, expected ->
            place shouldBe (expected plusOrMinus 0.001f)
        }
        dates.ends shouldBe true
    }

    @Test
    fun `a single day is named once, and with nothing to draw the dates picked are`() {
        names(TwoWeeks, "2026-11-22T00:00:00Z", "2026-11-22T23:59:59Z") shouldBe listOf("Nov 22")
        names(TwoWeeks, from = null, to = "2024-06-19T23:59:59Z") shouldBe listOf("Jun 19, 2024")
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
