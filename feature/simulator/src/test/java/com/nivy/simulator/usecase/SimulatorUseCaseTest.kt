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
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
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
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getToAccount
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.domain.pure.simulator.KnownMonth
import com.nivy.wallet.domain.pure.simulator.PastMonth
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

class SimulatorUseCaseTest {
    private val bank = account("Bank", includeInBalance = true)
    private val savings = account("Savings", includeInBalance = false)
    private val pocket = account("Pocket", includeInBalance = true)

    // The bank account's credit card. Its statement closes with the month.
    private val bankCard = CreditCard(
        id = CreditCardId(UUID(7L, 1L)),
        account = bank.id,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = 20,
        statementClosingDay = null,
        creditLimit = null,
    )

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

    // A one-off planned payment's rule.
    private val oneOff = UUID(3L, 4L)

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

    // 300 moved to the savings every month on the 20th, planned so far for November: its rule.
    private val saving = rent.copy(
        id = PlannedPaymentRuleId(UUID(3L, 5L)),
        type = TransactionType.TRANSFER,
        toAccount = savings.id,
        amount = PositiveDouble.unsafe(300.0),
        startDate = Instant.parse("2026-11-20T10:00:00Z"),
    )
    private val savingPlanned = listOf(
        transfer(bank, savings, 300.0, "2026-11-20T10:00:00Z", settled = false, rule = saving.id.value),
    )
    private var rules = listOf(rent)
    private var dueSalaries = emptyList<Transaction>()

    // What's planned and not paid, salaries aside, and the accounts there are.
    private var due = rentPlanned.filter { !it.settled } + bonus
    private var accounts = listOf(bank, savings)

