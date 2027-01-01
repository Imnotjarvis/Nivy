package com.nivy.domain.usecase.insights

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/**
 * What a payload holds of each budget a bucket at a time, on [InsightsPayloadFixture]: what it spent
 * in each bucket, counted as Budgets counts it over the period, of every account or of those it's
 * set to, and its amount a month as it's set today.
 */
class InsightsPayloadBudgetsTest : InsightsPayloadFixture() {
    @Test
    fun `each budget's spending goes a bucket at a time, counted as its spending over the period is`() = runTest {
        // given: tracked from August 1st, a budget for groceries and one for all spending
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        val groceries = category("Groceries")
        budget("Food", 100.0, listOf(groceries), order = 0.0)
        budget("Everything", 500.0, emptyList(), order = 1.0)
        numbers.income(bank, 3_000.0, on = at("2026-08-01"))
        numbers.expense(bank, 120.0, on = at("2026-08-10"), category = groceries)
        numbers.expense(bank, 80.0, on = at("2026-09-10"), category = groceries)
        numbers.expense(bank, 200.0, on = at("2026-09-12"))
        // Out of the balance, a budget still counts it; left out of the statistics, it doesn't
        numbers.expense(hidden, 30.0, on = at("2026-10-05"), category = groceries)
        numbers.expense(bank, 1_000.0, on = at("2026-10-06"), leftOut = true)
        numbers.expense(bank, 45.0, on = at("2026-11-02"), category = groceries)
        // A card's purchase charged on the 25th counts in the month it's charged in, as Budgets has it
        numbers.expense(bank, 15.0, on = at("2026-11-25"), category = groceries)

        // when: August to November, a total a month
        val payload = payload(from = at("2026-08-01"), to = at("2026-11-30"))

        // then
        payload.buckets.map { it.key } shouldBe listOf("2026-08", "2026-09", "2026-10", "2026-11")
        val (food, everything) = payload.budgets!!.items
        food.byBucket shouldBe listOf(120.0, 80.0, 30.0, 60.0)
        everything.byBucket shouldBe listOf(120.0, 280.0, 30.0, 60.0)
        // Each one's months add up to what it spent over the period
        food.spent shouldBe 290.0
        everything.spent shouldBe 490.0
        payload.lookup("budget.1.2026-09") shouldBe FigureValue.Amount(80.0)
        payload.lookup("budget.2.2026-09") shouldBe FigureValue.Amount(280.0)
        payload.lookup("budget.1.2026-11") shouldBe FigureValue.Amount(60.0)
        // beside its figures, by their own ids
        payload.lookup("budget.1.spent") shouldBe FigureValue.Amount(290.0)
        payload.lookup("budget.1.overMonths") shouldBe FigureValue.Count(1.0)
        payload.series.getValue("budget.1").what shouldBe
            "Groceries budget, spent by month as the Budgets screen counts it, of every account"
        val series = Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("series").jsonObject
        series.getValue("budget.2").jsonObject.getValue("values") shouldBe Json.parseToJsonElement("[120, 280, 30, 60]")
    }

    @Test
    fun `a budget set to some accounts counts only their expenses, a bucket at a time too`() = runTest {
        // given: a groceries budget set to the bank, and groceries bought with the card too
        val bank = numbers.account("Bank")
        val card = numbers.account("Card")
        val groceries = category("Groceries")
        budget("Bank food", 200.0, listOf(groceries), order = 0.0, accounts = listOf(bank))
        numbers.income(bank, 3_000.0, on = at("2026-08-01"))
        numbers.expense(bank, 150.0, on = at("2026-09-10"), category = groceries)
        numbers.expense(card, 90.0, on = at("2026-09-11"), category = groceries)
        numbers.expense(bank, 60.0, on = at("2026-10-10"), category = groceries)

        // when
        val payload = payload(from = at("2026-08-01"), to = at("2026-11-30"))

        // then: the card's groceries are in the spending, not in the budget
        val budget = payload.budgets!!.items.single()
        budget.everyAccount shouldBe false
        budget.byBucket shouldBe listOf(0.0, 150.0, 60.0, 0.0)
        budget.spent shouldBe 210.0
        payload.lookup("spending.2026-09") shouldBe FigureValue.Amount(240.0)
        payload.series.getValue("budget.1").what shouldContain "of the accounts it's set to"
        payload.figures.getValue("budget.1.spent").what shouldContain "of the accounts it's set to"
    }

