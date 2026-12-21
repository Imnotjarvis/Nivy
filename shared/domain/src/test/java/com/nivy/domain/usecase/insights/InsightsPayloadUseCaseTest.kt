package com.nivy.domain.usecase.insights

import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * What a payload holds of its period, and how it goes, on [InsightsPayloadFixture]: income and
 * spending by bucket, categories, averages, habits and budgets, and the payload as it's sent.
 */
class InsightsPayloadUseCaseTest : InsightsPayloadFixture() {
    @Test
    fun `a day's income and spending count as Balance's month counts them`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val dollars = numbers.account("Dollars", currency = "USD")
        val hidden = numbers.account("Hidden", included = false)
        numbers.rate("USD", perEuro = 2.0)
        numbers.income(bank, 2_000.0, on = at("2026-11-03"))
        numbers.expense(bank, 40.0, on = at("2026-11-03"))
        numbers.expense(dollars, 100.0, on = at("2026-11-05"))
        // Not in the balance, left out of the statistics, and still planned: none of them counts.
        numbers.expense(hidden, 70.0, on = at("2026-11-05"))
        numbers.expense(bank, 10_000.0, on = at("2026-11-05"), leftOut = true)
        numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-11-12"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: from the day tracking started, to today
        payload.grouping shouldBe InsightsGrouping.Day
        payload.period shouldBe InsightsPeriod(day("2026-11-03"), day("2026-11-30"))
        payload.buckets.map { it.key } shouldBe (3..15).map { "2026-11-%02d".format(it) }
        payload.buckets.last().finished shouldBe false
        payload.lookup("income.2026-11-03") shouldBe FigureValue.Amount(2_000.0)
        payload.lookup("spending.2026-11-03") shouldBe FigureValue.Amount(40.0)
        payload.lookup("spending.2026-11-05") shouldBe FigureValue.Amount(50.0)
        payload.lookup("spending.total") shouldBe FigureValue.Amount(90.0)
        payload.lookup("saved.total") shouldBe FigureValue.Amount(1_910.0)
        payload.lookup("savedShare.total") shouldBe FigureValue.Share(0.955)
        payload.lookup("2026-11-05") shouldBe FigureValue.Text("Nov 5")
        payload.lookup("savedShare.2026-11-04").shouldBeNull()
        payload.lookup("spending.2026-10-31").shouldBeNull()
    }

    @Test
    fun `all time, and a period that starts before tracking did, start where tracking started`() = runTest {
        // given: nothing paid yet
        useCase.period(from = null, to = null) shouldBe InsightsPeriod(day("2026-11-15"), day("2026-11-15"))
        numbers.income(numbers.account("Bank"), 100.0, on = at("2026-10-20"))

        // then
        useCase.period(from = null, to = null) shouldBe InsightsPeriod(day("2026-10-20"), day("2026-11-15"))
        useCase.period(from = at("2025-11-15"), to = at("2026-11-15")) shouldBe
            InsightsPeriod(day("2026-10-20"), day("2026-11-15"))
        useCase.period(from = at("2026-11-01"), to = at("2026-11-30")) shouldBe
            InsightsPeriod(day("2026-11-01"), day("2026-11-30"))
    }

    @Test
    fun `categories go by ids of their own, the biggest spending first`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val rent = category("Rent")
        val groceries = category("Groceries")
        numbers.expense(bank, 500.0, on = at("2026-11-03"), category = rent)
        numbers.expense(bank, 40.0, on = at("2026-11-04"), category = groceries)
        numbers.expense(bank, 30.0, on = at("2026-11-05"), category = groceries)
        numbers.expense(bank, 20.0, on = at("2026-11-06"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.categories.map { it.id to it.name } shouldBe listOf(
            "c.1" to "Rent",
            "c.2" to "Groceries",
            "c.3" to "Unspecified",
        )
        payload.lookup("c.2.total") shouldBe FigureValue.Amount(70.0)
        payload.lookup("c.2.2026-11-04") shouldBe FigureValue.Amount(40.0)
        payload.toJson() shouldNotContain rent.toString()
        payload.toJson() shouldNotContain groceries.toString()
    }

    @Test
    fun `averages are over the finished buckets all in the period, the running one apart`() = runTest {
        // given: six months of income and spending, November's running
        val bank = numbers.account("Bank")
        listOf("06" to 1_000.0, "07" to 1_200.0, "08" to 800.0, "09" to 1_000.0, "10" to 1_000.0, "11" to 300.0)
            .forEach { (month, spent) ->
                numbers.income(bank, 2_000.0, on = at("2026-$month-01"))
                numbers.expense(bank, spent, on = at("2026-$month-10"))
            }

        // when
        val payload = payload(from = at("2026-06-01"), to = at("2026-11-30"))

        // then
        payload.grouping shouldBe InsightsGrouping.Month
        payload.buckets.map { it.name } shouldBe listOf("June", "July", "August", "September", "October", "November")
        payload.lookup("buckets.finished") shouldBe FigureValue.Count(5.0)
        payload.lookup("spending.avg") shouldBe FigureValue.Amount(1_000.0)
        payload.lookup("income.avg") shouldBe FigureValue.Amount(2_000.0)
        payload.lookup("saved.avg") shouldBe FigureValue.Amount(1_000.0)
        payload.lookup("savedShare.avg") shouldBe FigureValue.Share(0.5)
        payload.lookup("spending.total") shouldBe FigureValue.Amount(5_300.0)
        val json = Json.parseToJsonElement(payload.toJson()).jsonObject
        json.getValue("notFinished").jsonArray.map { it.jsonPrimitive.content } shouldBe listOf("2026-11")
        json.getValue("grouping").jsonPrimitive.content shouldBe "month"
    }

    @Test
    fun `habits count as Balance's habit tiles do`() = runTest {
        // given: three purchases by choice, a bill a planned payment paid, and a loan's money
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 30.0, on = at("2026-11-07"), category = groceries)
        numbers.expense(bank, 10.0, on = at("2026-11-09"))
        numbers.expense(bank, 20.0, on = at("2026-11-10"))
        save(bank, 100.0, at("2026-11-02"), recurring = true)
        save(bank, 500.0, at("2026-11-04"), loan = true)

        // when
        val habits = payload(from = at("2026-11-01"), to = at("2026-11-30")).habits

        // then
        habits?.purchases shouldBe 3
        habits?.typical shouldBe 20.0
        habits?.weekendShare shouldBe 0.5
        habits?.busiest shouldBe "Saturday"
        habits?.trackedDays shouldBe 15
        habits?.noSpendDays shouldBe 12
        habits?.fixed shouldBe 100.0
        habits?.chosen shouldBe 60.0
        habits?.biggest shouldBe BiggestPurchase(30.0, "Groceries", "Nov 7")
        // 3 in the 14 days finished
        habits?.purchasesAverage shouldBe (3.0 / 14 plusOrMinus 0.0001)
    }

    @Test
    fun `budgets count over the period's months, each named by its categories, never by its own name`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        val rent = category("Rent")
        budget("Food fun", 100.0, listOf(groceries), order = 0.0)
        budget("Everything", 1_000.0, emptyList(), order = 1.0)
        numbers.income(bank, 3_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 500.0, on = at("2026-10-03"), category = rent)
        numbers.expense(bank, 150.0, on = at("2026-10-05"), category = groceries)
        numbers.expense(bank, 40.0, on = at("2026-11-05"), category = groceries)

        // when
        val payload = payload(from = at("2026-10-01"), to = at("2026-11-30"))

        // then: October finished, November running
        payload.budgets shouldBe Budgets(
            months = 1,
            items = listOf(
                BudgetFigures("budget.1", "Groceries", limit = 200.0, spent = 190.0, overMonths = 1),
                BudgetFigures("budget.2", "All spending", limit = 2_000.0, spent = 690.0, overMonths = 0),
            ),
        )
        payload.lookup("budget.1.left") shouldBe FigureValue.Amount(10.0)
        payload.lookup("budget.1.overMonths") shouldBe FigureValue.Count(1.0)
        payload.toJson() shouldNotContain "Food fun"
        payload.toJson() shouldNotContain "Everything"
    }

    @Test
    fun `accounts are counted, those in the balance and all of them, never named`() = runTest {
        // given
        numbers.account("Bank")
        numbers.account("Savings")
        numbers.account("Rainy day savings", included = false)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.accounts shouldBe AccountCounts(inBalance = 2, all = 3)
        val json = Json.parseToJsonElement(payload.toJson()).jsonObject
        json.getValue("accounts").jsonPrimitive.content shouldBe "2 of the 3 accounts are in the balance. " +
            "The series and their averages and totals, habits, soFar, split and balance count only the accounts " +
            "in the balance; budgets count every account unless set to some, and planned and loans count every " +
            "account."
        listOf("Bank", "Savings").forEach { payload.toJson() shouldNotContain it }
    }

    @Test
    fun `with every account in the balance, every figure counts them all`() = runTest {
        // given
        numbers.account("Bank")
        numbers.account("Savings")

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.accounts shouldBe AccountCounts(inBalance = 2, all = 2)
        Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("accounts").jsonPrimitive.content shouldBe
            "All 2 accounts are in the balance: every figure counts them all, but a budget set to some counts " +
            "only those."
    }

    @Test
    fun `amounts without a rate are said, their currencies, how many of the period's and the buckets they're in`() =
        runTest {
            // given: yen without a rate, and pounds in the balance without one either
            val bank = numbers.account("Bank")
            val yen = numbers.account("Yen", currency = "JPY")
            val dollars = numbers.account("Dollars", currency = "USD")
            numbers.account("Pounds", currency = "GBP")
            numbers.account("Francs", currency = "CHF", included = false)
            numbers.rate("USD", perEuro = 2.0)
            numbers.income(bank, 2_000.0, on = at("2026-11-03"))
            numbers.expense(bank, 40.0, on = at("2026-11-03"))
            numbers.expense(yen, 5_000.0, on = at("2026-11-04"))
            numbers.expense(dollars, 100.0, on = at("2026-11-05"))
            numbers.income(yen, 10_000.0, on = at("2026-11-06"))
            numbers.expense(yen, 1_000.0, on = at("2026-11-06"))

            // when
            val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

            // then
            payload.missingRates shouldBe MissingRates(
                currencies = listOf("GBP", "JPY"),
                leftOut = 3,
                buckets = listOf("2026-11-04", "2026-11-06"),
            )
            val json = Json.parseToJsonElement(payload.toJson()).jsonObject
            json.getValue("missingRates") shouldBe Json.parseToJsonElement(
                """{"currencies": ["GBP", "JPY"], "leftOut": 3, "buckets": ["2026-11-04", "2026-11-06"]}""",
            )
            // and what has a rate counts as before
            payload.lookup("income.total") shouldBe FigureValue.Amount(2_000.0)
            payload.lookup("spending.total") shouldBe FigureValue.Amount(90.0)
            payload.lookup("spending.2026-11-05") shouldBe FigureValue.Amount(50.0)
            payload.lookup("spending.2026-11-04") shouldBe FigureValue.Amount(0.0)
            payload.lookup("soFar.spent") shouldBe FigureValue.Amount(90.0)
            payload.lookup("balance.now") shouldBe FigureValue.Amount(1_910.0)
        }

    @Test
    fun `version 2 sends the period's figures apart from today's, with the cut buckets' days`() =
        runTest {
            // given: a salary, a payment planned, a loan, and spending since July 10th
            val bank = numbers.account("Bank")
            salary = 3_000.0
            numbers.income(bank, 3_000.0, on = at("2026-07-10"))
            numbers.expense(bank, 500.0, on = at("2026-09-12"))
            numbers.expense(bank, 40.0, on = at("2026-11-03"))
            numbers.planned(bank, TransactionType.EXPENSE, 100.0, due = at("2026-11-20"))
            loan("Car loan", 1_000.0, LoanType.BORROW, bank)

            // when: July to November, a total a month
            val payload = payload(from = at("2026-07-01"), to = at("2026-11-30"))
            val json = Json.parseToJsonElement(payload.toJson()).jsonObject

            // then
            json.getValue("version").jsonPrimitive.content shouldBe "2"
            json.getValue("monthStartDay").jsonPrimitive.content shouldBe "1"
            json.getValue("bucketDays") shouldBe Json.parseToJsonElement(
                """
                {
                  "2026-07": {"from": "2026-07-10", "to": "2026-07-31"},
                  "2026-11": {"from": "2026-11-01", "to": "2026-11-15"}
                }
                """,
            )
            val now = json.getValue("now").jsonObject
            now.getValue("asOf").jsonPrimitive.content shouldBe "2026-11-15"
            val today = now.getValue("figures").jsonObject.keys
            val todays = listOf("soFar.", "split.", "planned.", "loans.", "balance.")
            todays.forEach { group -> today.any { it.startsWith(group) } shouldBe true }
            today.all { id -> todays.any { id.startsWith(it) } } shouldBe true
            json.getValue("figures").jsonObject.keys.none { id -> todays.any { id.startsWith(it) } } shouldBe true
            json.getValue("figures").jsonObject.keys shouldContain "spending.avg"
            // Every figure is still looked up by its id, wherever it's sent.
            payload.lookup("split.salary") shouldBe FigureValue.Amount(3_000.0)
            payload.lookup("planned.out.total") shouldBe FigureValue.Amount(100.0)
            payload.lookup("loans.owe") shouldBe FigureValue.Amount(1_000.0)
            payload.lookup("soFar.spent") shouldBe FigureValue.Amount(40.0)
            payload.lookup("balance.now") shouldBe FigureValue.Amount(2_460.0)
        }

    @Test
    fun `the month's start day goes with the payload`() = runTest {
        // given
        numbers.income(numbers.account("Bank"), 100.0, on = at("2026-11-01"))

        // when
        val payload = payload(from = at("2026-10-27"), to = at("2026-11-26"), startDayOfMonth = 27)

        // then
        payload.monthStartDay shouldBe 27
        Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("monthStartDay").jsonPrimitive.content shouldBe
            "27"
    }

    @Test
    fun `an amount without a rate counts as nothing`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val yen = numbers.account("Yen", currency = "JPY")
        numbers.expense(bank, 40.0, on = at("2026-11-03"))
        numbers.expense(yen, 5_000.0, on = at("2026-11-04"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.lookup("spending.total") shouldBe FigureValue.Amount(40.0)
    }

    @Test
    fun `nothing in it names a transaction, an account, a tag, a loan or a budget`() = runTest {
        // given
        val savings = numbers.account("Rainy day savings")
        val dinner = numbers.expense(savings, 80.0, on = at("2026-11-03"))
        numbers.tag("Anniversary", dinner)
        transactionTitled(savings, "Dinner at Luigi's", "With the in-laws")
        loan("Loan from Grandma", 500.0, LoanType.BORROW, savings)
        budget("Treats", 100.0, emptyList(), order = 0.0)

        // when
        val json = payload(from = at("2026-11-01"), to = at("2026-11-30")).toJson()

        // then
        listOf("Rainy day savings", "Anniversary", "Luigi", "in-laws", "Grandma", "Treats", "T12:00")
            .forEach { json shouldNotContain it }
    }
}
