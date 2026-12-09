package com.nivy.transactions

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/** An account's next 30 days in figures, from today, December 9, 2026, with 50 EUR in it now unless said. */
class NextDaysTest {

    @Test
    fun `a bill before the salary goes below zero on its day, by what it needs then`() {
        // given: Electricity tomorrow, the salary two days after it
        val days = project(50.0, bill(dec(10), "Electricity", 80.0), income(dec(12), "Salary", 1_800.0))

        // then
        days.closes.take(4) shouldBe listOf(50.0, -30.0, -30.0, 1_770.0)
        days.firstBelow shouldBe 1
        days.need shouldBe 30.0
        days.lowest shouldBe 1
    }

    @Test
    fun `a transfer in today keeps the bill above zero, its day the lowest`() {
        // given
        val days = project(
            50.0,
            fromSavings(dec(9), 40.0),
            bill(dec(10), "Electricity", 80.0),
            income(dec(12), "Salary", 1_800.0),
        )

        // then
        days.firstBelow shouldBe null
        days.need shouldBe null
        days.lowest shouldBe 1
        days.closes[1] shouldBe 10.0
    }

    @Test
    fun `a transfer in the day after the bill comes too late for it`() {
        // given
        val days = project(
            50.0,
            bill(dec(10), "Electricity", 80.0),
            fromSavings(dec(11), 40.0),
            income(dec(12), "Salary", 1_800.0),
        )

        // then
        days.firstBelow shouldBe 1
        days.closes.take(3) shouldBe listOf(50.0, -30.0, 10.0)
    }

    @Test
    fun `a close of exactly zero isn't below it`() {
        // given: amounts whose doubles, added up, come to a hair under zero
        val days = project(10.0, bill(dec(10), "Coffee", 2.06), bill(dec(10), "Lunch", 7.94))

        // then
        days.closes[1] shouldBe 0.0
        days.firstBelow shouldBe null
        days.need shouldBe null
        days.lowest shouldBe 1
    }

    @Test
    fun `a day is judged once all of it is in, whatever comes first`() {
        // given: the rent before the salary on the same day
        val days = project(50.0, bill(dec(10), "Rent", 650.0), income(dec(10), "Salary", 1_800.0))

        // then
        days.closes[1] shouldBe 1_200.0
        days.firstBelow shouldBe null
    }

    @Test
    fun `overdue income isn't counted, an overdue expense counts today`() {
        // given
        val refund = income(dec(2), "Refund", 60.0)
        val phone = bill(dec(5), "Phone", 25.0)
        val days = project(50.0, bill(dec(20), "Gym", 40.0), overdue = listOf(refund, phone))

        // then
        days.closes.first() shouldBe 25.0
        days.counted(0) shouldBe listOf(phone)
        days.overdue shouldBe listOf(refund, phone)
        days.overdueIn shouldBe listOf(refund)
    }

    @Test
    fun `the 30 days run from today to the 29th day after it`() {
        // given: something on the window's last day, January 7, and on the day after it
        val days = project(50.0, bill(jan(7), "Insurance", 20.0), bill(jan(8), "Rent", 650.0))

        // then
        days.closes.size shouldBe 30
        days.day(29) shouldBe jan(7)
        days.closes.last() shouldBe 30.0
        days.scheduled.map { it.title } shouldBe listOf("Insurance")
    }

    @Test
    fun `nothing scheduled in the 30 days and nothing overdue, there's nothing to show`() {
        nextDays(Eur, Today, 50.0, scheduled = listOf(bill(jan(8), "Rent", 650.0)), overdue = emptyList()) shouldBe null
        nextDays(Eur, Today, 50.0, scheduled = emptyList(), overdue = emptyList()) shouldBe null
    }

    @Test
    fun `overdue alone is enough to show`() {
        // given
        val days = project(50.0, overdue = listOf(income(dec(2), "Refund", 60.0)))

        // then
        days.closes.toSet() shouldBe setOf(50.0)
        days.firstBelow shouldBe null
    }

    @Test
    fun `already below zero now, the first day below is today`() {
        // given
        val days = project(-20.0, income(dec(16), "Salary", 1_800.0))

        // then
        days.firstBelow shouldBe 0
        days.closes.first() shouldBe -20.0
        days.need shouldBe 20.0
    }

    @Test
    fun `with two dips, what's needed by the first is the deeper one`() {
        // given: -30 on December 10, back up with the salary, -100 on January 3
        val days = project(
            50.0,
            bill(dec(10), "Electricity", 80.0),
            income(dec(12), "Salary", 300.0),
            bill(jan(3), "Rent", 370.0),
        )

        // then
        days.firstBelow shouldBe 1
        days.closes[1] shouldBe -30.0
        days.lowest shouldBe days.days.indexOf(jan(3))
        days.closes[days.lowest] shouldBe -100.0
        days.need shouldBe 100.0
    }

    @Test
    fun `the first day below zero tells its largest payment out and how many others it has`() {
        // given
        val electricity = bill(dec(10), "Electricity", 80.0)
        val days = project(
            50.0,
            bill(dec(10), "Phone", 25.0),
            electricity,
            income(dec(10), "Refund", 10.0),
            bill(dec(11), "Gym", 400.0),
        )

        // then
        days.noted shouldBe 1
        days.largestOut shouldBe electricity
        days.othersThatDay shouldBe 2
    }

    @Test
    fun `with nothing below zero, the lowest day tells what's due on it, if anything is`() {
        // given: the lowest point is today, with nothing due
        val quiet = project(50.0, income(dec(10), "Salary", 1_800.0))
        // and on the day the gym is paid
        val gym = bill(dec(12), "Gym", 40.0)
        val paying = project(50.0, gym)

        // then
        quiet.noted shouldBe 0
        quiet.largestOut shouldBe null
        paying.noted shouldBe 3
        paying.largestOut shouldBe gym
        paying.othersThatDay shouldBe 0
    }

    @Test
    fun `an account paid from has next days, an investment and a credit card don't`() {
        AccountType.entries.filter { hasNextDays(it) } shouldBe
            listOf(AccountType.CASH, AccountType.BANK, AccountType.SAVINGS, AccountType.OTHER)
    }

    private fun project(
        balance: Double,
        vararg scheduled: NextDayEntry,
        overdue: List<NextDayEntry> = emptyList(),
    ): NextDays = checkNotNull(nextDays(Eur, Today, balance, scheduled.toList(), overdue))

    private fun bill(day: LocalDate, title: String, amount: Double) =
        NextDayEntry(day, -amount, title, TransactionType.EXPENSE, NextDayKind.Planned)

    private fun income(day: LocalDate, title: String, amount: Double) =
        NextDayEntry(day, amount, title, TransactionType.INCOME, NextDayKind.Planned)

    private fun fromSavings(day: LocalDate, amount: Double) =
        NextDayEntry(day, amount, "Top-up", TransactionType.TRANSFER, NextDayKind.Transfer("Savings", out = false))

    private companion object {
        const val Eur = "EUR"
        val Today: LocalDate = dec(9)

        fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

        fun jan(day: Int): LocalDate = LocalDate.of(2027, 1, day)
    }
}
