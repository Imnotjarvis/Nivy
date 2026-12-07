package com.nivy.simulator.usecase

import arrow.core.None
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.domain.pure.simulator.PastMonth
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
import java.time.ZoneOffset
import java.util.UUID

class SimulatorUseCaseTest {
    private val bank = account("Bank", includeInBalance = true)
    private val savings = account("Savings", includeInBalance = false)

    // Rent, planned every month from January 10th, planned so far to February 2027.
    private val rent = PlannedPaymentRule(
        id = PlannedPaymentRuleId(UUID(3L, 1L)),
        type = TransactionType.EXPENSE,
        account = bank.id,
        toAccount = null,
        amount = PositiveDouble.unsafe(500.0),
        category = null,
        title = null,
        description = null,
        startDate = Instant.parse("2026-01-10T10:00:00Z"),
        interval = PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.MONTH),
        endDate = null,
        creditCard = null,
    )
    private val rentPlanned = listOf("2026-11-10", "2026-12-10", "2027-01-10", "2027-02-10").map { day ->
        expense(bank, 500.0, "${day}T10:00:00Z", settled = day == "2026-11-10", rule = rent.id.value)
    }

    private var paid = listOf(
        // August to October: pay on the 1st, the rent paid, and everyday spending.
        income(bank, 2_000.0, "2026-08-01T09:00:00Z"),
        income(bank, 2_000.0, "2026-09-01T09:00:00Z"),
        income(bank, 2_000.0, "2026-10-01T09:00:00Z"),
        expense(bank, 500.0, "2026-08-10T10:00:00Z", rule = rent.id.value),
        expense(bank, 500.0, "2026-09-10T10:00:00Z", rule = rent.id.value),
        expense(bank, 500.0, "2026-10-10T10:00:00Z", rule = rent.id.value),
        expense(bank, 300.0, "2026-08-20T10:00:00Z"),
        expense(bank, 400.0, "2026-09-20T10:00:00Z"),
        expense(bank, 500.0, "2026-10-20T10:00:00Z"),
        // July began before the first paid transaction: left out.
        expense(bank, 900.0, "2026-07-03T10:00:00Z"),
        // A loan's money, a transfer and an account outside the balance count for nothing.
        income(bank, 5_000.0, "2026-09-05T10:00:00Z", loan = true),
        transfer(bank, savings, 700.0, "2026-09-06T10:00:00Z"),
        income(savings, 300.0, "2026-10-02T10:00:00Z"),
        // November so far: the pay, and 150 spent.
        income(bank, 2_000.0, "2026-11-01T09:00:00Z"),
        expense(bank, 150.0, "2026-11-05T10:00:00Z"),
    ) + rentPlanned.filter { it.settled }

    // A one-off income planned for January 2027.
    private val bonus = income(bank, 1_000.0, "2027-01-15T10:00:00Z", settled = false, rule = UUID(3L, 2L))

    // The pay, planned on the 1st from December 2026, so far for December: before, it was entered by hand.
    private val salary = rent.copy(
        id = PlannedPaymentRuleId(UUID(3L, 3L)),
        type = TransactionType.INCOME,
        amount = PositiveDouble.unsafe(2_000.0),
        startDate = Instant.parse("2026-12-01T09:00:00Z"),
    )
    private val salaryPlanned = listOf(
        income(bank, 2_000.0, "2026-12-01T09:00:00Z", settled = false, rule = salary.id.value),
    )
    private var rules = listOf(rent)
    private var dueSalaries = emptyList<Transaction>()

    private val useCase = SimulatorUseCase(
        transactionRepository = mockk<TransactionRepository> {
            coEvery { findFirstPaidTime() } returns Instant.parse("2026-07-03T10:00:00Z")
            coEvery { findAllBetween(any(), any()) } answers {
                val (from, to) = firstArg<Instant>() to secondArg<Instant>()
                paid.filter { it.time in from..to }
            }
            coEvery { findAllDueToBetween(any(), any()) } answers {
                val (from, to) = firstArg<Instant>() to secondArg<Instant>()
                (rentPlanned.filter { !it.settled } + bonus + dueSalaries).filter { it.time in from..to }
            }
            coEvery { findAllByRecurringRuleId(rent.id.value) } returns rentPlanned
            coEvery { findAllByRecurringRuleId(salary.id.value) } answers { dueSalaries }
        },
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(bank, savings) },
        plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository> {
            coEvery { findAllByOneTime(oneTime = false) } answers { rules }
        },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balance(any(), any()) } returns BigDecimal.valueOf(5_000.0)
        },
        exchangeUseCase = mockk<ExchangeUseCase> { coEvery { convert(any<PositiveValue>(), any()) } returns None },
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0)),
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the past months are the complete ones since the first paid transaction`() = runTest {
        // when
        val ahead = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)

        // then: all the money in, and the everyday spending
        ahead.past shouldBe listOf(
            PastMonth(YearMonth.of(2026, 8), income = 2_000.0, everyday = 300.0),
            PastMonth(YearMonth.of(2026, 9), income = 2_000.0, everyday = 400.0),
            PastMonth(YearMonth.of(2026, 10), income = 2_000.0, everyday = 500.0),
        )
    }

    @Test
    fun `five years ahead, each with the planned payments due in it`() = runTest {
        // when
        val months = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR).months.shouldNotBeNull()

        // then: from December, the rent planned so far, then as its rule goes on, and January's bonus
        months.size shouldBe 60
        months.first().month shouldBe YearMonth.of(2026, 12)
        months.last().month shouldBe YearMonth.of(2031, 11)
        months.map { it.planned }.distinct() shouldBe listOf(500.0)
        months[1].plannedIncome shouldBe 1_000.0
        months.filter { it.plannedIncome > 0 }.size shouldBe 1
        // and as the past months went, the median one with none like them
        months.first().income shouldBe 2_000.0
        months.first().everyday shouldBe 400.0
    }

    @Test
    fun `a planned pay comes in once, the pay entered by hand before it not again`() = runTest {
        // given the pay planned from December, the past's pay having been entered by hand
        rules = listOf(rent, salary)
        dueSalaries = salaryPlanned

        // when
        val months = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR).months.shouldNotBeNull()

        // then: each month's money in is what's planned in it, January's bonus too
        months.first().moneyIn shouldBe 2_000.0
        months[1].moneyIn shouldBe 2_000.0 + 1_000.0
        months.last().moneyIn shouldBe 2_000.0
    }

    @Test
    fun `the savings start from the balance, with what the rest of the month likely brings`() = runTest {
        // when
        val ahead = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)

        // then: November's pay has come, 250 more of everyday spending likely goes, and its rent is paid
        ahead.now shouldBe 5_000.0
        ahead.start shouldBe 4_750.0
    }

    @Test
    fun `the past months leave out what's left out of the statistics, as does the month so far`() = runTest {
        // given
        val without = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)
        paid = paid + listOf(
            expense(bank, 10_000.0, "2026-09-21T10:00:00Z").leftOut(),
            income(bank, 10_000.0, "2026-10-03T09:00:00Z").leftOut(),
            expense(bank, 3_000.0, "2026-11-06T10:00:00Z").leftOut(),
        )

        // when
        val ahead = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)

        // then
        ahead shouldBe without
    }

    @Test
    fun `a rule falls on the days the generator plans, after a day and up to its end day`() {
        val zone = ZoneOffset.UTC
        val endOfMonth = rent.copy(
            startDate = Instant.parse("2027-01-31T10:00:00Z"),
            endDate = Instant.parse("2027-04-30T10:00:00Z"),
        )

        occurrences(
            rule = endOfMonth,
            after = Instant.parse("2027-01-31T10:00:00Z"),
            until = Instant.parse("2027-12-31T10:00:00Z"),
            zone = zone,
        ) shouldBe listOf("2027-02-28", "2027-03-31", "2027-04-30").map { Instant.parse("${it}T10:00:00Z") }
    }

    private fun income(
        account: Account,
        amount: Double,
        time: String,
        settled: Boolean = true,
        loan: Boolean = false,
        rule: UUID? = null,
    ): Transaction = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = settled,
        metadata = metadata(rule).copy(loanId = if (loan) UUID(9L, 9L) else null),
        value = eur(amount),
        account = account.id,
    )

    private fun expense(account: Account, amount: Double, time: String, settled: Boolean = true, rule: UUID? = null) =
        Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse(time),
            settled = settled,
            metadata = metadata(rule),
            value = eur(amount),
            account = account.id,
        )

    private fun transfer(from: Account, to: Account, amount: Double, time: String): Transaction = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = metadata(null),
        fromAccount = from.id,
        fromValue = eur(amount),
        toAccount = to.id,
        toValue = eur(amount),
    )

    private fun metadata(rule: UUID?) = TransactionMetadata(
        recurringRuleId = rule,
        paidForDateTime = null,
        loanId = null,
        loanRecordId = null,
        purchaseDateTime = null,
    )

    private fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)

    private fun account(name: String, includeInBalance: Boolean) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.EUR,
        color = ColorInt(0),
        icon = null,
        includeInBalance = includeInBalance,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )
}
