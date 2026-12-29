package com.nivy.transactions.investment

import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What the graph draws of an investment's value, of the money invested, and of what was gained or lost. */
class ValueGraphTest {

    @Test
    fun `the value goes straight, with a step where a tenth or more of it moved, and then with every move to now`() {
        // given: 50 in March are under a tenth of 1,000, 500 in May aren't, and 40 came in after the last update
        val graph = graphOf(Steady, from = "2026-01-20")

        // then: of the 120 days from March 21, May 11 is the 51st, by when 25.50 of the 60 gained had come
        line(graph) shouldBe listOf(
            "2026-01-20" to 1_000.0,
            "2026-03-21" to 1_090.0,
            "2026-05-11" to 1_115.5,
            "2026-05-11" to 1_615.5,
            "2026-07-19" to 1_650.0,
            "2026-09-01" to 1_650.0,
            "2026-09-01" to 1_690.0,
            "now" to 1_690.0,
        )
        graph.endsNow shouldBe true
        graph.value.last().points.last().amount shouldBe Steady.worthNow
        // the money invested steps with each move
        points(graph.invested) shouldBe listOf(
            "2026-01-20" to 1_000.0,
            "2026-03-01" to 1_000.0,
            "2026-03-01" to 1_050.0,
            "2026-05-11" to 1_050.0,
            "2026-05-11" to 1_550.0,
            "2026-09-01" to 1_550.0,
            "2026-09-01" to 1_590.0,
            "now" to 1_590.0,
        )
        graph.putIn.shouldBeNull()
        graph.loses shouldBe false
        graph.dotted shouldBe false
        graph.updates shouldBe listOf(
            GraphUpdate(0, at("2026-01-20"), total = 1_000.0, gain = 0.0, invested = 1_000.0),
            GraphUpdate(1, at("2026-03-21"), total = 1_090.0, gain = 40.0, invested = 1_050.0),
            GraphUpdate(2, at("2026-07-19"), total = 1_650.0, gain = 100.0, invested = 1_550.0),
        )
    }

    @Test
    fun `a range's line enters and leaves with the amounts it has there`() {
        // given: 30 days after March 21, and 91
        val graph = graphOf(Steady, from = "2026-04-20", to = "2026-06-20")

        // then
        line(graph) shouldBe listOf(
            "2026-04-20" to 1_105.0,
            "2026-05-11" to 1_115.5,
            "2026-05-11" to 1_615.5,
            "2026-06-20" to 1_635.5,
        )
        points(graph.invested) shouldBe listOf(
            "2026-04-20" to 1_050.0,
            "2026-05-11" to 1_050.0,
            "2026-05-11" to 1_550.0,
            "2026-06-20" to 1_550.0,
        )
        graph.updates.shouldBeEmpty()
        graph.endsNow shouldBe false
        graph.place(at("2026-04-20")) shouldBe 0f
        graph.place(at("2026-06-20")) shouldBe 1f
        // the 21st day of 61
        graph.place(at("2026-05-11")).toDouble() shouldBe (21 / 61.0 plusOrMinus 1e-6)

        // and one that starts at a step starts after it, one that ends at it has it
        line(graphOf(Steady, from = "2026-05-11", to = "2026-07-19")).first() shouldBe ("2026-05-11" to 1_615.5)
        line(graphOf(Steady, from = "2026-04-20", to = "2026-05-11")).last() shouldBe ("2026-05-11" to 1_615.5)
    }

    @Test
    fun `a graph of a single moment has a point`() {
        val graph = graphOf(Steady, from = "2026-03-21", to = "2026-03-21")

        line(graph) shouldBe listOf("2026-03-21" to 1_090.0)
        points(graph.invested) shouldBe listOf("2026-03-21" to 1_050.0)
        graph.updates.map { it.index } shouldBe listOf(1)
        graph.place(at("2026-03-21")) shouldBe 1f
    }

