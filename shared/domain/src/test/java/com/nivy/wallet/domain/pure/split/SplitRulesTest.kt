package com.nivy.wallet.domain.pure.split

import com.nivy.data.preferences.BucketsSettings
import com.nivy.wallet.domain.pure.spending.Flow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.LocalDate

class SplitRulesTest {

    @Test
    fun `the user's sample month splits as they worked it out`() {
        // when
        val split = sampleMonth()

        // then
        split.salary shouldBe 2_000.0
        split.bills.paid shouldBe (465.0 plusOrMinus Cent)
        split.bills.due shouldBe listOf(
            DueBill(LocalDate.of(2026, 11, 20), "Gym", "Main Bank", 35.0),
            DueBill(LocalDate.of(2026, 11, 22), "Electricity", "Main Bank", 60.0),
        )
        split.bills.total shouldBe (560.0 plusOrMinus Cent)
        split.investments shouldBe Investments(moved = 300.0, planned = 0.0, accounts = persistentListOf("Broker"))
        split.setAside shouldBe 400.0
        split.firstDay shouldBe LocalDate.of(2026, 11, 1)
        split.days shouldBe 30
        split.current shouldBe true
        split.elapsed shouldBe 15
        split.spent shouldBe (219.20 plusOrMinus Cent)
        split.chargedLaterByDay shouldBe List(15) { 0.0 }
        split.whereItWent.map { it.name } shouldBe listOf("Groceries", "Eating out", "Leisure", "Transport")
        split.whereItWent.map { it.amount }.zip(listOf(118.40, 62.30, 24.0, 14.50)).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
        split.free shouldBe (740.0 plusOrMinus Cent)
        split.left shouldBe (520.80 plusOrMinus Cent)
        split.daysLeft shouldBe 15
        split.leftADay.shouldNotBeNull() shouldBe (34.72 plusOrMinus Cent)
        split.aheadOfEvenPace shouldBe (150.80 plusOrMinus Cent)
        split.putAway shouldBe (700.0 plusOrMinus Cent)
    }

    @Test
    fun `what earlier months went over takes from what's left a day in full, what they saved doesn't add to it`() {
        // given: 520.80 left for the 15 days to come
        val split = sampleMonth()

        // then
        split.leftADayWith(carried = 430.0) shouldBe split.leftADay
        split.leftADayWith(carried = -100.0).shouldNotBeNull() shouldBe (420.8 / 15 plusOrMinus Cent)
        split.leftADayWith(carried = -600.0).shouldNotBeNull() shouldBe (-79.2 / 15 plusOrMinus Cent)
        split.leftWith(carried = 430.0) shouldBe (520.8 plusOrMinus Cent)
        split.leftWith(carried = -600.0) shouldBe (-79.2 plusOrMinus Cent)
    }

    @Test
    fun `on the month's last day no day is left to say what's left a day of, whatever was carried`() {
        // given
        val split = sampleMonth().let { it.copy(days = it.elapsed) }

        // then
        split.leftADay shouldBe null
        split.leftADayWith(carried = -100.0) shouldBe null
        split.leftWith(carried = -100.0) shouldBe (420.8 plusOrMinus Cent)
    }

