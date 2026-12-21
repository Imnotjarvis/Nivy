package com.nivy.domain.usecase.insights

import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.db.entity.LoanRecordEntity
import com.nivy.wallet.domain.pure.spending.Runway
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/**
 * What a payload holds as of today, whatever its period, on [InsightsPayloadFixture]: the salary
 * split, planned payments, loans, the balance and how long it lasts, and this month so far.
 */
class InsightsPayloadTodayTest : InsightsPayloadFixture() {
    @Test
    fun `the salary split is this month's, and there's none without a salary`() = runTest {
        // given
        numbers.income(numbers.account("Bank"), 100.0, on = at("2026-11-01"))
        payload(from = at("2026-11-01"), to = at("2026-11-30")).split.shouldBeNull()
        salary = 3_000.0

        // when
        val split = payload(from = at("2026-11-01"), to = at("2026-11-30")).split

        // then
        split?.month shouldBe "November"
        split?.salary shouldBe 3_000.0
        split?.spendingMoney shouldBe 3_000.0
    }

    @Test
    fun `planned payments count from tomorrow to the month's last day, out and in`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 100.0, on = at("2026-11-01"))
        numbers.planned(bank, TransactionType.EXPENSE, 100.0, due = at("2026-11-20"))
        numbers.planned(bank, TransactionType.INCOME, 500.0, due = at("2026-11-25"))
        // Today's, and next month's, are left out.
        numbers.planned(bank, TransactionType.EXPENSE, 70.0, due = at("2026-11-15"))
        numbers.planned(bank, TransactionType.EXPENSE, 80.0, due = at("2026-12-02"))

        // when
        val planned = payload(from = at("2026-11-01"), to = at("2026-11-30")).planned

        // then
        planned shouldBe Planned(until = "Nov 30", outCount = 1, outTotal = 100.0, inCount = 1, inTotal = 500.0)
    }

    @Test
    fun `open loans count what's left of each in the base currency, never their names`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val dollars = numbers.account("Dollars", currency = "USD")
        numbers.rate("USD", perEuro = 2.0)
        numbers.income(bank, 100.0, on = at("2026-11-01"))
        val car = loan("Car loan", 1_000.0, LoanType.BORROW, bank)
        loanRecordDao.save(LoanRecordEntity(loanId = car, amount = 400.0, dateTime = at("2026-11-02")))
        val paidBack = loan("To Sam", 200.0, LoanType.LEND, bank)
        loanRecordDao.save(LoanRecordEntity(loanId = paidBack, amount = 200.0, dateTime = at("2026-11-03")))
        loan("To Alex", 300.0, LoanType.LEND, dollars)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.loans shouldBe OpenLoans(owe = 600.0, oweCount = 1, owed = 150.0, owedCount = 1)
        listOf("Car loan", "To Sam", "To Alex").forEach { payload.toJson() shouldNotContain it }
    }

    @Test
    fun `the balance today, and the months of spending it covers`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 3_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 1_000.0, on = at("2026-10-10"))
        numbers.expense(bank, 200.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-10-01"), to = at("2026-11-30"))

        // then: of the three months before November, October is the one with spending
        payload.balance shouldBe Balance(
            now = 1_800.0,
            runway = Runway(months = 1_800.0 / 1_000.0, monthly = 1_000.0, over = 1),
        )
        payload.lookup("balance.monthsCovered") shouldBe FigureValue.Text("1.8")
    }

    @Test
    fun `how long the balance lasts is Balance's runway, over the three months before this one, whatever the period`() =
        runTest {
            // given: spending in August and October, none in September but what's left out of the statistics
            val bank = numbers.account("Bank")
            val hidden = numbers.account("Hidden", included = false)
            numbers.income(bank, 5_000.0, on = at("2026-07-01"))
            numbers.expense(bank, 400.0, on = at("2026-07-10"))
            numbers.expense(bank, 600.0, on = at("2026-08-10"))
            numbers.expense(bank, 100.0, on = at("2026-09-05"), leftOut = true)
            numbers.expense(bank, 1_000.0, on = at("2026-10-10"))
            // A loan's money is an expense too, as Balance counts the months' spending.
            save(bank, 200.0, at("2026-10-12"), loan = true)
            numbers.expense(hidden, 50.0, on = at("2026-10-20"))
            numbers.expense(bank, 300.0, on = at("2026-11-03"))

            // when: November alone, which has no finished month
            val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

            // then: 1,200 in October and 600 in August, September left out; the balance is what's left of 5,000
            payload.balance shouldBe Balance(
                now = 2_400.0,
                runway = Runway(months = 2_400.0 / 900.0, monthly = 900.0, over = 2),
            )
            payload.lookup("balance.monthlySpending") shouldBe FigureValue.Amount(900.0)
            payload.lookup("balance.monthsAveraged") shouldBe FigureValue.Count(2.0)
            payload.lookup("balance.monthsCovered") shouldBe FigureValue.Text("2.7")
        }

    @Test
    fun `without spending in the three months before this one, there's no runway`() = runTest {
        // given: spending in July and in November only
        val bank = numbers.account("Bank")
        numbers.income(bank, 5_000.0, on = at("2026-07-01"))
        numbers.expense(bank, 400.0, on = at("2026-07-10"))
        numbers.expense(bank, 300.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-07-01"), to = at("2026-11-30"))

        // then
        payload.balance shouldBe Balance(now = 4_300.0, runway = null)
        listOf("balance.monthlySpending", "balance.monthsAveraged", "balance.monthsCovered").forEach {
            payload.lookup(it).shouldBeNull()
        }
    }

    @Test
    fun `this month so far counts every purchase from its first day, against last month by the same day`() = runTest {
        // given: tracked since October 1st
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        numbers.income(bank, 2_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 40.0, on = at("2026-10-03"))
        save(bank, 30.0, at("2026-10-05"), recurring = true)
        save(bank, 200.0, at("2026-10-10"), loan = true)
        numbers.expense(bank, 60.0, on = at("2026-10-15"))
        numbers.expense(bank, 500.0, on = at("2026-10-16"))
        numbers.expense(bank, 25.0, on = at("2026-11-02"))
        numbers.expense(bank, 10.0, on = Instant.parse("2026-11-15T08:00:00Z"))
        numbers.expense(hidden, 70.0, on = at("2026-11-04"))
        numbers.expense(bank, 1_000.0, on = at("2026-11-05"), leftOut = true)
        numbers.income(bank, 300.0, on = at("2026-11-06"))

        // when: October chosen, a month finished
        val payload = payload(from = at("2026-10-01"), to = at("2026-10-31"))

        // then: November's first 15 days, today's too, against October's, the bill in, the loan's money out
        payload.soFar shouldBe SoFar(
            first = day("2026-11-01"),
            last = day("2026-11-15"),
            spent = 35.0,
            lastMonth = SameDayLastMonth(day("2026-10-01"), day("2026-10-15"), "Oct 15", spent = 130.0),
        )
        payload.lookup("soFar.spent") shouldBe FigureValue.Amount(35.0)
        payload.lookup("soFar.days") shouldBe FigureValue.Count(15.0)
        payload.lookup("soFar.lastMonth") shouldBe FigureValue.Amount(130.0)
        payload.lookup("soFar.lastMonthDay") shouldBe FigureValue.Text("Oct 15")
    }

    @Test
    fun `so far, months starting on the 27th, runs from the 27th, as does last month`() = runTest {
        // given: tracked since September 20th, a month that started on August 27th
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2026-09-20"))
        numbers.expense(bank, 1_000.0, on = at("2026-09-26"))
        numbers.expense(bank, 50.0, on = at("2026-09-27"))
        numbers.expense(bank, 20.0, on = at("2026-10-16"))
        numbers.expense(bank, 300.0, on = at("2026-10-17"))
        numbers.expense(bank, 70.0, on = at("2026-10-26"))
        numbers.expense(bank, 15.0, on = at("2026-10-27"))
        numbers.expense(bank, 5.0, on = Instant.parse("2026-11-15T08:00:00Z"))

        // when
        val soFar = payload(from = at("2026-10-27"), to = at("2026-11-26"), startDayOfMonth = 27).soFar

        // then: 20 days from October 27th, against September 27th to October 16th
        soFar shouldBe SoFar(
            first = day("2026-10-27"),
            last = day("2026-11-15"),
            spent = 20.0,
            lastMonth = SameDayLastMonth(day("2026-09-27"), day("2026-10-16"), "Oct 16", spent = 70.0),
        )
        soFar.days shouldBe 20
    }

    @Test
    fun `on March 31st, February has no same day to set so far against`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2027-01-05"))
        numbers.expense(bank, 80.0, on = at("2027-02-27"))
        numbers.expense(bank, 45.0, on = at("2027-03-30"))
        val march31 = useCase(FixedTimeProvider(LocalDateTime.of(2027, 3, 31, 12, 0)))

        // when
        val soFar = payload(from = at("2027-03-01"), to = at("2027-03-31"), useCase = march31).soFar

        // then
        soFar shouldBe SoFar(first = day("2027-03-01"), last = day("2027-03-31"), spent = 45.0, lastMonth = null)
        soFar.days shouldBe 31
    }

    @Test
    fun `on March 29th of a leap year, so far is set against February 29th`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2028-01-05"))
        numbers.expense(bank, 10.0, on = at("2028-02-01"))
        numbers.expense(bank, 20.0, on = at("2028-02-29"))
        numbers.expense(bank, 5.0, on = at("2028-03-01"))
        numbers.expense(bank, 7.0, on = Instant.parse("2028-03-29T08:00:00Z"))
        val march29 = useCase(FixedTimeProvider(LocalDateTime.of(2028, 3, 29, 12, 0)))

        // when
        val payload = payload(from = at("2028-03-01"), to = at("2028-03-31"), useCase = march29)

        // then
        payload.soFar shouldBe SoFar(
            first = day("2028-03-01"),
            last = day("2028-03-29"),
            spent = 12.0,
            lastMonth = SameDayLastMonth(day("2028-02-01"), day("2028-02-29"), "Feb 29", spent = 30.0),
        )
        payload.lookup("soFar.days") shouldBe FigureValue.Count(29.0)
    }

    @Test
    fun `so far isn't set against a month tracked only from after its first day`() = runTest {
        // given: tracked since October 5th
        val bank = numbers.account("Bank")
        numbers.expense(bank, 40.0, on = at("2026-10-05"))
        numbers.expense(bank, 25.0, on = at("2026-11-02"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.soFar shouldBe
            SoFar(first = day("2026-11-01"), last = day("2026-11-15"), spent = 25.0, lastMonth = null)
        payload.lookup("soFar.lastMonth").shouldBeNull()
        payload.lookup("soFar.lastMonthDay").shouldBeNull()
    }

    @Test
    fun `with nothing tracked yet, so far is nothing in the days gone, set against nothing`() = runTest {
        // when
        val payload = payload(from = null, to = null)

        // then
        payload.soFar shouldBe SoFar(first = day("2026-11-01"), last = day("2026-11-15"), spent = 0.0, lastMonth = null)
        payload.lookup("soFar.spent") shouldBe FigureValue.Amount(0.0)
        payload.lookup("soFar.days") shouldBe FigureValue.Count(15.0)
        payload.missingRates.shouldBeNull()
    }
}