    @Test
    fun `budgets overlap, a total budget and a category's both counting the same expense`() = runTest {
        // given: a budget for all spending and one for groceries
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        budget("Everything", 1_000.0, emptyList(), order = 0.0)
        budget("Food", 300.0, listOf(groceries), order = 1.0)
        numbers.income(bank, 3_000.0, on = at("2026-08-01"))
        numbers.expense(bank, 250.0, on = at("2026-10-10"), category = groceries)
        numbers.expense(bank, 100.0, on = at("2026-10-12"))

        // when
        val payload = payload(from = at("2026-08-01"), to = at("2026-11-30"))

        // then: the groceries count in both, so the budgets come to more than was spent
        payload.lookup("budget.1.2026-10") shouldBe FigureValue.Amount(350.0)
        payload.lookup("budget.2.2026-10") shouldBe FigureValue.Amount(250.0)
        payload.lookup("spending.2026-10") shouldBe FigureValue.Amount(350.0)
        payload.budgets!!.items.map { it.spent } shouldBe listOf(350.0, 250.0)
        payload.lookup("spending.total") shouldBe FigureValue.Amount(350.0)
    }

    @Test
    fun `each budget's months over go by the day the person's months start on`() = runTest {
        // given: months from the 10th, and two budgets
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        budget("Food", 100.0, listOf(groceries), order = 0.0)
        budget("Everything", 115.0, emptyList(), order = 1.0)
        numbers.income(bank, 3_000.0, on = at("2026-08-10"))
        numbers.expense(bank, 110.0, on = at("2026-09-09"), category = groceries)
        numbers.expense(bank, 60.0, on = at("2026-09-10"), category = groceries)
        numbers.expense(bank, 50.0, on = at("2026-10-09"), category = groceries)
        numbers.expense(bank, 90.0, on = at("2026-10-10"), category = groceries)
        numbers.expense(bank, 40.0, on = at("2026-11-09"))

        // when: the three months from August 10 to November 9
        val payload = payload(from = at("2026-08-10"), to = at("2026-11-09"), startDayOfMonth = 10)

        // then: groceries of 110 twice and 90, and everything at 110 twice and 130
        val budgets = payload.budgets!!
        budgets.months shouldBe 3
        budgets.items.map { it.overMonths } shouldBe listOf(2, 1)
    }

    @Test
    fun `a budget's amount a month is today's, which every month of the period is set against`() = runTest {
        // given: a groceries budget of 125.50 a month
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        budget("Food", 125.5, listOf(groceries), order = 0.0)
        numbers.income(bank, 3_000.0, on = at("2026-08-01"))
        numbers.expense(bank, 130.0, on = at("2026-09-10"), category = groceries)
        numbers.expense(bank, 90.0, on = at("2026-10-10"), category = groceries)

        // when: August to November
        val payload = payload(from = at("2026-08-01"), to = at("2026-11-30"))

        // then: its amount for each of the 4 months, and over it in September of the 3 finished
        payload.lookup("budget.1.amount") shouldBe FigureValue.Amount(125.5)
        payload.lookup("budget.1.limit") shouldBe FigureValue.Amount(502.0)
        payload.lookup("budget.1.overMonths") shouldBe FigureValue.Count(1.0)
        payload.figures.getValue("budget.1.amount").what shouldContain
            "The app keeps only today's amount, so earlier months are set against today's amount"
        // It goes with the budget's other figures, the period's
        val json = Json.parseToJsonElement(payload.toJson()).jsonObject
        json.getValue("figures").jsonObject.keys shouldContain "budget.1.amount"
    }
}