    // Today, and the balance now: when null, what the paid transactions add up to by then.
    private var today = LocalDateTime.of(2026, 11, 15, 12, 0)
    private var wallet: Double? = 5_000.0

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findFirstPaidTime() } returns Instant.parse("2026-07-03T10:00:00Z")
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            paid.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            (due + dueSalaries).filter { it.time in from..to }
        }
        coEvery { findAllByRecurringRuleId(rent.id.value) } returns rentPlanned
        coEvery { findAllByRecurringRuleId(saving.id.value) } answers { savingPlanned }
        coEvery { findAllByRecurringRuleId(salary.id.value) } answers { dueSalaries }
        coEvery { balanceChanges(any(), any()) } answers { changes(firstArg(), secondArg()) }
    }

    private val creditCardChargeUseCase = CreditCardChargeUseCase(
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findAll() } returns listOf(bankCard)
            coEvery { findById(bankCard.id) } returns bankCard
        },
        timeConverter = TestTimeConverter(),
    )

    // The use case as of [today].
    private val useCase
        get() = SimulatorUseCase(
            transactionRepository = transactionRepository,
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts } },
            plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository> {
                coEvery { findAllByOneTime(oneTime = false) } answers { rules }
            },
            countedDueUseCase = CountedDueUseCase(transactionRepository, creditCardChargeUseCase),
            walletBalanceUseCase = mockk<WalletBalanceUseCase> {
                coEvery { balance(any(), any()) } answers { BigDecimal.valueOf(wallet ?: walletNow()) }
            },
            exchangeUseCase = mockk<ExchangeUseCase> { coEvery { convert(any<PositiveValue>(), any()) } returns None },
            timeProvider = FixedTimeProvider(today),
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
    fun `a rule goes on after the last date it has planned, not after the last payment left of it`() = runTest {
        // given: its last one, in March, skipped ahead of time
        rules = listOf(
            rent.copy(
                endDate = Instant.parse("2027-03-20T10:00:00Z"),
                plannedUntil = Instant.parse("2027-03-10T10:00:00Z"),
            )
        )

        // when
        val months = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR).months.shouldNotBeNull()

        // then: December to February
        months.map { it.planned }.takeWhile { it > 0.0 } shouldBe listOf(500.0, 500.0, 500.0)
        months.sumOf { it.planned } shouldBe 1_500.0
    }

    @Test
    fun `a planned payment on a card is paid in the month the card charges it, planned so far or not yet`() = runTest {
        // given: the rent, due on the 10th, on the card, which charges it on the 20th of the next month
        rules = listOf(rent.copy(creditCard = bankCard.id))
        due = due.map { it.copy(metadata = it.metadata.copy(creditCard = bankCard.id)) }

        // when
        val months = monthsAhead().months.shouldNotBeNull()

        // then: December's in January, and so on; January's bonus as before
        months.map { it.planned } shouldBe listOf(0.0) + List(59) { 500.0 }
        months.map { it.plannedIncome } shouldBe listOf(0.0, 1_000.0) + List(58) { 0.0 }
    }

    @Test
    fun `a planned transfer to an account out of the balance is spent, planned so far or not yet`() = runTest {
        // given
        val without = monthsAhead()
        rules = listOf(rent, saving)
        due = due + savingPlanned

        // when
        val ahead = monthsAhead()

        // then: November's 300 before it closes, and each month's with the rent
        ahead.start shouldBe without.start - 300.0
        ahead.months.shouldNotBeNull().map { it.planned } shouldBe List(60) { 800.0 }
        // and the pay, no planned payment of its own, still comes in as in the past
        ahead.months.shouldNotBeNull().map { it.moneyIn } shouldBe without.months.shouldNotBeNull().map { it.moneyIn }
    }

    @Test
    fun `a planned transfer on a card is spent in the month the card charges it`() = runTest {
        // given: due on the 20th, charged on the 20th of the next month
        rules = listOf(rent, saving.copy(creditCard = bankCard.id))
        due = due + savingPlanned.map { it.copy(metadata = it.metadata.copy(creditCard = bankCard.id)) }

        // when
        val ahead = monthsAhead()

        // then
        ahead.start shouldBe 4_600.0
        ahead.months.shouldNotBeNull().map { it.planned } shouldBe List(60) { 800.0 }
    }

    @Test
    fun `a planned transfer from an account out of the balance comes in, with the usual pay`() = runTest {
        // given: 300 back from the savings each month
        val without = monthsAhead().months.shouldNotBeNull()
        rules = listOf(
            rent,
            saving.copy(account = savings.id, toAccount = bank.id, plannedUntil = saving.startDate),
        )

        // when
        val months = monthsAhead().months.shouldNotBeNull()

        // then
        months.map { it.planned } shouldBe without.map { it.planned }
        months.map { it.moneyIn } shouldBe without.map { it.moneyIn + 300.0 }
    }

    @Test
    fun `a planned transfer between accounts in the balance is neither spent nor money in`() = runTest {
        // given: one to come, and one overdue since October that the card charges on November 20th
        accounts = listOf(bank, savings, pocket)
        val without = monthsAhead()
        rules = listOf(rent, saving.copy(toAccount = pocket.id, plannedUntil = saving.startDate))
        val overdue = transfer(bank, pocket, 40.0, "2026-10-25T10:00:00Z", settled = false)
        due = due + transfer(bank, pocket, 300.0, "2026-11-20T10:00:00Z", settled = false, rule = saving.id.value) +
            overdue.copy(metadata = overdue.metadata.copy(creditCard = bankCard.id))

        // then
        monthsAhead() shouldBe without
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
    fun `a side job planned comes in beside the pay entered by hand`() = runTest {
        // given 200 more planned each month from December
        val sideJob = planned(200.0, from = "2026-12-01T09:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: with January's bonus too
        val months = ahead.months.shouldNotBeNull()
        months.map { it.moneyIn } shouldBe listOf(2_200.0, 3_200.0) + List(58) { 2_200.0 }
        listOf(ahead.incomeRepeats, ahead.usualPay) shouldBe listOf(true, true)
        // and planned as big as the pay, it's the pay
        rules = listOf(rent, sideJob.copy(amount = PositiveDouble.unsafe(1_900.0)))
        dueSalaries = emptyList()
        monthsAhead().usualPay shouldBe false
    }

    @Test
    fun `a rent received every month, planned all along, comes in once and leaves this month's pay to come`() =
        runTest {
            // given pay entered by hand on the 27th; 600 of rent on the 3rd, the same planned payment's each
            // month, this one's too
            val rentIn = planned(600.0, from = "2026-08-03T09:00:00Z", due = "2026-12-03T09:00:00Z")
            val months = listOf("08", "09", "10")
            paid = listOf(income(bank, 5_000.0, "2026-07-03T10:00:00Z")) +
                months.map { income(bank, 2_000.0, "2026-$it-27T09:00:00Z") } +
                (months + "11").map { income(bank, 600.0, "2026-$it-03T09:00:00Z", rule = rentIn.id.value) }
            due = emptyList()
            rules = listOf(rentIn)
            wallet = null

            // when
            val ahead = monthsAhead()

            // then: of November, the 2,000 still to come on the 13,400 there are
            ahead.start shouldBe 15_400.0
            ahead.months.shouldNotBeNull().map { it.moneyIn }.distinct() shouldBe listOf(2_600.0)
        }

    @Test
    fun `pay planned every two weeks or four is the pay, whichever months have one more`() = runTest {
        // given Fridays from December 4th; January has the bonus of 1,000 too
        planned(1_000.0, from = "2026-12-04T09:00:00Z", every = 2, type = IntervalType.WEEK)
        val fortnightly = monthsAhead().months.shouldNotBeNull().map { it.moneyIn }
        planned(2_000.0, from = "2026-12-04T09:00:00Z", every = 4, type = IntervalType.WEEK)
        val fourWeekly = monthsAhead().months.shouldNotBeNull().map { it.moneyIn }

        // then: December 4th and 18th, January 1st, 15th and 29th; December 4th, January 1st and 29th
        fortnightly.take(3) shouldBe listOf(2_000.0, 3_000.0 + 1_000.0, 2_000.0)
        fourWeekly.take(3) shouldBe listOf(2_000.0, 4_000.0 + 1_000.0, 2_000.0)
    }

    @Test
    fun `a yearly income is never the pay, however big`() = runTest {
        // given 24,000 every June
        planned(24_000.0, from = "2027-06-01T09:00:00Z", type = IntervalType.YEAR)

        // when
        val months = monthsAhead().months.shouldNotBeNull()

        // then
        months.map { it.income }.distinct() shouldBe listOf(2_000.0)
        months.single { it.month == YearMonth.of(2027, 6) }.moneyIn shouldBe 26_000.0
    }

    @Test
    fun `a pay planned to start in March leaves the one entered by hand until then`() = runTest {
        // given
        planned(2_500.0, from = "2027-03-01T09:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: with January's bonus, and this month's rest as without it
        ahead.months.shouldNotBeNull().take(5).map { it.moneyIn } shouldBe
            listOf(2_000.0, 3_000.0, 2_000.0, 2_500.0, 2_500.0)
        ahead.start shouldBe 4_600.0
    }

    @Test
    fun `with two salaries planned, this month brings the one still to come, not the usual pay again`() = runTest {
        // given 1,200 on the 28th and 800 on the 1st, by hand until now; the first planned from this month on,
        // the other from December
        val first = planned(1_200.0, from = "2026-11-28T09:00:00Z")
        val second = salary.copy(
            id = PlannedPaymentRuleId(UUID(3L, 5L)),
            amount = PositiveDouble.unsafe(800.0),
            plannedUntil = Instant.parse("2026-12-01T09:00:00Z"),
        )
        rules = listOf(rent, first, second)
        dueSalaries = dueSalaries + income(bank, 800.0, "2026-12-01T09:00:00Z", settled = false, rule = second.id.value)
        paid = paid.filterNot { it is Income && it.time.isAfter(Instant.parse("2026-11-01T00:00:00Z")) } +
            income(bank, 800.0, "2026-11-01T09:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: 1,200 more by November's end, and 2,000 a month from December, January's bonus too
        ahead.start shouldBe 4_600.0 + 1_200.0
        ahead.months.shouldNotBeNull().map { it.moneyIn } shouldBe listOf(2_000.0, 3_000.0) + List(58) { 2_000.0 }
    }

    @Test
    fun `a pay whose plan has ended doesn't come in beside the one planned after it`() = runTest {
        // given a pay of 2,000 planned all along, its plan gone since November's, and 1,200 from December
        val ended = UUID(3L, 6L)
        paid = paid.map { if (it is Income) it.copy(metadata = it.metadata.copy(recurringRuleId = ended)) else it }
        planned(1_200.0, from = "2026-12-01T09:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: with January's bonus
        ahead.months.shouldNotBeNull().map { it.moneyIn } shouldBe listOf(1_200.0, 2_200.0) + List(58) { 1_200.0 }
        ahead.start shouldBe 4_600.0
        // and with nothing planned after it, the past's median month goes on
        rules = listOf(rent)
        dueSalaries = emptyList()
        val alone = monthsAhead()
        alone.months.shouldNotBeNull().first().moneyIn shouldBe 2_000.0
        alone.start shouldBe 4_600.0
    }

    @Test
    fun `a payment of a planned income turned into an expense brought nothing in`() = runTest {
        // given a side job of 200 a month, planned all along; September's changed to an expense since
        val sideJob = planned(200.0, from = "2026-08-03T09:00:00Z", due = "2026-12-03T09:00:00Z")
        val rule = sideJob.id.value
        paid = paid + listOf("08", "10").map { income(bank, 200.0, "2026-$it-03T09:00:00Z", rule = rule) } +
            expense(bank, 200.0, "2026-09-03T09:00:00Z", rule = rule)

        // when
        val past = monthsAhead().past

        // then
        past.map { it.income - it.repeating } shouldBe listOf(2_000.0, 2_000.0, 2_000.0)
    }

    @Test
    fun `the savings start from the balance, with what the rest of the month likely brings`() = runTest {
        // when
        val ahead = useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)

        // then: November's pay has come and its rent is paid; 400 more of everyday spending likely goes, what
        // past months still spent after the 15th, more than the 250 the usual month has left
        ahead.now shouldBe 5_000.0
        ahead.start shouldBe 4_600.0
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

    @Test
    fun `a card purchase counts at the month's close, before the card charges it and after`() = runTest {
        // given 1,000 in the bank and nothing else, 400 spent on the card yesterday, charged on the 20th
        onlyPaid(
            listOf(
                income(bank, 1_000.0, "2026-07-03T10:00:00Z"),
                expense(bank, 400.0, "2026-11-20T10:00:00Z").byCard("2026-11-14T18:00:00Z"),
            ),
        )

        // when: today, and the day after the card charges it
        val beforeCharged = close()
        today = LocalDateTime.of(2026, 11, 21, 12, 0)
        val afterCharged = close()

        // then
        listOf(beforeCharged, afterCharged) shouldBe listOf(600.0, 600.0)
    }

    @Test
    fun `a planned purchase paid with a card is spent once, before and after the card charges it`() = runTest {
        // given 250 planned for the 25th
        val planned = expense(bank, 250.0, "2026-11-25T10:00:00Z", settled = false, rule = oneOff)
        due = due + planned
        val unpaid = close()

        // when paid with the card today, charged on the 20th; then the day after, the balance 250 lower
        due = due - planned
        paid = paid + planned.copy(time = Instant.parse("2026-11-20T10:00:00Z"), settled = true)
            .byCard("2026-11-15T11:00:00Z")
        val beforeCharged = close()
        today = LocalDateTime.of(2026, 11, 21, 12, 0)
        wallet = 5_000.0 - 250.0
        val afterCharged = close()

        // then: each time 250 lower than without it, 4,600 on the 15th and 4,750 on the 21st, when past months
        // spent nothing more
        listOf(unpaid, beforeCharged, afterCharged) shouldBe listOf(4_350.0, 4_350.0, 4_500.0)
    }

    @Test
    fun `a planned purchase a card charges next month is spent in that month`() = runTest {
        // given 250 planned for the 25th, paid with the card today and charged on December 20th
        paid = paid + expense(bank, 250.0, "2026-12-20T10:00:00Z", rule = oneOff).byCard("2026-11-15T11:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: November closes as without it, and December pays it with the rent
        listOf(ahead.start, ahead.months.shouldNotBeNull().first().planned) shouldBe listOf(4_600.0, 750.0)
    }

    @Test
    fun `a card charge known ahead counts against what the card usually charges, once`() = runTest {
        // given each month 300 charged on the card and 200 spent otherwise; 100 spent otherwise so far
        today = LocalDateTime.of(2026, 11, 10, 12, 0)
        onlyPaid(usualSpending(card = 300.0, other = 200.0) + expense(bank, 100.0, "2026-11-05T10:00:00Z"))
        val without = close()

        // when the card is to charge 300 on the 20th, then 600
        val charge = expense(bank, 300.0, "2026-11-20T10:00:00Z").byCard("2026-11-08T10:00:00Z")
        paid = paid + charge
        val withUsual = close()
        paid = paid - charge + expense(bank, 600.0, "2026-11-20T10:00:00Z").byCard("2026-11-08T10:00:00Z")
        val withMore = close()

        // then: of the 3,400 now, 400 to go without it and with 300 charged; 600 charged and the other 100
        listOf(without, withUsual, withMore) shouldBe listOf(3_000.0, 3_000.0, 2_700.0)
    }

    @Test
    fun `a big card charge known ahead leaves the usual spending by other means to come`() = runTest {
        // given 500 spent each month, none on a card, 100 so far; 1,200 bought for the card to charge on the 20th
        today = LocalDateTime.of(2026, 11, 10, 12, 0)
        onlyPaid(
            usualSpending(card = 0.0, other = 500.0) +
                expense(bank, 100.0, "2026-11-05T10:00:00Z") +
                expense(bank, 1_200.0, "2026-11-20T10:00:00Z").byCard("2026-11-08T10:00:00Z"),
        )

        // then: of the 3,400 now, the 1,200 charged and the other 400 to come
        close() shouldBe 1_800.0
    }

    @Test
    fun `a card charge known for a month ahead is its spending when more than the usual`() = runTest {
        // given 500 charged on the card each month, and 1,200 bought for it to charge on December 20th
        onlyPaid(usualSpending(card = 500.0, other = 0.0))
        val big = expense(bank, 1_200.0, "2026-12-20T10:00:00Z").byCard("2026-11-14T18:00:00Z")
        paid = paid + big
        val withBig = monthsAhead().months.shouldNotBeNull().first().everyday

        // when it's 200 instead
        paid = paid - big + expense(bank, 200.0, "2026-12-20T10:00:00Z").byCard("2026-11-14T18:00:00Z")
        val withSmall = monthsAhead().months.shouldNotBeNull().first().everyday

        // then: December spends the 1,200, else the usual 500
        listOf(withBig, withSmall) shouldBe listOf(1_200.0, 500.0)
    }

    @Test
    fun `a transfer paid with a card to an account in the balance changes nothing at the month's close`() = runTest {
        // given 1,000 in the bank, the pocket account in the balance too
        accounts = listOf(bank, pocket)
        onlyPaid(listOf(income(bank, 1_000.0, "2026-07-03T10:00:00Z")))
        val without = close()

        // when 300 moved to the pocket yesterday with the card, charged on the 20th; then the day after
        paid = paid + transfer(bank, pocket, 300.0, "2026-11-20T10:00:00Z").byCard("2026-11-14T18:00:00Z")
        val beforeCharged = close()
        today = LocalDateTime.of(2026, 11, 21, 12, 0)
        val afterCharged = close()

        // then
        listOf(without, beforeCharged, afterCharged) shouldBe listOf(1_000.0, 1_000.0, 1_000.0)
    }

    @Test
    fun `money in dated ahead comes in once, the usual pay not again`() = runTest {
        // given 300 back on the 25th, and December's pay entered ahead of its day
        paid = paid + income(bank, 300.0, "2026-11-25T10:00:00Z") + income(bank, 2_000.0, "2026-12-01T09:00:00Z")

        // when
        val ahead = monthsAhead()

        // then: November closes 300 higher than 4,600, and December's pay comes in once
        listOf(ahead.start, ahead.months.shouldNotBeNull().first().moneyIn) shouldBe listOf(4_900.0, 2_000.0)
    }

    @Test
    fun `after an expensive start, the month still spends what past months spent from the same day on`() = runTest {
        // given 10 spent every day of August to October, after 5,000 put in the bank in July; today the 2nd,
        // 10 spent yesterday
        today = LocalDateTime.of(2026, 11, 2, 12, 0)
        val days = generateSequence(LocalDate.of(2026, 8, 1)) { it.plusDays(1) }.takeWhile { it.monthValue <= 10 }
        onlyPaid(
            listOf(income(bank, 5_000.0, "2026-07-03T10:00:00Z")) +
                days.map { expense(bank, 10.0, "${it}T10:00:00Z") } +
                expense(bank, 10.0, "2026-11-01T10:00:00Z"),
        )
        val before = close()

        // when 300 is spent today
        paid = paid + expense(bank, 300.0, "2026-11-02T10:00:00Z")
        val after = close()

        // then: the usual 300 still to come before it; after it, the 290 past months still spent after the 2nd
        listOf(before, after) shouldBe listOf(3_770.0, 3_480.0)
    }

    @Test
    fun `a planned pay paid ahead of its day comes in once`() = runTest {
        // given the pay planned from December, December's entered as paid ahead of its day
        rules = listOf(rent, salary)
        dueSalaries = salaryPlanned.map { it.copy(settled = true) }
        paid = paid + dueSalaries

        // when
        val months = monthsAhead().months.shouldNotBeNull()

        // then: December's pay, and January's as planned with the bonus
        listOf(months[0].moneyIn, months[1].moneyIn) shouldBe listOf(2_000.0, 3_000.0)
    }

    @Test
    fun `the months say whether anything paid is dated ahead, and each month ahead what's known of it`() = runTest {
        // given nothing dated ahead
        val without = monthsAhead()

        // when 1,200 is bought on the card for it to charge on December 20th
        paid = paid + expense(bank, 1_200.0, "2026-12-20T10:00:00Z").byCard("2026-11-14T18:00:00Z")
        val charged = monthsAhead()

        // then
        listOf(without.datedAhead, charged.datedAhead) shouldBe listOf(false, true)
        charged.months.shouldNotBeNull().first().known shouldBe
            KnownMonth(cash = -1_200.0, income = 0.0, everyday = 1_200.0, card = 1_200.0)
    }

    // An income of [amount] planned [every] so many of [type] [from] a day on, beside the rent, its first
    // payment not paid yet [due] on a day.
    private fun planned(
        amount: Double,
        from: String,
        due: String = from,
        every: Int = 1,
        type: IntervalType = IntervalType.MONTH,
    ): PlannedPaymentRule = salary.copy(
        amount = PositiveDouble.unsafe(amount),
        startDate = Instant.parse(from),
        interval = PlannedPaymentInterval(PositiveInt.unsafe(every), type),
        plannedUntil = Instant.parse(due),
    ).also {
        rules = listOf(rent, it)
        dueSalaries = listOf(income(bank, amount, due, settled = false, rule = it.id.value))
    }

    private suspend fun monthsAhead(): MonthsAhead =
        useCase.monthsAhead(startDayOfMonth = 1, baseCurrency = AssetCode.EUR)

    // The savings at the month's close, as of [today]: what the months ahead start from.
    private suspend fun close(): Double = monthsAhead().start

    // Only [transactions] paid, nothing planned, and the balance what they add up to.
    private fun onlyPaid(transactions: List<Transaction>) {
        paid = transactions
        due = emptyList()
        rules = emptyList()
        wallet = null
    }

    // 5,000 put in the bank in July; then August to October, each month [card] charged on the card on
    // the 20th, bought on the 12th, and [other] spent otherwise on the 5th.
    private fun usualSpending(card: Double, other: Double): List<Transaction> =
        listOf(income(bank, 5_000.0, "2026-07-03T10:00:00Z")) + listOf("08", "09", "10").flatMap { month ->
            val charged = if (card > 0) expense(bank, card, "2026-$month-20T10:00:00Z") else null
            val spent = if (other > 0) expense(bank, other, "2026-$month-05T10:00:00Z") else null
            listOfNotNull(charged?.byCard("2026-$month-12T10:00:00Z"), spent)
        }

    // Paid with the bank's card, bought at [bought]: its time is when the card charges it.
    private fun Transaction.byCard(bought: String): Transaction =
        copy(metadata = metadata.copy(purchaseDateTime = Instant.parse(bought), creditCard = bankCard.id))

    // What the paid transactions dated from [from] to [to] moved each account by, as the database counts
    // them: one into an account from when it was made, though a card charges it later.
    private fun changes(from: Instant, to: Instant): List<BalanceChange> = paid
        .flatMap { paid ->
            val made = paid.metadata.purchaseDateTime ?: paid.time
            listOfNotNull(paid.getFromAccount() to paid.time, paid.getToAccount()?.let { it to made })
                .map { (account, at) ->
                    BalanceChange(account.value, at, AccountValueFunctions.balance(paid, account.value).toDouble())
                }
        }
        .filter { it.time in from..to }

    // The balance now: what the paid transactions of the accounts in the balance add up to by [today].
    private fun walletNow(): Double {
        val inBalance = accounts.filter { it.includeInBalance }.map { it.id.value }
        return changes(Instant.EPOCH, today.toInstant(ZoneOffset.UTC)).filter { it.accountId in inBalance }
            .sumOf { it.amount }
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

    private fun transfer(
        from: Account,
        to: Account,
        amount: Double,
        time: String,
        settled: Boolean = true,
        rule: UUID? = null,
    ): Transaction = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = settled,
        metadata = metadata(rule),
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
