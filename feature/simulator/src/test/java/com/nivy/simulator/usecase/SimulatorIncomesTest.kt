package com.nivy.simulator.usecase

import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/** Each month ahead has each income once, entered by hand or planned, after a year of nothing but incomes. */
class SimulatorIncomesTest {
    private val bank = account(1L, AssetCode.EUR)
    private val pocket = account(2L, AssetCode.EUR)
    private val dollars = account(3L, AssetCode.USD)

    // What came in each month, from November 2025, 0, to this one, 12: an amount, and the plan that paid it, none
    // for one entered by hand.
    private var incomes: (month: Int) -> List<Pair<Double, PlannedPaymentRule?>> = { emptyList() }

    // The plans there are now.
    private var plans = emptyList<PlannedPaymentRule>()

    @Test
    fun `an income entered by hand comes in beside a salary planned all along, however small`() = runTest {
        // given 2,000 its plan has paid for a year
        val salary = plan(2_000.0, from = "2025-11")
        plans = listOf(salary)

        // then: each with the salary, every month ahead
        for (byHand in listOf(300.0, 500.0, 660.0, 670.0, 1_000.0)) {
            incomes = { listOf(2_000.0 to salary, byHand to null) }
            moneyIn() shouldBe List(60) { 2_000.0 + byHand }
        }
    }

    @Test
    fun `an income entered by hand beside a planned salary is still to come this month`() = runTest {
        // given 2,000 its plan has paid for a year, this month's too, and 500 by hand each month but this one
        val salary = plan(2_000.0, from = "2025-11")
        plans = listOf(salary)
        incomes = { month -> listOf(2_000.0 to salary) + listOf(500.0 to null).filter { month < 12 } }

        // then
        monthsAhead().start shouldBe Savings + 500.0
    }

    @Test
    fun `planning one of two incomes entered by hand brings no more in, then and as its plan pays`() = runTest {
        // given 2,000 and 800 a month for a year, the 2,000 paid by its plan in the last months, none to all of them
        for (paid in 0..12) {
            val salary = plan(2_000.0, from = "${YearMonth.of(2026, 12).minusMonths(paid.toLong())}")
            plans = listOf(salary)
            incomes = { month -> listOf(2_000.0 to salary.takeIf { month > 12 - paid }, 800.0 to null) }

            // then
            moneyIn() shouldBe List(60) { 2_800.0 }
        }
    }

    @Test
    fun `a planned salary entered by hand in some months counts once`() = runTest {
        // given 2,000 a month for a year, by its plan or, its payment skipped, by hand; and 500 by hand
        val salary = plan(2_000.0, from = "2025-11")
        plans = listOf(salary)
        incomes = { month -> listOf(2_000.0 to salary.takeIf { month % 3 == 0 }, 500.0 to null) }

        // then
        moneyIn() shouldBe List(60) { 2_500.0 }
    }

    @Test
    fun `a raise takes nothing from an income entered by hand beside the pay`() = runTest {
        // given 2,000 its plan has paid all along, and 500 by hand; planned at 2,300 from now on, or at 3,000
        for (raised in listOf(2_300.0, 3_000.0)) {
            val salary = plan(raised, from = "2025-11")
            plans = listOf(salary)
            incomes = { listOf(2_000.0 to salary, 500.0 to null) }
            moneyIn() shouldBe List(60) { raised + 500.0 }
        }

        // and with a new plan for the 2,300, after an old one, or after the pay was entered by hand
        plans = listOf(plan(2_300.0))
        for (before in listOf(plan(2_000.0, from = "2025-11", id = 2L), null)) {
            incomes = { listOf(2_000.0 to before, 500.0 to null) }
            moneyIn() shouldBe List(60) { 2_800.0 }
        }
    }

    @Test
    fun `an income planned in another currency, or on another account, is the one entered by hand before`() = runTest {
        // given 2,000 and 800 by hand for a year; the 800 planned as 1,000 dollars, or the 2,000 on another account
        incomes = { listOf(2_000.0 to null, 800.0 to null) }

        // then
        for (planned in listOf(plan(1_000.0).copy(account = dollars.id), plan(2_000.0).copy(account = pocket.id))) {
            plans = listOf(planned)
            moneyIn() shouldBe List(60) { 2_800.0 }
        }
    }

