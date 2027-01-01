package com.nivy.domain.usecase.insights

import com.nivy.base.model.LoanType
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.db.entity.LoanRecordEntity
import com.nivy.domain.usecase.loan.OpenLoans
import com.nivy.wallet.domain.pure.spending.Runway
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * What a payload holds as of today, whatever its period, on [InsightsPayloadFixture]: the salary
 * split, with what's spent and left of its spending money, planned payments, loans, the balance and
 * how long it lasts, this month so far, and the categories' changes over the months before it.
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
    fun `what's spent of the spending money counts the purchases by choice, those charged later too`() = runTest {
        // given: a salary of 3,000.00, and 700.00 of bills, one paid and one still due
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        salary = 3_000.0
        numbers.income(bank, 3_000.0, on = at("2026-11-01"))
        save(bank, 500.0, at("2026-11-02"), recurring = true)
        numbers.planned(bank, TransactionType.EXPENSE, 200.0, due = at("2026-11-20"))
        // Purchases by choice: two so far, and a card's charged on the 25th
        numbers.expense(bank, 100.0, on = at("2026-11-03"))
        numbers.expense(bank, 50.0, on = at("2026-11-10"))
        numbers.expense(bank, 150.0, on = at("2026-11-25"))
        // A loan's money, a purchase out of the balance and one left out of the statistics don't count
        save(bank, 300.0, at("2026-11-04"), loan = true)
        numbers.expense(hidden, 70.0, on = at("2026-11-05"))
        numbers.expense(bank, 1_000.0, on = at("2026-11-06"), leftOut = true)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: of the 2,300.00 of spending money, 300.00 spent, 150.00 of it charged later; what's
        // left, for each of the 15 days after today, the 15th
        val split = payload.split!!
        split.spendingMoney shouldBe 2_300.0
        split.spent shouldBe 300.0
        split.chargedLater shouldBe 150.0
        split.left shouldBe 2_000.0
        split.daysLeft shouldBe 15
        split.leftADay shouldBe 133.33
        payload.lookup("split.spent") shouldBe FigureValue.Amount(300.0)
        payload.lookup("split.chargedLater") shouldBe FigureValue.Amount(150.0)
        payload.lookup("split.left") shouldBe FigureValue.Amount(2_000.0)
        payload.lookup("split.daysLeft") shouldBe FigureValue.Count(15.0)
        payload.lookup("split.leftADay") shouldBe FigureValue.Amount(133.33)
        // Not this month so far, which counts the bill and not the card's purchase: 500, 100 and 50
        payload.lookup("soFar.spent") shouldBe FigureValue.Amount(650.0)
        payload.figures.getValue("split.spent").what shouldContain "split.chargedLater is already in it"
        payload.figures.getValue("split.spent").what shouldContain "Not soFar.spent"
    }

    @Test
    fun `spent beyond the spending money, what's left is below zero, and so is what's left a day`() = runTest {
        // given: 1,000.00 of spending money, and 1,300.00 spent by choice
        val bank = numbers.account("Bank")
        salary = 1_000.0
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 1_300.0, on = at("2026-11-08"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: 300.00 over, 20.00 a day for the 15 days left, with nothing charged later
        payload.split?.left shouldBe -300.0
        payload.split?.leftADay shouldBe -20.0
        payload.lookup("split.left") shouldBe FigureValue.Amount(-300.0)
        payload.lookup("split.leftADay") shouldBe FigureValue.Amount(-20.0)
        payload.lookup("split.chargedLater").shouldBeNull()
        // and it goes with its minus
        val now = Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("now").jsonObject
        val left = now.getValue("figures").jsonObject.getValue("split.left").jsonObject
        left.getValue("amount").jsonPrimitive.content shouldBe "-300"
    }

    @Test
    fun `what earlier months went over takes from what's left, and goes with the months it's of`() = runTest {
        // given: 1,000.00 of spending money a month, counted since September: 100.00 left of
        // September's, 550.00 over in October, and 250.00 spent in November
        val bank = numbers.account("Bank")
        salary = 1_000.0
        carrySince = YearMonth.of(2026, 9)
        numbers.expense(bank, 900.0, on = at("2026-09-12"))
        numbers.expense(bank, 1_550.0, on = at("2026-10-12"))
        numbers.expense(bank, 250.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: 450.00 over in all, so 300.00 of the month's own 750.00, 20.00 a day for the 15 left
        payload.split?.over shouldBe MonthsOver(
            amount = 450.0,
            first = YearMonth.of(2026, 9),
            last = YearMonth.of(2026, 10),
            name = "September to October",
        )
        payload.lookup("split.over") shouldBe FigureValue.Amount(450.0)
        payload.lookup("split.over.months") shouldBe FigureValue.Text("September to October")
        payload.lookup("split.spent") shouldBe FigureValue.Amount(250.0)
        payload.lookup("split.left") shouldBe FigureValue.Amount(300.0)
        payload.lookup("split.leftADay") shouldBe FigureValue.Amount(20.0)
        payload.figures.getValue("split.left").what shouldContain "less split.spent and split.over"
    }

    @Test
    fun `what earlier months saved adds nothing to what's left, and doesn't go`() = runTest {
        // given: 900.00 left of October's 1,000.00, and 250.00 spent in November
        val bank = numbers.account("Bank")
        salary = 1_000.0
        carrySince = YearMonth.of(2026, 10)
        numbers.expense(bank, 100.0, on = at("2026-10-12"))
        numbers.expense(bank, 250.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.split?.over.shouldBeNull()
        payload.lookup("split.over").shouldBeNull()
        payload.lookup("split.over.months").shouldBeNull()
        payload.lookup("split.left") shouldBe FigureValue.Amount(750.0)
        payload.lookup("split.leftADay") shouldBe FigureValue.Amount(50.0)
    }

    @Test
    fun `months from another day name the days of those that went over`() = runTest {
        // given: months from the 10th, October's, to November 9th, 200.00 over
        val bank = numbers.account("Bank")
        salary = 1_000.0
        carrySince = YearMonth.of(2026, 10)
        numbers.expense(bank, 1_200.0, on = at("2026-11-08"))
        numbers.expense(bank, 100.0, on = at("2026-11-12"))

        // when
        val split = payload(from = at("2026-11-10"), to = at("2026-12-09"), startDayOfMonth = 10).split

        // then
        split?.over shouldBe MonthsOver(
            amount = 200.0,
            first = YearMonth.of(2026, 10),
            last = YearMonth.of(2026, 10),
            name = "Oct 10 - Nov 9",
        )
        split?.left shouldBe 700.0
    }

    @Test
    fun `on the month's last day no day is left, and nothing goes a day`() = runTest {
        // given
        val bank = numbers.account("Bank")
        salary = 2_000.0
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 500.0, on = at("2026-11-12"))
        val november30 = useCase(FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0)))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"), useCase = november30)

        // then
        payload.split?.left shouldBe 1_500.0
        payload.split?.daysLeft shouldBe 0
        payload.split?.leftADay.shouldBeNull()
        payload.lookup("split.daysLeft") shouldBe FigureValue.Count(0.0)
        payload.lookup("split.leftADay").shouldBeNull()
    }

    @Test
    fun `without a salary, nothing goes of the spending money`() = runTest {
        // given: purchases, but no salary set
        val bank = numbers.account("Bank")
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 80.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.split.shouldBeNull()
        listOf("split.spent", "split.chargedLater", "split.left", "split.daysLeft", "split.leftADay").forEach {
            payload.lookup(it).shouldBeNull()
        }
        payload.lookup("soFar.spent") shouldBe FigureValue.Amount(80.0)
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
        payload.lookup("balance.monthsCovered") shouldBe FigureValue.Tenths(1.8)
    }

    @Test
    fun `what's sent is written the same whichever way the app writes numbers`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 3_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 1_234.56, on = at("2026-10-10"))
        val payload = payload(from = at("2026-10-01"), to = at("2026-11-30"))

        // when
        val sent = try {
            NumberDisplayFormat.entries.map { format ->
                AppNumberFormat.chosen = format
                payload.toJson()
            }
        } finally {
            AppNumberFormat.chosen = NumberDisplayFormat.Default
        }

        // then: 1,765.44 left at 1,234.56 a month
        sent.distinct() shouldBe listOf(payload.toJson())
        sent.first() shouldContain "\"amount\":1234.56"
        sent.first() shouldContain "\"text\":\"1.4\""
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
            payload.lookup("balance.monthsCovered") shouldBe FigureValue.Tenths(2_400.0 / 900.0)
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
    fun `the month tracking began in, but not on its first day, says nothing of how long the balance lasts`() =
        runTest {
            // given: tracked since September 20th, so October is the first month tracked whole
            val bank = numbers.account("Bank")
            numbers.income(bank, 5_000.0, on = at("2026-09-20"))
            numbers.expense(bank, 100.0, on = at("2026-09-25"))
            payload(from = at("2026-09-20"), to = at("2026-11-30")).balance shouldBe
                Balance(now = 4_900.0, runway = null)
            numbers.expense(bank, 1_000.0, on = at("2026-10-10"))

            // when
            val payload = payload(from = at("2026-09-20"), to = at("2026-11-30"))

            // then
            payload.balance shouldBe
                Balance(now = 3_900.0, runway = Runway(months = 3.9, monthly = 1_000.0, over = 1))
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

    @Test
    fun `shifts set the last 3 full months' spending by category against the 3 before, as Trends does`() = runTest {
        // given: tracked from May 1st, the first of the 6 full months before November; a bill among
        // the purchases, and a loan's money and a purchase out of the balance, which don't count
        val bank = numbers.account("Bank")
        val hidden = numbers.account("Hidden", included = false)
        val groceries = category("Groceries")
        val eatingOut = category("Eating out")
        val transport = category("Transport")
        numbers.income(bank, 9_000.0, on = at("2026-05-01"))
        // Groceries: 100.00 a month from May to July, 120.00 from August to October
        numbers.expense(bank, 300.0, on = at("2026-05-10"), category = groceries)
        numbers.expense(bank, 360.0, on = at("2026-09-10"), category = groceries)
        // Eating out: new, 30.00 a month
        numbers.expense(bank, 90.0, on = at("2026-10-10"), category = eatingOut)
        // Transport, a bill: 300.00 a month, then 150.00
        save(bank, 900.0, at("2026-06-10"), recurring = true, category = transport)
        save(bank, 450.0, at("2026-08-10"), recurring = true, category = transport)
        save(bank, 2_000.0, at("2026-09-15"), loan = true)
        numbers.expense(hidden, 500.0, on = at("2026-09-20"), category = groceries)
        // This month's purchases are none of it
        numbers.expense(bank, 40.0, on = at("2026-11-03"), category = groceries)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: the biggest moves first, a new category without a change
        payload.shifts shouldBe Shifts(
            before = ShiftMonths(day("2026-05-01"), day("2026-07-31"), "May to July"),
            after = ShiftMonths(day("2026-08-01"), day("2026-10-31"), "August to October"),
            items = listOf(
                ShiftFigures("Transport", before = 300.0, after = 150.0, change = -0.5),
                ShiftFigures("Eating out", before = 0.0, after = 30.0, change = null),
                ShiftFigures("Groceries", before = 100.0, after = 120.0, change = 0.2),
            ),
        )
        payload.lookup("shift.1.name") shouldBe FigureValue.Text("Transport")
        payload.lookup("shift.1.before") shouldBe FigureValue.Amount(300.0)
        payload.lookup("shift.1.after") shouldBe FigureValue.Amount(150.0)
        payload.lookup("shift.1.change") shouldBe FigureValue.Share(-0.5)
        payload.lookup("shift.2.after") shouldBe FigureValue.Amount(30.0)
        payload.lookup("shift.2.change").shouldBeNull()
        // Each says which months it's of, and goes with today's figures
        payload.figures.getValue("shift.1.before").what shouldContain "2026-05-01 to 2026-07-31"
        payload.figures.getValue("shift.1.after").what shouldContain "2026-08-01 to 2026-10-31"
        val now = Json.parseToJsonElement(payload.toJson()).jsonObject.getValue("now").jsonObject
        now.getValue("figures").jsonObject.keys shouldContain "shift.1.change"
        // whatever the period
        payload(from = at("2026-06-01"), to = at("2026-06-30")).shifts shouldBe payload.shifts
    }

    @Test
    fun `there are no shifts without 6 full months tracked before this one`() = runTest {
        // given: tracked from May 2nd, after May's first day
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        numbers.expense(bank, 300.0, on = at("2026-05-02"), category = groceries)
        numbers.expense(bank, 360.0, on = at("2026-09-10"), category = groceries)

        // when
        val payload = payload(from = at("2026-05-01"), to = at("2026-11-30"))

        // then
        payload.shifts.shouldBeNull()
        payload.lookup("shift.1.name").shouldBeNull()
    }

    @Test
    fun `with months starting on the 27th, the shifts' months run from the 27th, named by their days`() = runTest {
        // given: tracked from April 27th; this month started on October 27th
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        numbers.expense(bank, 300.0, on = at("2026-04-27"), category = groceries)
        numbers.expense(bank, 90.0, on = at("2026-10-26"), category = groceries)
        numbers.expense(bank, 50.0, on = at("2026-10-27"), category = groceries)

        // when
        val shifts = payload(from = at("2026-10-27"), to = at("2026-11-26"), startDayOfMonth = 27).shifts

        // then
        shifts shouldBe Shifts(
            before = ShiftMonths(day("2026-04-27"), day("2026-07-26"), "Apr 27 - Jul 26"),
            after = ShiftMonths(day("2026-07-27"), day("2026-10-26"), "Jul 27 - Oct 26"),
            items = listOf(ShiftFigures("Groceries", before = 100.0, after = 30.0, change = -0.7)),
        )
    }
}
