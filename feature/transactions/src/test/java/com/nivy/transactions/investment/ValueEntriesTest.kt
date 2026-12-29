package com.nivy.transactions.investment

import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.transactions.ValueEntry
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** The values entered as the page lists them, each with what changed since the one before. */
class ValueEntriesTest {

    @Test
    fun `each says what moved since the one before, and how much more was gained`() {
        // given: 1,000 in, 300 more and 100 out in between, then 200 out
        val values = listOf(
            value("2026-02-10", 1_040.0),
            value("2026-04-10", 1_150.0, cash = 150.0),
            value("2026-06-10", 1_050.0),
        )
        val moves = listOf(
            move("2026-02-01", 1_000.0),
            move("2026-03-01", 300.0),
            move("2026-04-01", -100.0),
            move("2026-05-01", -200.0),
        )

        // then
        entries(moves, values) shouldBe listOf(
            ValueEntry(values[0], invested = 1_000.0, since = null, moved = 0.0, change = 40.0),
            ValueEntry(values[1], invested = 1_050.0, since = at("2026-02-10"), moved = 200.0, change = 60.0),
            ValueEntry(values[2], invested = 1_000.0, since = at("2026-04-10"), moved = -200.0, change = -50.0),
        )
    }

    @Test
    fun `a transfer on the day of a value is in it when it came before, or in the next`() {
        // given
        val values = listOf(value("2026-02-10", 1_000.0), value("2026-03-10", 1_520.0), value("2026-04-10", 1_620.0))
        val moves = listOf(
            move("2026-02-01", 1_000.0),
            move("2026-03-10T08:00:00Z", 500.0),
            move("2026-03-10T12:00:00Z", 100.0),
        )

        // then
        entries(moves, values).map { it.moved to it.change } shouldBe
            listOf(0.0 to 0.0, 500.0 to 20.0, 100.0 to 0.0)
    }

    @Test
    fun `of two at one time, the second changes the gain and nothing moved`() {
        val values = listOf(value("2026-02-10", 1_000.0), value("2026-02-10", 1_030.0))

        entries(listOf(move("2026-02-01", 1_000.0)), values).last() shouldBe
            ValueEntry(values[1], invested = 1_000.0, since = at("2026-02-10"), moved = 0.0, change = 30.0)
    }

    @Test
    fun `one dated after now is listed too, on the money put in by now`() {
        val values = listOf(value("2026-02-10", 1_000.0), value("2027-02-10", 1_030.0))

        entries(listOf(move("2026-02-01", 1_000.0), move("2027-01-01", 200.0)), values).last() shouldBe
            ValueEntry(values[1], invested = 1_000.0, since = at("2026-02-10"), moved = 0.0, change = 30.0)
    }

    private fun entries(moves: List<Move>, values: List<AccountValue>) =
        history(moves, values.map(AccountValue::toUpdate)).entriesOf(values)

    private fun value(day: String, amount: Double, cash: Double? = null) = AccountValue(
        id = AccountValueId(UUID.randomUUID()),
        account = Broker,
        time = at(day),
        value = NonNegativeDouble.unsafe(amount),
        cash = cash?.let(NonNegativeDouble::unsafe),
    )

    private companion object {
        val Broker = AccountId(UUID.randomUUID())
    }
}
