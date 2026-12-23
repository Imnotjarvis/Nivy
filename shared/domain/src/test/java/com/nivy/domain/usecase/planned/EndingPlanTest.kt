package com.nivy.domain.usecase.planned

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.Transaction
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/**
 * A plan with an end date, paid, skipped and moved as the app does it, on November 15, 2026: what it
 * planned once doesn't come back, unless Undo brings it back.
 */
class EndingPlanTest {
    private val home = HomeNumbers()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }
    private val rulesDao = FakePlannedPaymentDao()
    private val rules = PlannedPaymentRuleRepository(
        plannedPaymentRuleDao = rulesDao,
        writePlannedPaymentRuleDao = rulesDao,
        mapper = PlannedPaymentRuleMapper(),
        dispatchersProvider = TestDispatchersProvider,
    )
    private val generator = PlannedPaymentsGenerator(
        transactionRepository = home.transactions,
        accountRepository = home.accounts,
        plannedPaymentRuleRepository = rules,
        exchangeUseCase = home.exchange,
        timeProvider = Today,
        databaseTransaction = databaseTransaction,
        tagRepository = home.tags,
    )
    private val undoOffers = UndoOffers(mockk(relaxed = true))
    private val due = DueTransactionsUseCase(
        transactionRepository = home.transactions,
        plannedPaymentRuleRepository = rules,
        tagRepository = home.tags,
        currencyRepository = mockk(),
        transactionAmountsUseCase = mockk(),
        plannedPaymentsGenerator = generator,
        creditCardChargeUseCase = mockk<CreditCardChargeUseCase> { coEvery { dated(any()) } answers { firstArg() } },
        exchangeUseCase = home.exchange,
        appPreferences = mockk(),
        timeProvider = Today,
        timeConverter = HomeNumbers.timeConverter,
        databaseTransaction = databaseTransaction,
        undoOffers = undoOffers,
    )
    private val dates = PlannedPaymentDatesUseCase(home.transactions, Today, TestDispatchersProvider)

    @Test
    fun `the last payment skipped while an earlier one is unpaid stays gone, and the plan ends without it`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")

        // when
        due.skip(listOf(course.payment("2026-12-01")))
        due.pay(course.payment("2026-10-01"))

        // then: it isn't the next one either
        course.unpaid() shouldBe listOf(at("2026-11-01"))
        dates.dates(listOf(course.now())).getValue(course.id) shouldBe PlanDates(overdueSince = at("2026-11-01"))

        // when
        due.pay(course.payment("2026-11-01"))

        // then
        course.unpaid() shouldBe emptyList()
        rules.findById(course.id) shouldBe null
    }

    @Test
    fun `the last payment moved earlier doesn't come back on the day it was planned for`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        val last = course.payment("2026-12-01")
        home.transactions.save(last.copy(time = at("2026-11-20")))

        // when
        due.pay(course.payment("2026-10-01"))
        due.pay(course.payment("2026-11-20"))

        // then
        course.unpaid() shouldBe listOf(at("2026-11-01"))
    }

    @Test
    fun `the last payment deleted from its page doesn't come back`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        home.transactions.deleteById(course.payment("2026-12-01").id)

        // when
        due.pay(course.payment("2026-10-01"))

        // then
        course.unpaid() shouldBe listOf(at("2026-11-01"))
    }

    @Test
    fun `the payment planned after one taken back is planned again once it's paid`() = runTest {
        // given: 92 days, the first 72 planned
        val parking = plan(from = "2026-11-01", to = "2027-01-31", every = IntervalType.DAY)
        parking.unpaid().last() shouldBe at("2027-01-11")
        due.pay(parking.payment("2026-11-01"))
        parking.unpaid().last() shouldBe at("2027-01-12")

        // when
        undo()

        // then
        parking.unpaid().size shouldBe 72
        parking.unpaid().last() shouldBe at("2027-01-11")

        // when
        due.pay(parking.payment("2026-11-01"))

        // then
        parking.unpaid().size shouldBe 72
        parking.unpaid().last() shouldBe at("2027-01-12")
    }

    @Test
    fun `a plan changed before a payment is taken back keeps what it planned since, each once`() = runTest {
        // given
        val parking = plan(from = "2026-11-01", to = "2027-01-31", every = IntervalType.DAY)
        due.pay(parking.payment("2026-11-01"))
        val monthLater = parking.copy(startDate = at("2026-12-01"))
        val before = parking.now()
        rules.save(monthLater)
        generator.generate(monthLater, previous = before)

        // when
        undo()
        due.pay(parking.payment("2026-11-01"))

        // then: December and January
        parking.unpaid().size shouldBe 62
        parking.unpaid().toSet().size shouldBe 62
    }

    @Test
    fun `renamed, a plan still knows what it has planned`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        due.skip(listOf(course.payment("2026-12-01")))

        // when: saved as its editor does, twice
        listOf("Course", "Dance course").forEach { name ->
            val previous = course.now()
            val renamed = course.copy(title = NotBlankTrimmedString.unsafe(name))
            rules.save(renamed)
            generator.generate(renamed, previous)
        }
        due.pay(course.payment("2026-10-01"))

        // then
        course.unpaid() shouldBe listOf(at("2026-11-01"))
    }

    private suspend fun undo() = undoOffers.accept(undoOffers.current.value!!)

    /** The plan as the database keeps it. */
    private suspend fun PlannedPaymentRule.now(): PlannedPaymentRule = checkNotNull(rules.findById(id))

    private suspend fun PlannedPaymentRule.payment(date: String): Transaction =
        home.transactions.findAllByRecurringRuleId(id.value).single { !it.settled && it.time == at(date) }

    private suspend fun PlannedPaymentRule.unpaid(): List<Instant> =
        home.transactions.findAllByRecurringRuleId(id.value).filterNot { it.settled }.map { it.time }.sorted()

    // A new plan with its payments, as its editor saves it.
    private suspend fun plan(
        from: String,
        to: String,
        every: IntervalType = IntervalType.MONTH,
    ): PlannedPaymentRule {
        val plan = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = EXPENSE,
            account = home.account("Bank").id,
            toAccount = null,
            amount = PositiveDouble.unsafe(20.0),
            category = null,
            title = null,
            description = null,
            startDate = at(from),
            interval = PlannedPaymentInterval(PositiveInt.unsafe(1), every),
            endDate = at(to),
            creditCard = null,
        )
        rules.save(plan)
        generator.generate(plan, previous = null)
        return plan
    }

    private companion object {
        // Noon of [date], in UTC.
        fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
    }
}
