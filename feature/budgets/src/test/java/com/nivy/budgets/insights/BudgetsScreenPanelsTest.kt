package com.nivy.budgets.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.SampleToday
import com.nivy.budgets.buckets.CarryLines
import com.nivy.budgets.buckets.PaceNote
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.range.PartTime
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/**
 * The panels the Budgets tab lends Insights' answers, asked for on November 15th, 2026: which are ready,
 * and over which months, worked out by the tab's own use cases over a few months' transactions, tracked
 * since September 3rd, with a salary of 2,000 a month and 400 of it set aside.
 */
class BudgetsScreenPanelsTest {
    // Each month 500 of bills and 300 invested: 800 of spending money.
    private val transactions = mutableListOf(
        // September: 100 left.
        bill("2026-09-03", 500.0),
        invested("2026-09-05", 300.0),
        expense("2026-09-10", 700.0),
        // October: 100 over.
        bill("2026-10-03", 500.0),
        invested("2026-10-05", 300.0),
        expense("2026-10-20", 900.0),
        // November, to its 15th: 549.50 left.
        bill("2026-11-03", 500.0),
        invested("2026-11-05", 300.0),
        expense("2026-11-05", 130.30),
        expense("2026-11-09", 120.20),
    )

    private var salary = 2_000.0
    private var salaryFromIncome = false
    private var carrySince: YearMonth? = null

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers { between(firstArg(), secondArg()) }
        coEvery { findFirstPaidTime() } answers { transactions.minOfOrNull { it.time } }
        coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
        coEvery { findAllTransfersMadeBetween(any(), any()) } answers {
            between(firstArg(), secondArg()).filterIsInstance<Transfer>()
        }
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            between(firstArg(), secondArg()).filterIsInstance<Income>()
        }
    }
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { salaryFromIncome() } answers { salaryFromIncome }
        coEvery { setAsideShare() } returns null
        coEvery { carrySince() } answers { carrySince }
        coEvery { settings() } returns
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 400.0)
    }
    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() },
            timeConverter = TestTimeConverter(),
        ),
    )
    private val monthSplitUseCase = MonthSplitUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        exchangeUseCase = mockk<ExchangeUseCase>(),
        appPreferences = appPreferences,
        timeProvider = SampleToday,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val budgetRangeUseCase = BudgetRangeUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplitUseCase,
        exchangeUseCase = mockk<ExchangeUseCase>(),
        timeProvider = SampleToday,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val panels = BudgetsScreenPanels(
        budgetRangeUseCase = budgetRangeUseCase,
        monthSplitUseCase = monthSplitUseCase,
        carriedOverUseCase = CarriedOverUseCase(
            transactionRepository = transactionRepository,
            monthSplitUseCase = monthSplitUseCase,
            appPreferences = appPreferences,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        transactionRepository = transactionRepository,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns Accounts },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        appPreferences = appPreferences,
        timeProvider = SampleToday,
        timeConverter = TestTimeConverter(),
    )

    @Test
    fun `it lends this month's spending money, the salary's bars and the buckets held, each filled by Nivy`() {
        panels.panels.map { it.kind } shouldBe
            listOf(PanelKind.SpendingLeft, PanelKind.SalaryBars, PanelKind.BucketsHeld)
        panels.panels.forEach { it.kind.filledBy shouldBe PanelFiller.Nivy }
    }

    @Test
    fun `with a salary and some months tracked, all three are ready with the tab's own figures`() = runTest {
        // when: the months since September 1st
        val ready = panels.ready(asked("2026-09-01", "2026-11-15"))
        val left = ready.spendingLeft().shouldNotBeNull()
        val went = ready.salaryBars().shouldNotBeNull().went
        val held = ready.bucketsHeld().shouldNotBeNull()

        // then: 250.50 spent of November's 800
        ready.map { it.kind } shouldBe panels.panels.map { it.kind }
        left.left shouldBe (549.50 plusOrMinus HalfACent)
        left.free shouldBe (800.0 plusOrMinus HalfACent)
        left.byDay.firstDay shouldBe LocalDate.of(2026, 11, 1)
        left.byDay.elapsed shouldBe 15
        // 149.50 more than the 400 an even pace has left by now
        left.pace.shouldBeInstanceOf<PaceNote.Ahead>().amount shouldBe (149.50 plusOrMinus HalfACent)
        went.salary shouldBe (6_000.0 plusOrMinus HalfACent)
        went.bars.map { it.stack.take(3) } shouldBe List(3) { listOf(500.0, 300.0, 400.0) }
        went.bars.map { it.stack.last() } shouldRead listOf(700.0, 900.0, 250.50)
        went.notSpent.amount shouldBe (549.50 plusOrMinus HalfACent)
        // 900 invested, 1,200 set aside, and 100 left, 100 over and 549.50 left
        held.since shouldBe YearMonth.of(2026, 9)
        held.soFar.total shouldBe (2_649.50 plusOrMinus HalfACent)
        // The three months read once for both, and the month's split on its own.
        coVerify(exactly = 1) { transactionRepository.findAllBetween(start("2026-09-01"), end("2026-11-30")) }
        coVerify(exactly = 1) { transactionRepository.findAllBetween(start("2026-11-01"), end("2026-11-30")) }
        coVerify(exactly = 2) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `the spending money left is what the month's split has, as the payload says it`() = runTest {
        // given
        val month = ClosedTimeRange(start("2026-11-01"), end("2026-11-30"))
        val split = monthSplitUseCase.split(
            range = month,
            paid = between(month.from, month.to),
            accounts = Accounts,
            categories = emptyList(),
            baseCurrency = "EUR",
        )

        // then: whatever the months asked
        listOf(asked("2026-10-01", "2026-10-31"), asked("2025-01-01", "2026-11-15")).forEach { asked ->
            panels.ready(asked).spendingLeft().shouldNotBeNull().left shouldBe split.left
        }
    }

    @Test
    fun `while earlier months carry over, what they left or went over goes with the spending money left`() = runTest {
        // given: carried over since October, 100 over
        carrySince = October

        // when
        val afterOver = panels.ready(asked("2026-09-01", "2026-11-15")).spendingLeft().shouldNotBeNull()

        // then: 449.50 in all, of November's own 549.50, which its chart and its pace keep to
        afterOver.carry shouldRead CarryLines(carried = -100.0, inAll = 449.50, first = October, last = October)
        afterOver.left shouldBe (549.50 plusOrMinus HalfACent)
        afterOver.pace.shouldBeInstanceOf<PaceNote.Ahead>().amount shouldBe (149.50 plusOrMinus HalfACent)

        // given: since September, whose 100 left makes up for October
        carrySince = YearMonth.of(2026, 9)

        // then
        val evened = panels.ready(asked("2026-09-01", "2026-11-15")).spendingLeft().shouldNotBeNull()
        evened.carry shouldRead
            CarryLines(carried = 0.0, inAll = 549.50, first = YearMonth.of(2026, 9), last = October)

        // given: carried over from this month on, with no month before it yet
        carrySince = November

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).spendingLeft().shouldNotBeNull().carry.shouldBeNull()
    }

    @Test
    fun `without a salary, nothing is ready, and nothing is read for it`() = runTest {
        // given
        salary = 0.0

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).shouldBeEmpty()
        coVerify(exactly = 0) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `with nothing tracked yet, a salary set is all left, and one from the income has nothing to show`() = runTest {
        // given
        transactions.clear()

        // then: 1,600 of spending money, with no month to count what the buckets built up from
        val ready = panels.ready(asked("2026-09-01", "2026-11-15"))
        ready.map { it.kind } shouldBe listOf(PanelKind.SpendingLeft)
        ready.spendingLeft().shouldNotBeNull().left shouldBe (1_600.0 plusOrMinus HalfACent)

        // given
        salaryFromIncome = true

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).shouldBeEmpty()
    }

    @Test
    fun `with the salary from the income, this month's is missing until it comes in, the months are there`() = runTest {
        // given: 2,000 in September and in October
        salary = 0.0
        salaryFromIncome = true
        transactions += listOf(income("2026-09-04", 2_000.0), income("2026-10-04", 2_000.0))

        // when
        val ready = panels.ready(asked("2026-09-01", "2026-11-15"))

        // then
        ready.map { it.kind } shouldBe listOf(PanelKind.SalaryBars, PanelKind.BucketsHeld)
        ready.salaryBars().shouldNotBeNull().went.bars.map { it.salary } shouldBe listOf(2_000.0, 2_000.0, 0.0)

        // given: November's comes in
        transactions += income("2026-11-04", 2_000.0)

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).map { it.kind } shouldBe panels.panels.map { it.kind }
    }

    @Test
    fun `while no income came in in any of the months, nothing is ready`() = runTest {
        // given
        salary = 0.0
        salaryFromIncome = true

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).shouldBeEmpty()
    }

    @Test
    fun `with the other buckets taking all of the salary, there's no spending money to show the left of`() = runTest {
        // given: 1,200 of bills, investments and set aside a month
        salary = 1_200.0

        // then
        panels.ready(asked("2026-09-01", "2026-11-15")).map { it.kind } shouldBe
            listOf(PanelKind.SalaryBars, PanelKind.BucketsHeld)
    }

    @Test
    fun `the months go to this one, the last three at least, each whole`() {
        // Asked in the running month, or for one that's over.
        salaryMonths(asked("2026-11-01", "2026-11-15"), November, Tracked) shouldBe months("2026-09", "2026-11")
        salaryMonths(asked("2026-10-01", "2026-10-31"), November, Tracked) shouldBe months("2026-09", "2026-11")
        // One over longer ago, or the last 13, from any day of the first.
        salaryMonths(asked("2026-05-10", "2026-05-31"), November, Tracked) shouldBe months("2026-05", "2026-11")
        salaryMonths(asked("2025-11-01", "2026-11-15"), November, Tracked) shouldBe months("2025-11", "2026-11")
        salaryMonths(asked("2025-11-30", "2026-11-15"), November, Tracked) shouldBe months("2025-11", "2026-11")
    }

    @Test
    fun `no month before the first transaction's is one of them, nor any while there's none`() {
        // Tracked since August, since November, and not yet.
        val year = asked("2025-11-16", "2026-11-15")
        salaryMonths(year, November, firstRecorded = YearMonth.of(2026, 8)) shouldBe months("2026-08", "2026-11")
        salaryMonths(asked("2026-11-01", "2026-11-15"), November, firstRecorded = November) shouldBe
            months("2026-11", "2026-11")
        salaryMonths(year, November, firstRecorded = null).shouldBeNull()
        // Paid on a day still to come, as a card's purchase is.
        salaryMonths(year, November, firstRecorded = YearMonth.of(2026, 12)).shouldBeNull()
    }

    @Test
    fun `with months starting on the 25th, the first is the one its day is in`() {
        // November 15th is in October's, to November 24th.
        salaryMonths(asked("2026-07-30", "2026-11-15", startDayOfMonth = 25), October, Tracked) shouldBe
            months("2026-07", "2026-10")
        salaryMonths(asked("2026-07-24", "2026-11-15", startDayOfMonth = 25), October, Tracked) shouldBe
            months("2026-06", "2026-10")
    }

    @Test
    fun `asked about one past month, the bars are the last three months'`() = runTest {
        // when
        val ready = panels.ready(asked("2026-10-01", "2026-10-31"))

        // then
        ready.salaryBars().shouldNotBeNull().times.parts shouldBe listOf(
            PartTime(YearMonth.of(2026, 9)),
            PartTime(YearMonth.of(2026, 10)),
            PartTime(November, BarLook.NotFinishedYet, running = true),
        )
        ready.bucketsHeld().shouldNotBeNull().since shouldBe YearMonth.of(2026, 9)
    }

    @Test
    fun `asked about 13 months, there's a bar for each, none of them cut`() = runTest {
        // given: tracked since 2025
        transactions += expense("2025-02-10", 40.0)

        // when: from the middle of last November
        val times = panels.ready(asked("2025-11-16", "2026-11-15")).salaryBars().shouldNotBeNull().times

        // then
        times.years shouldBe false
        times.parts.map { it.month } shouldBe
            listOf(YearMonth.of(2025, 11), YearMonth.of(2025, 12)) + (1..11).map { YearMonth.of(2026, it) }
        times.parts.map { it.look } shouldBe List(12) { BarLook.Whole } + BarLook.NotFinishedYet
        coVerify(exactly = 1) { transactionRepository.findAllBetween(start("2025-11-01"), end("2026-11-30")) }
    }

    @Test
    fun `asked about longer than was tracked, the bars start at the first month tracked`() = runTest {
        // when: the last 12 months
        val ready = panels.ready(asked("2025-11-16", "2026-11-15"))

        // then: tracked since September 3rd, all of September is there
        ready.salaryBars().shouldNotBeNull().times.parts.map { it.month } shouldBe
            listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), November)
        ready.salaryBars().shouldNotBeNull().times.parts.first().look shouldBe BarLook.Whole
    }

    @Test
    fun `asked about all time, the bars and the buckets held are the tab's own over it`() = runTest {
        // given
        val tab = budgetRangeUseCase.range(
            period = TimePeriod.allTime(SampleToday),
            startDayOfMonth = 1,
            accounts = Accounts,
            categories = emptyList(),
            budgets = emptyList(),
            baseCurrency = "EUR",
        )

        // when: from the first transaction's day, as Insights asks about all time
        val ready = panels.ready(asked("2026-09-03", "2026-11-15"))

        // then
        ready.salaryBars() shouldBe salaryBarsShown(tab, "EUR", startDayOfMonth = 1, salaryFromIncome = false)
        ready.bucketsHeld() shouldBe bucketsHeldShown(tab, "EUR", startDayOfMonth = 1)
    }

    @Test
    fun `in the first month tracked, there's its bar alone`() = runTest {
        // given
        transactions.removeAll { it.time < start("2026-11-01") }

        // when
        val ready = panels.ready(asked("2026-11-01", "2026-11-15"))

        // then: 300 invested, 400 set aside and 549.50 left
        ready.map { it.kind } shouldBe panels.panels.map { it.kind }
        ready.salaryBars().shouldNotBeNull().times.parts shouldBe
            listOf(PartTime(November, BarLook.NotFinishedYet, running = true))
        ready.bucketsHeld().shouldNotBeNull().soFar.total shouldBe (1_249.50 plusOrMinus HalfACent)
    }

    @Test
    fun `with months starting on the 25th, each is from its 25th to the 24th, named by the month it starts in`() =
        runTest {
            // when: from August 30th, in August's month
            val ready = panels.ready(asked("2026-08-30", "2026-11-15", startDayOfMonth = 25))
            val bars = ready.salaryBars().shouldNotBeNull()
            val left = ready.spendingLeft().shouldNotBeNull()

            // then: September 3rd is in August's month, and today in October's
            bars.times.parts.map { it.month } shouldBe
                listOf(YearMonth.of(2026, 8), YearMonth.of(2026, 9), YearMonth.of(2026, 10))
            bars.times.parts.last().running shouldBe true
            bars.went.bars.map { it.stack.last() } shouldRead listOf(700.0, 900.0, 250.50)
            ready.bucketsHeld().shouldNotBeNull().since shouldBe YearMonth.of(2026, 8)
            // to the last instant before the 25th
            coVerify(exactly = 1) {
                transactionRepository.findAllBetween(start("2026-08-25"), start("2026-11-25").minusNanos(1))
            }
            // October 25th to November 24th, its 22nd day today
            left.byDay.firstDay shouldBe LocalDate.of(2026, 10, 25)
            left.byDay.days shouldBe 31
            left.byDay.elapsed shouldBe 22
            left.byDay.lastSoFar shouldBe LocalDate.of(2026, 11, 15)
            left.left shouldBe (549.50 plusOrMinus HalfACent)
        }

    @Test
    fun `past three years of months, a bar is a year`() = runTest {
        // given: tracked since April 2022
        transactions += expense("2022-04-10", 40.0)

        // when: since the start of 2020
        val ready = panels.ready(asked("2020-01-01", "2026-11-15"))

        // then
        val bars = ready.salaryBars().shouldNotBeNull()
        bars.times.years shouldBe true
        bars.times.parts.map { it.month } shouldBe (2022..2026).map { YearMonth.of(it, 1) }
        bars.went.bars.first().salary shouldBe (18_000.0 plusOrMinus HalfACent)
        ready.bucketsHeld().shouldNotBeNull().since shouldBe YearMonth.of(2022, 4)
    }

    @Test
    fun `what an answer keeps of each panel draws`() = runTest {
        // when
        val ready = panels.ready(asked("2026-09-01", "2026-11-15"))

        // then
        ready.size shouldBe 3
        ready.forEach { panel ->
            val kept = panel.data(PanelInput()).shouldNotBeNull()
            panels.panels.first { it.kind == panel.kind }.drawing(kept).shouldNotBeNull()
        }
    }

    private fun between(from: Instant, to: Instant): List<Transaction> = transactions.filter { it.time in from..to }

    // Each amount as it's written, to the cent.
    private infix fun List<Double>.shouldRead(expected: List<Double>) {
        size shouldBe expected.size
        zip(expected).forEach { (amount, written) -> amount shouldBe (written plusOrMinus HalfACent) }
    }

    private infix fun CarryLines?.shouldRead(expected: CarryLines) {
        val lines = shouldNotBeNull()
        listOf(lines.carried, lines.inAll) shouldRead listOf(expected.carried, expected.inAll)
        listOf(lines.first, lines.last) shouldBe listOf(expected.first, expected.last)
    }

    private suspend fun List<ReadyPanel>.spendingLeft(): SpendingLeftShown? =
        shown(PanelKind.SpendingLeft, SpendingLeftShown.serializer())

    private suspend fun List<ReadyPanel>.salaryBars(): SalaryBarsShown? =
        shown(PanelKind.SalaryBars, SalaryBarsShown.serializer())

    private suspend fun List<ReadyPanel>.bucketsHeld(): BucketsHeldShown? =
        shown(PanelKind.BucketsHeld, BucketsHeldShown.serializer())

    // What the answer keeps of the ready panel of a [kind], read back; null when it isn't ready.
    private suspend fun <T> List<ReadyPanel>.shown(kind: PanelKind, serializer: KSerializer<T>): T? =
        firstOrNull { it.kind == kind }?.data(PanelInput())?.let { Json.decodeFromJsonElement(serializer, it) }

    private companion object {
        const val HalfACent = 0.005

        val October: YearMonth = YearMonth.of(2026, 10)
        val November: YearMonth = YearMonth.of(2026, 11)

        // Long before any of the months asked.
        val Tracked: YearMonth = YearMonth.of(2024, 1)

        val Bank = account("Bank", AccountType.BANK)
        val Broker = account("Broker", AccountType.INVESTMENT)
        val Accounts = listOf(Bank, Broker)

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun asked(first: String, last: String, startDayOfMonth: Int = 1) = PanelsAsked(
            days = LocalDate.parse(first)..LocalDate.parse(last),
            startDayOfMonth = startDayOfMonth,
            currency = "EUR",
        )

        fun months(first: String, last: String) = YearMonth.parse(first)..YearMonth.parse(last)

        fun start(date: String): Instant = LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC)

        fun end(date: String): Instant = LocalDate.parse(date).atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC)

        // Nine in the morning of this day.
        fun String.at(): Instant = LocalDate.parse(this).atTime(9, 0).toInstant(ZoneOffset.UTC)

        fun euros(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)

        fun expense(date: String, amount: Double) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Groceries"),
            description = null,
            category = null,
            time = date.at(),
            settled = true,
            metadata = Metadata,
            value = euros(amount),
            account = Bank.id,
        )

        // A planned payment's, as the rent.
        fun bill(date: String, amount: Double) =
            expense(date, amount).copy(metadata = Metadata.copy(recurringRuleId = UUID.randomUUID()))

        fun invested(date: String, amount: Double) = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = date.at(),
            settled = true,
            metadata = Metadata,
            fromAccount = Bank.id,
            fromValue = euros(amount),
            toAccount = Broker.id,
            toValue = euros(amount),
        )

        fun income(date: String, amount: Double) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Salary"),
            description = null,
            category = null,
            time = date.at(),
            settled = true,
            metadata = Metadata,
            value = euros(amount),
            account = Bank.id,
        )

        fun account(name: String, type: AccountType) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = type,
            archived = false,
            orderNum = 0.0,
        )
    }
}