    @Test
    fun `an exact tenth is a step, and with nothing in it any move is one`() {
        // given: 0.30 of 3.00, then 5.00 of nothing
        val tenth = history(
            moves = listOf(move("2026-01-01", 3.0), move("2026-03-02", 0.3)),
            updates = listOf(update("2026-01-01", 3.0), update("2026-05-01", 3.3)),
        )
        val empty = history(
            moves = listOf(move("2026-03-02", 5.0)),
            updates = listOf(update("2026-01-01", 0.0), update("2026-05-01", 5.0)),
        )

        // then
        line(graphOf(tenth, from = "2026-01-01", to = "2026-05-01")).filter { it.first == "2026-03-02" } shouldBe
            listOf("2026-03-02" to 3.0, "2026-03-02" to 3.3)
        line(graphOf(empty, from = "2026-01-01", to = "2026-05-01")).filter { it.first == "2026-03-02" } shouldBe
            listOf("2026-03-02" to 0.0, "2026-03-02" to 5.0)
    }

    @Test
    fun `a transfer on the day of an update steps before it, or after`() {
        // given: 500 in two hours before the second update, 300 two hours after it
        val history = history(
            moves = listOf(
                move("2026-06-01", 1_000.0),
                move("2026-08-01T08:00:00Z", 500.0),
                move("2026-08-01T12:00:00Z", 300.0),
            ),
            updates = listOf(update("2026-06-01", 1_000.0), update("2026-08-01", 1_500.0)),
        )

        // then
        val graph = graphOf(history, from = "2026-06-01")
        graph.value.single().points.map { it.amount } shouldBe
            listOf(1_000.0, 1_000.0, 1_500.0, 1_500.0, 1_500.0, 1_800.0, 1_800.0)
        graph.value.single().points[1].time shouldBe at("2026-08-01T08:00:00Z")
        graph.value.single().points[5].time shouldBe at("2026-08-01T12:00:00Z")
    }

    @Test
    fun `two updates at one time are a step`() {
        val history = history(
            moves = listOf(move("2026-01-01", 1_000.0)),
            updates = listOf(
                update("2026-01-01", 1_000.0),
                update("2026-03-02", 1_100.0),
                update("2026-03-02", 1_250.0),
                update("2026-05-01", 1_300.0),
            ),
        )

        line(graphOf(history, from = "2026-01-01", to = "2026-05-01")) shouldBe listOf(
            "2026-01-01" to 1_000.0,
            "2026-03-02" to 1_100.0,
            "2026-03-02" to 1_250.0,
            "2026-05-01" to 1_300.0,
        )
        // also at the start of the line
        line(graphOf(history, from = "2026-03-02", to = "2026-05-01")) shouldBe listOf(
            "2026-03-02" to 1_100.0,
            "2026-03-02" to 1_250.0,
            "2026-05-01" to 1_300.0,
        )
    }

    @Test
    fun `more taken out than the line had come to takes it to zero, not below`() {
        // given: 1,000 grown to 1,500 and all taken out half way to the next update, or to 100 again
        fun lineTo(value: Double) = line(
            graphOf(
                history(
                    moves = listOf(move("2026-01-01", 1_000.0), move("2026-03-02", -1_500.0)),
                    updates = listOf(update("2026-01-01", 1_000.0), update("2026-05-01", value)),
                ),
                from = "2026-01-01",
                to = "2026-05-01",
            )
        )

        // then
        lineTo(0.0) shouldBe listOf(
            "2026-01-01" to 1_000.0,
            "2026-03-02" to 1_250.0,
            "2026-03-02" to 0.0,
            "2026-05-01" to 0.0,
        )
        // 200 below at first, and up by 5 a day
        lineTo(100.0) shouldBe listOf(
            "2026-01-01" to 1_000.0,
            "2026-03-02" to 1_300.0,
            "2026-03-02" to 0.0,
            "2026-04-11" to 0.0,
            "2026-05-01" to 100.0,
        )
    }

