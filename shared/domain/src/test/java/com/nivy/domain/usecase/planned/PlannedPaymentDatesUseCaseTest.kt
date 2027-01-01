package com.nivy.domain.usecase.planned

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** When each planned payment is due next, by its payments still to pay, on November 15, 2026. */
class PlannedPaymentDatesUseCaseTest {
    private val home = HomeNumbers()
    private val useCase = PlannedPaymentDatesUseCase(
        transactionRepository = home.transactions,
        timeProvider = Today,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `each plan's next payment is its first one still to pay`() = runTest {
        // given
        val bank = home.account("Bank")
        val rent = plan(start = "2024-12-01")
        val salary = plan(start = "2024-01-27")
        bank.due(rent, "2027-01-01", "2026-12-01", "2027-02-01")
        bank.due(salary, "2026-11-27")

        // then
        useCase.dates(listOf(rent, salary)) shouldBe mapOf(
            rent.id to PlanDates(next = at("2026-12-01")),
            salary.id to PlanDates(next = at("2026-11-27")),
        )
    }

    @Test
    fun `a payment whose day has passed is overdue, beside the next one, and comes first`() = runTest {
        // given
        val phone = plan(start = "2026-01-03")
        home.account("Bank").due(phone, "2026-10-03", "2026-11-03", "2026-12-03")

        // when
        val dates = datesOf(phone)

        // then
        dates shouldBe PlanDates(next = at("2026-12-03"), overdueSince = at("2026-10-03"))
        dates.first shouldBe at("2026-10-03")
    }

    @Test
    fun `a payment due earlier today is still the next one`() = runTest {
        // given
        val phone = plan(start = "2026-01-15")
        val morning = Instant.parse("2026-11-15T00:00:00Z")
        home.planned(home.account("Bank"), EXPENSE, 18.0, morning, rule = phone.id.value)

        // when
        val dates = datesOf(phone)

        // then
        dates shouldBe PlanDates(next = morning)
        dates.first shouldBe morning
    }

    @Test
    fun `a payment made isn't still to pay`() = runTest {
        // given
        val rent = plan(start = "2026-11-03")
        val bank = home.account("Bank")
        bank.paid(rent, "2026-11-03")
        bank.due(rent, "2026-12-03")

        // then
        datesOf(rent) shouldBe PlanDates(next = at("2026-12-03"))
    }

    @Test
    fun `a plan with only overdue payments planned is next due by its schedule`() = runTest {
        // given
        val phone = plan(start = "2026-09-20", plannedUntil = "2026-10-20")
        home.account("Bank").due(phone, "2026-09-20", "2026-10-20")

        // then
        datesOf(phone) shouldBe PlanDates(next = at("2026-11-20"), overdueSince = at("2026-09-20"))
    }

    @Test
    fun `a plan paid ahead of time, with none planned after, is next due after what was paid`() = runTest {
        // given
        val passport = plan(start = "2026-11-20", every = 5 to IntervalType.YEAR, plannedUntil = "2026-11-20")
        home.account("Bank").paid(passport, "2026-11-20")

        // then
        datesOf(passport) shouldBe PlanDates(next = at("2031-11-20"))
    }

    @Test
    fun `a plan whose last payment was skipped ahead of time has no next date`() = runTest {
        // given: October's still to pay, and November's, on the 20th, skipped
        val course = plan(start = "2026-09-20", plannedUntil = "2026-11-20").copy(endDate = at("2026-11-25"))
        home.account("Bank").due(course, "2026-10-20")

        // then
        datesOf(course) shouldBe PlanDates(overdueSince = at("2026-10-20"))
    }

    @Test
    fun `a plan past its end has no next date, only what's overdue`() = runTest {
        // given
        val course = plan(start = "2026-09-12", plannedUntil = "2026-11-12").copy(endDate = at("2026-11-12"))
        home.account("Bank").due(course, "2026-10-12", "2026-11-12")

        // then
        datesOf(course) shouldBe PlanDates(overdueSince = at("2026-10-12"))
    }

    @Test
    fun `a plan without a payment, and a one-time one that's paid, have no dates`() = runTest {
        // given
        val gone = plan(start = "2026-01-01")
        val once = plan(start = "2026-11-20", every = null)
        val bank = home.account("Bank")
        bank.paid(once, "2026-11-20")
        // One of no plan.
        home.planned(bank, EXPENSE, 20.0, at("2026-11-20"))

        // then
        datesOf(gone) shouldBe PlanDates()
        datesOf(once) shouldBe PlanDates()
    }

    private suspend fun datesOf(plan: PlannedPaymentRule) = useCase.dates(listOf(plan)).getValue(plan.id)

    private suspend fun Account.due(plan: PlannedPaymentRule, vararg dates: String) = dates.forEach {
        home.planned(this, EXPENSE, 20.0, at(it), rule = plan.id.value)
    }

    // Paid three days early, for [date].
    private suspend fun Account.paid(plan: PlannedPaymentRule, date: String) = home.transactionDao.save(
        TransactionEntity(
            accountId = id.value,
            type = EXPENSE,
            amount = 20.0,
            dateTime = at(date).minusSeconds(3 * 86_400),
            paidForDateTime = at(date),
            recurringRuleId = plan.id.value,
        )
    )

    private fun plan(
        start: String,
        every: Pair<Int, IntervalType>? = 1 to IntervalType.MONTH,
        plannedUntil: String? = null,
    ) = PlannedPaymentRule(
        id = PlannedPaymentRuleId(UUID.randomUUID()),
        type = EXPENSE,
        account = AccountId(UUID(0, 1)),
        toAccount = null,
        amount = PositiveDouble.unsafe(20.0),
        category = null,
        title = null,
        description = null,
        startDate = at(start),
        interval = every?.let { (n, type) -> PlannedPaymentInterval(PositiveInt.unsafe(n), type) },
        endDate = null,
        creditCard = null,
        plannedUntil = plannedUntil?.let(::at),
    )

    private companion object {
        // Noon of [date], in UTC.
        fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
    }
}