    @Test
    fun `what was spent by choice counts on its day, a bill doesn't`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 2, amount = 10.0, category = Groceries),
                chosen(day = 2, amount = 5.0, category = Leisure),
                bill(day = 3, amount = 400.0, title = "Rent"),
                chosen(day = 4, amount = 20.0, category = null),
            ),
            today = LocalDate.of(2026, 11, 4),
        )

        // then
        split.spentByDay shouldBe listOf(0.0, 15.0, 0.0, 20.0)
        split.bills.paid shouldBe 400.0
        split.whereItWent shouldBe listOf(
            CategorySpend(null, 20.0),
            CategorySpend("Groceries", 10.0, Groceries.color),
            CategorySpend("Leisure", 5.0, Leisure.color),
        )
    }

    @Test
    fun `a bill still due shows its title, or its category's name without one, and its account`() {
        // when
        val split = split(
            due = listOf(
                bill(day = 28, amount = 60.0, title = null, category = Utilities, account = Card),
                bill(day = 20, amount = 35.0, title = "Gym", category = Leisure),
                bill(day = 25, amount = 10.0, title = null, category = null, account = SavingsBox),
            ),
        )

        // then: by day; the one out of an account outside the balance isn't the wallet's to pay
        split.bills.due shouldBe listOf(
            DueBill(LocalDate.of(2026, 11, 20), "Gym", "Main Bank", 35.0),
            DueBill(LocalDate.of(2026, 11, 28), "Utilities", "Card", 60.0),
        )
        split.bills.paid shouldBe 0.0
    }

    @Test
    fun `a bill counts the same still due and once it's paid`() {
        // given: a bill out of the main account, and one out of an account outside the balance
        val bills = listOf(
            bill(day = 20, amount = 35.0, title = "Gym"),
            bill(day = 25, amount = 10.0, title = "Box fee", account = SavingsBox),
        )

        // then
        split(due = bills).bills.total shouldBe 35.0
        split(paid = bills, today = LocalDate.of(2026, 11, 30)).bills.total shouldBe 35.0
    }

    @Test
    fun `a purchase still due that isn't planned is a bill still due too`() {
        // when
        val split = split(due = listOf(chosen(day = 20, amount = 15.0, category = Leisure)))

        // then
        split.bills.due.map { it.amount } shouldBe listOf(15.0)
    }

    @Test
    fun `a loan's money is neither a bill nor spending`() {
        // when
        val split = split(
            paid = listOf(
                flow(day = 3, amount = 300.0, title = "Loan back", loan = true),
                flow(day = 4, amount = 200.0, title = "Loan's instalment", recurring = true, loan = true),
            ),
            due = listOf(flow(day = 20, amount = 200.0, title = "Loan's instalment", recurring = true, loan = true)),
        )

        // then
        split.bills.paid shouldBe 0.0
        split.bills.due.shouldBeEmpty()
        split.spent shouldBe 0.0
    }

    @Test
    fun `income isn't spending`() {
        // when
        val split = split(paid = listOf(flow(day = 1, amount = 2_000.0, title = "Salary", income = true)))

        // then
        split.spent shouldBe 0.0
        split.bills.paid shouldBe 0.0
        split.whereItWent.shouldBeEmpty()
    }

    @Test
    fun `what's paid from an account outside the balance doesn't count`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 2, amount = 10.0, category = Groceries, account = SavingsBox),
                bill(day = 3, amount = 50.0, title = "Rent", account = SavingsBox),
                flow(day = 4, amount = 7.0, account = null),
            ),
            moves = listOf(Move(from = SavingsBox, to = Broker, sent = 100.0, received = 100.0)),
        )

        // then
        split.spent shouldBe 0.0
        split.bills.paid shouldBe 0.0
        split.investments shouldBe Investments(moved = 0.0, planned = 0.0, accounts = persistentListOf())
    }

    @Test
    fun `money moved into an investment account, less what came back out, is invested`() {
        // when
        val split = split(
            moves = listOf(
                Move(from = MainBank, to = Broker, sent = 300.0, received = 300.0),
                Move(from = Card, to = Pension, sent = 50.0, received = 50.0),
                // Back out: what reached the account in the balance counts.
                Move(from = Broker, to = MainBank, sent = 120.0, received = 100.0),
                // Neither in nor out.
                Move(from = MainBank, to = Card, sent = 500.0, received = 500.0),
            ),
        )

        // then
        split.investments.moved shouldBe 250.0
        split.investments.accounts shouldBe listOf("Broker", "Pension")
    }

    @Test
    fun `money moved between two investment accounts isn't invested again`() {
        // when
        val split = split(
            moves = listOf(
                Move(from = MainBank, to = Broker, sent = 300.0, received = 300.0),
                Move(from = Broker, to = Pension, sent = 200.0, received = 200.0),
            ),
        )

        // then
        split.investments.moved shouldBe 300.0
        split.investments.accounts shouldBe listOf("Broker")
    }

    @Test
    fun `back out of an investment account into one outside the balance doesn't count`() {
        // when
        val split = split(
            moves = listOf(
                Move(from = MainBank, to = Broker, sent = 300.0, received = 300.0),
                Move(from = Broker, to = SavingsBox, sent = 100.0, received = 100.0),
            ),
        )

        // then
        split.investments.moved shouldBe 300.0
    }

    @Test
    fun `more back out of investments than went in invests nothing, not less than nothing`() {
        // when
        val split = split(
            moves = listOf(
                Move(from = MainBank, to = Broker, sent = 100.0, received = 100.0),
                Move(from = Broker, to = MainBank, sent = 400.0, received = 400.0),
            ),
        )

        // then
        split.investments.moved shouldBe 0.0
        split.investments.accounts shouldBe listOf("Broker")
        split.free shouldBe 2_000.0
    }

    @Test
    fun `a transfer into an investment account still due is planned`() {
        // when
        val split = split(
            moves = listOf(Move(from = MainBank, to = Broker, sent = 300.0, received = 300.0)),
            planned = listOf(
                Move(from = MainBank, to = Pension, sent = 100.0, received = 100.0),
                Move(from = MainBank, to = Broker, sent = 50.0, received = 50.0),
                Move(from = MainBank, to = Card, sent = 500.0, received = 500.0),
                Move(from = SavingsBox, to = Broker, sent = 70.0, received = 70.0),
            ),
        )

        // then
        split.investments shouldBe Investments(
            moved = 300.0,
            planned = 150.0,
            accounts = persistentListOf("Broker", "Pension"),
        )
        split.investments.total shouldBe 450.0
    }

    @Test
    fun `an amount without a rate is left out`() {
        // when
        val split = split(
            moves = listOf(
                Move(from = Pesos, to = Broker, sent = null, received = 15.0),
                Move(from = Broker, to = Pesos, sent = 15.0, received = null),
            ),
            planned = listOf(Move(from = Pesos, to = Pension, sent = null, received = 20.0)),
        )

        // then
        split.investments shouldBe Investments(moved = 0.0, planned = 0.0, accounts = persistentListOf())
    }

    @Test
    fun `in the current month, the days so far are to today, and what's paid after it is charged later`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 15, amount = 10.0, category = Groceries),
                // Bought by card, charged on the 20th.
                chosen(day = 20, amount = 99.0, category = Leisure),
            ),
        )

        // then
        split.current shouldBe true
        split.elapsed shouldBe 15
        split.spentByDay.sum() shouldBe 10.0
        split.chargedLaterByDay shouldBe List(15) { if (it == 4) 99.0 else 0.0 }
        split.chargedLater shouldBe 99.0
        split.daysLeft shouldBe 15
    }

    @Test
    fun `the current month takes what's charged later off what's left`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 15, amount = 10.0, category = Groceries),
                chosen(day = 20, amount = 99.0, category = Leisure),
            ),
        )

        // then
        split.spent shouldBe 109.0
        split.left shouldBe 1_891.0
        split.leftADay.shouldNotBeNull() shouldBe (1_891.0 / 15 plusOrMinus Cent)
    }

    @Test
    fun `where it went counts what's charged later too`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 15, amount = 10.0, category = Groceries),
                chosen(day = 20, amount = 99.0, category = Leisure),
            ),
        )

        // then
        split.whereItWent shouldBe listOf(
            CategorySpend("Leisure", 99.0, Leisure.color),
            CategorySpend("Groceries", 10.0, Groceries.color),
        )
    }

    @Test
    fun `where it went keeps each category's color, and none for what has no category`() {
        // when
        val split = split(
            paid = listOf(
                chosen(day = 2, amount = 10.0, category = Groceries),
                chosen(day = 4, amount = 20.0, category = null),
            ),
        )

        // then
        split.whereItWent.map { it.color } shouldBe listOf(null, Groceries.color)
    }

    @Test
    fun `taken from the month's income, the salary is what came in and what's still planned into the balance`() {
        // when: 1,800 paid and 200 planned into the main bank, 50 into a box outside the balance
        val split = monthSplit(
            buckets = BucketsSettings(salary = 2_000.0, setAside = 0.0, fromIncome = true),
            days = November,
            today = Today,
            paid = emptyList(),
            due = emptyList(),
            moves = emptyList(),
            planned = emptyList(),
            incomes = listOf(
                flow(day = 1, amount = 1_800.0, title = "Salary", income = true),
                flow(day = 25, amount = 200.0, title = "Bonus", income = true),
                flow(day = 3, amount = 50.0, title = "Gift", account = SavingsBox, income = true),
            ),
        )

        // then
        split.fromIncome shouldBe true
        split.income shouldBe 2_000.0
        split.salary shouldBe 2_000.0
    }

    @Test
    fun `set as a share, what's set aside is that share of the month's salary, fixed or its income`() {
        // when
        val fixed = monthSplit(
            buckets = BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2),
            days = November,
            today = Today,
            paid = emptyList(),
            due = emptyList(),
            moves = emptyList(),
            planned = emptyList(),
        )
        val fromIncome = monthSplit(
            buckets = BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = true),
            days = November,
            today = Today,
            paid = emptyList(),
            due = emptyList(),
            moves = emptyList(),
            planned = emptyList(),
            incomes = listOf(flow(day = 1, amount = 1_500.0, title = "Salary", income = true)),
        )

        // then
        fixed.setAside shouldBe (400.0 plusOrMinus Cent)
        fromIncome.salary shouldBe 1_500.0
        fromIncome.setAside shouldBe (300.0 plusOrMinus Cent)
    }

    @Test
    fun `taken from the month's income, nothing come in yet is no salary, and an amount set aside stays`() {
        // when
        val split = monthSplit(
            buckets = BucketsSettings(salary = 2_000.0, setAside = 400.0, fromIncome = true),
            days = November,
            today = Today,
            paid = emptyList(),
            due = emptyList(),
            moves = emptyList(),
            planned = emptyList(),
        )

        // then
        split.salary shouldBe 0.0
        split.setAside shouldBe 400.0
        split.fromIncome shouldBe true
    }

    @Test
    fun `a month that's over counts every one of its days`() {
        // when
        val split = split(
            paid = listOf(chosen(day = 30, amount = 10.0, category = Groceries)),
            today = LocalDate.of(2026, 12, 5),
        )

        // then
        split.current shouldBe false
        split.elapsed shouldBe 30
        split.spent shouldBe 10.0
        split.daysLeft shouldBe 0
        split.leftADay shouldBe null
        split.chargedLaterByDay.shouldBeEmpty()
    }

    @Test
    fun `a month that hasn't started has no days so far, and counts what's charged in it`() {
        // when: bought by card in October, charged on November 3rd
        val split = split(
            paid = listOf(chosen(day = 3, amount = 10.0, category = Groceries)),
            today = LocalDate.of(2026, 10, 20),
        )

        // then
        split.current shouldBe false
        split.elapsed shouldBe 0
        split.spentByDay.shouldBeEmpty()
        split.chargedLaterByDay shouldBe List(30) { if (it == 2) 10.0 else 0.0 }
        split.spent shouldBe 10.0
        split.whereItWent shouldBe listOf(CategorySpend("Groceries", 10.0, Groceries.color))
        split.daysLeft shouldBe 30
        split.left shouldBe split.free - 10.0
    }

    private fun split(
        paid: List<Flow> = emptyList(),
        due: List<Flow> = emptyList(),
        moves: List<Move> = emptyList(),
        planned: List<Move> = emptyList(),
        today: LocalDate = Today,
    ) = monthSplit(
        buckets = BucketsSettings(salary = 2_000.0, setAside = 0.0),
        days = November,
        today = today,
        paid = paid,
        due = due,
        moves = moves,
        planned = planned,
    )

    private fun sampleMonth() = monthSplit(
        buckets = BucketsSettings(salary = 2_000.0, setAside = 400.0),
        days = November,
        today = Today,
        paid = listOf(
            flow(day = 1, amount = 2_000.0, title = "Salary", income = true),
            bill(day = 1, amount = 400.0, title = "Rent", category = Housing),
            bill(day = 5, amount = 25.0, title = "Phone"),
            bill(day = 10, amount = 40.0, title = "Internet"),
            chosen(day = 3, amount = 70.0, category = Groceries),
            chosen(day = 12, amount = 48.40, category = Groceries, account = Card),
            chosen(day = 7, amount = 62.30, category = EatingOut),
            chosen(day = 14, amount = 24.0, category = Leisure),
            chosen(day = 15, amount = 14.50, category = Transport),
        ),
        due = listOf(
            bill(day = 22, amount = 60.0, title = "Electricity"),
            bill(day = 20, amount = 35.0, title = "Gym", category = Leisure),
        ),
        moves = listOf(Move(from = MainBank, to = Broker, sent = 300.0, received = 300.0)),
        planned = emptyList(),
    )
}