    @Test
    fun `more than 183 days without an update are dotted, between two or since the last`() {
        // given: 183 days, then 184, then a week to now
        val history = history(
            moves = listOf(move("2025-01-01", 1_000.0)),
            updates = listOf(
                update("2025-01-01", 1_000.0),
                update("2025-07-03", 1_010.0),
                update("2026-01-03", 1_020.0),
                update("2026-11-17", 1_030.0),
            ),
        )

        // then: alike ones are in one
        val graph = graphOf(history, from = "2025-01-01")
        graph.value.map { it.dotted to points(it.points).map { (day, _) -> day } } shouldBe listOf(
            false to listOf("2025-01-01", "2025-07-03"),
            true to listOf("2025-07-03", "2026-01-03", "2026-11-17"),
            false to listOf("2026-11-17", "now"),
        )
        graph.dotted shouldBe true
        // where none of the dots are, none are told of
        graphOf(history, from = "2026-11-17").dotted shouldBe false
        graphOf(history, from = "2025-01-01", to = "2025-07-03").dotted shouldBe false

        // and since the last
        val left = history.copy(updates = valueHistory(history.updates.take(1), emptyList(), history.now).updates)
        graphOf(left, from = "2025-01-01").value.map { it.dotted } shouldBe listOf(true)
    }

    @Test
    fun `it's a loss while the gain, going evenly between updates, is below zero`() {
        // given: 100 gained, then 100 lost, then 300 gained, a hundred days apart
        val history = history(
            moves = listOf(move("2025-12-01", 1_000.0)),
            updates = listOf(
                update("2026-01-01", 1_100.0),
                update("2026-04-11", 900.0),
                update("2026-07-20", 1_300.0),
            ),
        )

        // then: below zero half way to the second, and up to a quarter of the way to the third
        val graph = graphOf(history, from = "2026-01-01")
        graph.losses shouldBe listOf(TimeSpan(at("2026-02-20"), at("2026-05-06")))
        graph.loses shouldBe true
        graphOf(history, from = "2026-04-01", to = "2026-05-01").losses shouldBe
            listOf(TimeSpan(at("2026-04-01"), at("2026-05-01")))
        graphOf(history, from = "2026-06-01").losses.shouldBeEmpty()

        // It's a gain on either side of it.
        graph.gains shouldBe true
        graphOf(history, from = "2026-02-20", to = "2026-05-06").gains shouldBe false
        graphOf(history, from = "2026-02-20", to = "2026-05-07").gains shouldBe true
        graphOf(history, from = "2026-02-19", to = "2026-05-06").gains shouldBe true
    }

    @Test
    fun `a gain of less than half a cent isn't there, nor is one where there was only a loss`() {
        fun gainsAt(value: Double) = graphOf(
            history(
                moves = listOf(move("2026-01-01", 1_000.0)),
                updates = listOf(update("2026-01-01", 1_000.0), update("2026-04-11", value)),
            ),
            from = "2026-01-01",
        ).gains

        gainsAt(1_000.0) shouldBe false
        gainsAt(1_000.004) shouldBe false
        gainsAt(1_000.01) shouldBe true
        gainsAt(990.0) shouldBe false
    }

    @Test
    fun `a loss at the last update goes on to now, and one of less than half a cent isn't there`() {
        fun lossesAt(value: Double) = graphOf(
            history(
                moves = listOf(move("2026-01-01", 1_000.0)),
                updates = listOf(update("2026-01-01", 1_000.0), update("2026-04-11", value)),
            ),
            from = "2026-01-01",
        ).losses

        lossesAt(0.0) shouldBe listOf(TimeSpan(at("2026-01-01"), Now.utcNow()))
        lossesAt(999.9).size shouldBe 1
        lossesAt(999.996).shouldBeEmpty()
    }