    @Test
    fun `pay every two weeks, by hand and then planned, leaves the income beside it`() = runTest {
        // given 1,000 twice a month and 300, by hand; the pay planned every two weeks from December 4th on
        val pay = plan(1_000.0).copy(interval = every(2, IntervalType.WEEK))
        plans = listOf(pay.copy(startDate = Instant.parse("2026-12-04T09:00:00Z")))
        incomes = { listOf(1_000.0 to null, 1_000.0 to null, 300.0 to null) }

        // then: the 4th and 18th of December; the 1st, 15th and 29th of January
        moneyIn().take(2) shouldBe listOf(2_300.0, 3_300.0)
    }

    @Test
    fun `a pay entered by hand in parts and planned as one counts once`() = runTest {
        // given 1,500 and 500 by hand each month, or parts further apart; then 2,000 planned
        plans = listOf(plan(2_000.0))
        for (part in listOf(1_500.0, 1_600.0, 1_700.0)) {
            incomes = { listOf(part to null, 2_000.0 - part to null) }
            moneyIn() shouldBe List(60) { 2_000.0 }
        }

        // and with a new income planned as well, 300 from now on, or 800 from March on beside two parts of 1,000
        incomes = { listOf(1_500.0 to null, 500.0 to null) }
        plans = listOf(plan(2_000.0), plan(300.0, id = 2L))
        moneyIn() shouldBe List(60) { 2_300.0 }
        incomes = { listOf(1_000.0 to null, 1_000.0 to null) }
        plans = listOf(plan(2_000.0), plan(800.0, from = "2027-03", id = 2L))
        moneyIn() shouldBe List(3) { 2_000.0 } + List(57) { 2_800.0 }

        // but an income of just 50 beside a pay of 2,000 is no part of it
        plans = listOf(plan(2_000.0))
        incomes = { listOf(2_000.0 to null, 50.0 to null) }
        moneyIn() shouldBe List(60) { 2_050.0 }
    }

    @Test
    fun `incomes entered by hand and planned a little lower count once each`() = runTest {
        // given 2,100 and 130 by hand, planned as 2,000 and 100
        plans = listOf(plan(2_000.0), plan(100.0, id = 2L))
        incomes = { listOf(2_100.0 to null, 130.0 to null) }

        // then
        moneyIn() shouldBe List(60) { 2_100.0 }
    }

    @Test
    fun `an income planned every other month leaves the one entered by hand beside it`() = runTest {
        // given 1,000 every other month, its plan paying it all along, and 600 by hand each month
        val rent = plan(1_000.0, from = "2025-11").copy(interval = every(2, IntervalType.MONTH))
        plans = listOf(rent)
        incomes = { month -> listOf(600.0 to null) + listOf(1_000.0 to rent).filter { month % 2 == 0 } }

        // then: December without it, January with it
        moneyIn().take(3) shouldBe listOf(600.0, 1_600.0, 600.0)
    }

    @Test
    fun `an income that comes every other month, by hand and then planned, counts once`() = runTest {
        // given 1,000 every other month by hand, then planned from December on; alone, or beside other incomes
        val rent = plan(1_000.0).copy(interval = every(2, IntervalType.MONTH))
        val salary = plan(2_000.0, from = "2025-11", id = 2L)
        fun beside(vararg others: Pair<Double, PlannedPaymentRule?>) {
            plans = listOfNotNull(rent, others.firstNotNullOfOrNull { it.second })
            incomes = { month -> others.toList() + listOf(1_000.0 to null).filter { month % 2 == 0 } }
        }

        // then: December with it, January without it
        beside()
        moneyIn().take(3) shouldBe listOf(1_000.0, 0.0, 1_000.0)
        beside(2_000.0 to salary)
        moneyIn().take(3) shouldBe listOf(3_000.0, 2_000.0, 3_000.0)
        beside(2_000.0 to null)
        moneyIn().take(3) shouldBe listOf(3_000.0, 2_000.0, 3_000.0)
        beside(300.0 to null)
        moneyIn().take(3) shouldBe listOf(1_300.0, 300.0, 1_300.0)

        // and a new one isn't the 1,000 that comes in every month
        incomes = { listOf(1_000.0 to null) }
        moneyIn().take(3) shouldBe listOf(2_000.0, 1_000.0, 2_000.0)
    }

