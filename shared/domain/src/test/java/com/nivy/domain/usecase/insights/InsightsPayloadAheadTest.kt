package com.nivy.domain.usecase.insights

import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import java.time.LocalDateTime

/**
 * The balance a payload sends from today to the month's last day, whatever its period, on
 * [InsightsPayloadFixture]: each day's as the Balance screen's month counts it, with what's planned
 * and what's charged later, the balance on the last day and the lowest it goes before then.
 */
class InsightsPayloadAheadTest : InsightsPayloadFixture() {
    @Test
    fun `the balance ahead adds what's planned and charged later, and goes lowest where it dips`() = runTest {
        // given: 2,800.00 in the bank today, the 15th
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        numbers.income(bank, 3_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 200.0, on = at("2026-11-03"))
        // A card's purchase charged on the 18th, a payment due on the 20th, one on the 22nd from an
        // account out of the balance, which never leaves it, and income planned for the 25th
        numbers.expense(bank, 100.0, on = at("2026-11-18"))
        numbers.planned(bank, TransactionType.EXPENSE, 1_000.0, due = at("2026-11-20"))
        numbers.planned(hidden, TransactionType.EXPENSE, 50.0, due = at("2026-11-22"))
        numbers.planned(bank, TransactionType.INCOME, 1_500.0, due = at("2026-11-25"))

        // when: whatever the period
        val payload = payload(from = at("2026-10-01"), to = at("2026-10-31"))

        // then: down to 1,700.00 on the 20th, then up to 3,200.00 by the month's last day
        payload.balance.now shouldBe 2_800.0
        payload.ahead shouldBe BalanceAhead(until = "Nov 30", end = 3_200.0, lowest = LowestBalance(1_700.0, "Nov 20"))
        payload.lookup("ahead.until") shouldBe FigureValue.Text("Nov 30")
        payload.lookup("ahead.end") shouldBe FigureValue.Amount(3_200.0)
        payload.lookup("ahead.lowest") shouldBe FigureValue.Amount(1_700.0)
        payload.lookup("ahead.lowestDay") shouldBe FigureValue.Text("Nov 20")
        // Each says it counts only what's planned in those accounts and charged later, and goes with today's figures
        listOf("ahead.end", "ahead.lowest").forEach { id ->
            payload.figures.getValue(id).what shouldContain "only the planned payments of those accounts"
            payload.figures.getValue(id).what shouldContain "before any other spending to come"
        }
        val now = Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("now").jsonObject
        now.getValue("figures").jsonObject.keys shouldContain "ahead.lowestDay"
    }

    @Test
    fun `the balance ahead has what planned transfers take out of it, and bring it`() = runTest {
        // given: 300.00 to put aside on the 20th, 50.00 back on the 25th, and 40.00 to cash, in the balance too
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        numbers.income(bank, 1_000.0, on = at("2026-11-01"))
        numbers.plannedTransfer(bank, hidden, 300.0, due = at("2026-11-20"))
        numbers.plannedTransfer(bank, numbers.account("Cash"), 40.0, due = at("2026-11-22"))
        numbers.plannedTransfer(hidden, bank, 50.0, due = at("2026-11-25"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.ahead shouldBe BalanceAhead(until = "Nov 30", end = 750.0, lowest = LowestBalance(700.0, "Nov 20"))
    }

    @Test
    fun `with nothing ahead there's no balance ahead, and above today all the way there's no lowest`() = runTest {
        // given: nothing planned or charged later
        val bank = numbers.account("Bank")
        numbers.income(bank, 1_000.0, on = at("2026-11-01"))

        // when
        val nothingAhead = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        nothingAhead.ahead.shouldBeNull()
        nothingAhead.lookup("ahead.end").shouldBeNull()

        // when: income is planned for the 20th
        numbers.planned(bank, TransactionType.INCOME, 500.0, due = at("2026-11-20"))
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.ahead shouldBe BalanceAhead(until = "Nov 30", end = 1_500.0, lowest = null)
        payload.lookup("ahead.end") shouldBe FigureValue.Amount(1_500.0)
        payload.lookup("ahead.lowest").shouldBeNull()
        payload.lookup("ahead.lowestDay").shouldBeNull()
    }

    @Test
    fun `a payment overdue this month counts from tomorrow on, one overdue since last month doesn't`() = runTest {
        // given: one due on the 5th, still unpaid, and one due last month
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2026-10-01"))
        numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-11-05"))
        numbers.planned(bank, TransactionType.EXPENSE, 80.0, due = at("2026-10-28"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: 300.00 less from tomorrow on, as the Balance screen's month has it; what's planned
        // from tomorrow has none of it
        payload.ahead shouldBe BalanceAhead(until = "Nov 30", end = 1_700.0, lowest = LowestBalance(1_700.0, "Nov 16"))
        payload.planned.shouldBeNull()
    }

    @Test
    fun `a planned payment on a card counts from the day the card charges it`() = runTest {
        // given: due in October, charged on November 20th, and due in November, charged on December 20th
        val bank = numbers.account("Bank")
        val card = numbers.card(bank, chargeDay = 20)
        numbers.income(bank, 2_000.0, on = at("2026-10-01"))
        numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-10-28"), card = card)
        numbers.planned(bank, TransactionType.EXPENSE, 80.0, due = at("2026-11-18"), card = card)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.ahead shouldBe BalanceAhead(until = "Nov 30", end = 1_700.0, lowest = LowestBalance(1_700.0, "Nov 20"))
        payload.planned shouldBe Planned(until = "Nov 30", outCount = 1, outTotal = 300.0, inCount = 0, inTotal = 0.0)
    }

    @Test
    fun `on the month's last day there's no balance ahead`() = runTest {
        // given: a payment due today, and one next month
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-11-30"))
        numbers.planned(bank, TransactionType.EXPENSE, 100.0, due = at("2026-12-02"))
        val november30 = useCase(FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0)))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"), useCase = november30)

        // then
        payload.ahead.shouldBeNull()
        listOf("ahead.until", "ahead.end", "ahead.lowest", "ahead.lowestDay").forEach {
            payload.lookup(it).shouldBeNull()
        }
    }

    @Test
    fun `with months starting on the 27th, the balance ahead runs to the 26th, from the 27th's payments`() =
        runTest {
            // given: this month started on October 27th, and ends on November 26th
            val bank = numbers.account("Bank")
            salary = 2_000.0
            numbers.income(bank, 2_000.0, on = at("2026-10-20"))
            // Overdue from before this month began, overdue since, due on its last day, and next month's
            numbers.planned(bank, TransactionType.EXPENSE, 100.0, due = at("2026-10-25"))
            numbers.planned(bank, TransactionType.EXPENSE, 200.0, due = at("2026-10-28"))
            numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-11-26"))
            numbers.planned(bank, TransactionType.EXPENSE, 400.0, due = at("2026-11-27"))

            // when
            val payload = payload(from = at("2026-10-27"), to = at("2026-11-26"), startDayOfMonth = 27)

            // then: the payments due since October 27th, down to 1,500.00 on its last day
            payload.ahead shouldBe
                BalanceAhead(until = "Nov 26", end = 1_500.0, lowest = LowestBalance(1_500.0, "Nov 26"))
            // and the split's days left are the 11 after today, to the 26th
            payload.split?.daysLeft shouldBe 11
            payload.lookup("split.leftADay") shouldBe FigureValue.Amount(cents(payload.split!!.left / 11))
        }
}