    @Test
    fun `a line that passes under the money invested isn't a loss on its own`() {
        // given: 90 put in at once, too little for a step, and 10 gained by the second update
        val history = history(
            moves = listOf(move("2026-01-01", 1_000.0), move("2026-01-06", 90.0)),
            updates = listOf(update("2026-01-01", 1_000.0), update("2026-04-11", 1_100.0)),
        )

        // then: the line is at 1,010 when the money invested is 1,090
        val graph = graphOf(history, from = "2026-01-11", to = "2026-04-11")
        graph.value.first().points.first().amount shouldBe (1_010.0 plusOrMinus 1e-9)
        graph.invested.first().amount shouldBe 1_090.0
        graph.losses.shouldBeEmpty()
    }

    @Test
    fun `with cash the money put in is a line of its own, only where there's some`() {
        // given: 400 of the 1,000 wait as cash, 200 more in February, and all of it is invested by May
        val history = history(
            moves = listOf(move("2026-01-01", 1_000.0), move("2026-02-01", 200.0)),
            updates = listOf(
                update("2026-01-01", 600.0, cash = 400.0),
                update("2026-05-01", 1_260.0),
            ),
        )

        // then
        val graph = graphOf(history, from = "2026-01-01")
        points(graph.invested) shouldBe listOf(
            "2026-01-01" to 600.0,
            "2026-05-01" to 600.0,
            "2026-05-01" to 1_200.0,
            "now" to 1_200.0,
        )
        graph.putIn?.let(::points) shouldBe listOf(
            "2026-01-01" to 1_000.0,
            "2026-02-01" to 1_000.0,
            "2026-02-01" to 1_200.0,
            "now" to 1_200.0,
        )
        graph.updates.map { it.gain to it.invested } shouldBe listOf(0.0 to 600.0, 60.0 to 1_200.0)
        graph.investedAmounts.toSet() shouldBe setOf(600.0, 1_200.0, 1_000.0)
        graph.valueAmounts.toSet() shouldBe setOf(1_000.0, 1_015.5, 1_215.5, 1_260.0)
        graphOf(history, from = "2026-06-01").putIn.shouldBeNull()
    }

    @Test
    fun `the line goes through every update, and never goes back`() {
        listOf(Steady, history(Steady.moves + move("2026-07-19", -1_000.0), Steady.updates)).forEach { history ->
            val all = graphOf(history, from = "2026-01-20").value.flatMap { it.points }
            withClue(history) {
                history.updates.forEach { update -> (GraphPoint(update.time, update.total) in all) shouldBe true }
                all.zipWithNext().all { (one, next) -> one.time <= next.time } shouldBe true
            }
        }
    }

    private fun graphOf(history: ValueHistory, from: String, to: String? = null) =
        history.graph(at(from), to?.let(::at) ?: history.now, NivyCurrency.fromCode("EUR"))

    // Its corners, those two parts share once.
    private fun line(graph: ValueGraph): List<Pair<String, Double>> {
        val all = graph.value.flatMap { it.points }
        return points(all.filterIndexed { index, point -> point != all.getOrNull(index - 1) })
    }

    // Each point's day, all being at 10 in the morning but now's, and its amount.
    private fun points(points: List<GraphPoint>) = points.map {
        val day = it.time.toString().substringBefore('T')
        (if (it.time == Now.utcNow()) "now" else day.also { _ -> it.time shouldBe at(day) }) to it.amount
    }

    private companion object {
        // 1,000 in January, 50 in March, 500 in May and 40 in September, and three updates.
        val Steady = history(
            moves = listOf(
                move("2026-01-10", 1_000.0),
                move("2026-03-01", 50.0),
                move("2026-05-11", 500.0),
                move("2026-09-01", 40.0),
            ),
            updates = listOf(
                update("2026-01-20", 1_000.0),
                update("2026-03-21", 1_090.0),
                update("2026-07-19", 1_650.0),
            ),
        )
    }
}