    @Test
    fun `a pay entered by hand again after its plan ended comes in beside another planned income`() = runTest {
        // given 200 planned all along, and a pay of 2,000 its plan paid, then by hand for three months or more
        val sideJob = plan(200.0, from = "2025-11")
        val ended = plan(2_000.0, from = "2025-11", id = 2L)
        plans = listOf(sideJob)
        for (byHand in 3..11) {
            incomes = { month -> listOf(200.0 to sideJob, 2_000.0 to ended.takeIf { month < 12 - byHand }) }
            moneyIn() shouldBe List(60) { 2_200.0 }
        }

        // but one that stopped with its plan doesn't, or with a last payment by hand the month after or later
        for (last in listOf(null, 6, 8, 11)) {
            incomes = { month ->
                listOf(200.0 to sideJob) + listOf(2_000.0 to ended).filter { month < 6 } +
                    listOf(1_500.0 to null).filter { month == last }
            }
            moneyIn() shouldBe List(60) { 200.0 }
        }
        incomes = { month -> listOf(200.0 to sideJob, if (month < 11) 2_000.0 to ended else 1_500.0 to null) }
        moneyIn() shouldBe List(60) { 200.0 }
    }

    // The money in of each month ahead.
    private suspend fun moneyIn(): List<Double> = monthsAhead().months.shouldNotBeNull().map { it.moneyIn }

    // As of November 15th, 2026, with a dollar worth 0.8.
    private suspend fun monthsAhead(): MonthsAhead {
        val paid = (0..12).flatMap { month ->
            val day = "${YearMonth.of(2025, 11).plusMonths(month.toLong())}-01T09:00:00Z"
            incomes(month).map { (amount, plan) -> income(amount, day, plan) }
        }
        val transactionRepository = mockk<TransactionRepository> {
            coEvery { findFirstPaidTime() } returns Instant.parse("2025-10-01T09:00:00Z")
            coEvery { findAllBetween(any(), any()) } answers {
                paid.filter { it.time in firstArg<Instant>()..secondArg<Instant>() }
            }
            coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
            coEvery { balanceChanges(any(), any()) } returns emptyList()
        }
        val creditCards = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() }
        return SimulatorUseCase(
            transactionRepository = transactionRepository,
            accountRepository = mockk { coEvery { findAll() } returns listOf(bank, pocket, dollars) },
            plannedPaymentRuleRepository = mockk { coEvery { findAllByOneTime(oneTime = false) } returns plans },
            countedDueUseCase = CountedDueUseCase(
                transactionRepository = transactionRepository,
                creditCardChargeUseCase = CreditCardChargeUseCase(creditCards, TestTimeConverter()),
            ),
            walletBalanceUseCase = mockk { coEvery { balance(any(), any()) } returns BigDecimal.valueOf(Savings) },
            exchangeUseCase = mockk { coEvery { convert(any<PositiveValue>(), any()) } returns Some(euros(0.8)) },
            timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0)),
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ).monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)
    }

    // An income of [amount] planned on the 1st of each month from [from] on, paid or skipped until today.
    private fun plan(amount: Double, from: String = "2026-12", id: Long = 1L) = PlannedPaymentRule(
        id = PlannedPaymentRuleId(UUID(4L, id)),
        type = TransactionType.INCOME,
        account = bank.id,
        toAccount = null,
        amount = PositiveDouble.unsafe(amount),
        category = null,
        title = null,
        description = null,
        startDate = Instant.parse("$from-01T09:00:00Z"),
        interval = every(1, IntervalType.MONTH),
        endDate = null,
        creditCard = null,
        plannedUntil = Instant.parse("2026-11-02T00:00:00Z"),
    )

    private fun every(count: Int, type: IntervalType) = PlannedPaymentInterval(PositiveInt.unsafe(count), type)

    private fun income(amount: Double, time: String, plan: PlannedPaymentRule?) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = TransactionMetadata(
            recurringRuleId = plan?.id?.value,
            paidForDateTime = null,
            loanId = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = euros(amount),
        account = bank.id,
    )

    private fun euros(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)

    private fun account(id: Long, currency: AssetCode) = Account(
        id = AccountId(UUID(5L, id)),
        name = NotBlankTrimmedString.unsafe("Account $id"),
        asset = currency,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        const val Savings = 10_000.0
    }
}
