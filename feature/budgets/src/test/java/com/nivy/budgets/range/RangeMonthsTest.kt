package com.nivy.budgets.range

import androidx.compose.foundation.layout.Column
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.SampleToday
import com.nivy.budgets.page.Card
import com.nivy.budgets.page.dates
import com.nivy.budgets.page.foodBudget
import com.nivy.budgets.page.repositoryOf
import com.nivy.budgets.page.spent
import com.nivy.budgets.page.startOf
import com.nivy.data.model.Budget
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * What a range's months count, split by the tab's own use cases and seen on November 15th, 2026: none
 * before the first recorded one, and one that waits for its income as its own page tells it, with
 * nothing left of it and nothing over.
 */
class RangeMonthsTest : PageTapTest() {
    private var transactions = listOf<Transaction>()
    private var salary = 2_000.0
    private var fromIncome = false
    private var setAside = 400.0

    private val repository = repositoryOf { transactions }.apply {
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filterIsInstance<Income>().filter { it.time in from..to }
        }
    }
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { salaryFromIncome() } answers { fromIncome }
        coEvery { setAsideShare() } returns null
        coEvery { settings() } answers { AppSettings(Theme.AUTO, baseCurrency = "EUR", bufferAmount = setAside) }
    }
    private val exchangeUseCase = mockk<ExchangeUseCase>()
    private val useCase = BudgetRangeUseCase(
        transactionRepository = repository,
        monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = repository,
            countedDueUseCase = mockk<CountedDueUseCase> { coEvery { due(any(), any()) } returns emptyList() },
            exchangeUseCase = exchangeUseCase,
            appPreferences = appPreferences,
            timeProvider = SampleToday,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = exchangeUseCase,
        timeProvider = SampleToday,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the months before the first recorded one aren't in a range that starts before them`() = runTest {
        // given: 700 of October's 1,600 of spending money kept, and 1,500 of November's left
        transactions = listOf(spent("2026-10-02", 900.0), spent("2026-11-03", 100.0))

        listOf(last(12), dates("2026-01-01", "2026-11-30"), dates("2026-10-01", "2026-11-30")).forEach { period ->
            // when
            val range = range(period, listOf(foodBudget(amount = 1_000.0)))

            // then
            range.parts.map { YearMonth.from(it.first) } shouldBe listOf(October, November)
            range.parts.first().whole shouldBe true
            kept(range) shouldBe Kept(amount = 700.0, of = 1_600.0, parts = 1, within = 1)
            soFar(range).shouldNotBeNull().run { listOf(setAside, notSpent) } shouldBe listOf(800.0, 2_200.0)
            rangeTiles(range).toSpendAMonth shouldBe 1_600.0
            budgetFigures(range).single().run { kept to whole } shouldBe (1 to 1)
        }
    }

    @Test
    fun `all time has what the last 12 months have, for who started last month`() = runTest {
        // given: started on October 2nd, in September's month from the 25th
        transactions = listOf(spent("2026-10-02", 900.0), spent("2026-11-03", 100.0))
        val budgets = listOf(foodBudget(amount = 1_000.0))

        listOf(1, 25).forEach { startDay ->
            // when
            val allTime = range(TimePeriod.allTime(SampleToday), budgets, startDay)

            // then: what's left of the first month, and its budget kept
            kept(allTime) shouldBe Kept(amount = 700.0, of = 1_600.0, parts = 1, within = 1)
            soFar(allTime).shouldNotBeNull().run { listOf(setAside, notSpent) } shouldBe listOf(800.0, 2_200.0)
            budgetFigures(allTime).single().run { kept to whole } shouldBe (1 to 1)
            allTime shouldBe range(last(12), budgets, startDay)
        }
    }

    @Test
    fun `with the salary from the income, no month before the first recorded one is over`() = runTest {
        // given
        fromIncome = true
        transactions = listOf(received("2026-10-02", 2_000.0), received("2026-11-02", 2_000.0))

        // then
        wentOver(range(last(12))) shouldBe emptyList()
    }

    @Test
    fun `the first recorded month starts on the day months start on, and a range that starts in it keeps its own`() =
        runTest {
            // given: October 2nd is in September's month, from the 25th
            transactions = listOf(spent("2026-10-02", 900.0))

            // then
            range(last(12), startDayOfMonth = 25).parts.first().first shouldBe LocalDate.of(2026, 9, 25)
            range(dates("2026-10-01", "2026-11-30"), startDayOfMonth = 25).parts.first().first shouldBe
                LocalDate.of(2026, 10, 1)
        }

    @Test
    fun `a range that ends before the first recorded month has its own months`() = runTest {
        transactions = listOf(spent("2026-10-02", 900.0))

        range(dates("2026-01-01", "2026-03-31")).parts.size shouldBe 3
    }

    @Test
    fun `a month that waits for its income takes nothing off what the finished ones kept`() = runTest {
        // given: 600 and 400 kept, and November's bills, set aside and spending with nothing in yet
        beforePayday()

        // when
        val range = range(SinceSeptember)
        val soFar = soFar(range).shouldNotBeNull()

        // then
        soFar.awaitsIncome shouldBe true
        soFar.leftNow.shouldBeNull()
        soFar.carried shouldBe (1_000.0 plusOrMinus Tiny)
        soFar.notSpent shouldBe soFar.carried
        soFar.bars.last().shouldNotBeNull().notSpent shouldBe (1_000.0 plusOrMinus Tiny)
        soFar.setAside shouldBe 600.0
        notSpent(range).run { amount to notOver } shouldBe (soFar.carried to null)
        // Its bar has what it spent, none of it over.
        range.parts.last().run { spent to left } shouldBe (200.1 to 0.0)
        spendingSeries(range.parts.map { it.free }, range.parts.map { it.spent }) shouldBe listOf(SpendingSeries.Spent)
    }

    @Test
    fun `the salary's rows and the tiles are of the months with one, so that the rows add up to it`() = runTest {
        // given
        beforePayday()

        // when
        val range = range(SinceSeptember)
        val went = salaryWent(range, salaryFromIncome = true)

        // then: September's and October's, with November's bar drawn
        went.bars.last().stack shouldBe listOf(500.0, 0.0, 200.0, 200.1)
        went.salary shouldBe 4_000.0
        went.buckets.map { it.amount } shouldBe listOf(1_000.0, 0.0, 400.0, 1_600.0)
        went.buckets.sumOf { it.amount } + went.notSpent.amount shouldBe (went.salary plusOrMinus Tiny)
        // Each share what its amount is of the 4,000.
        went.buckets.map { it.tenths } shouldBe listOf(250, 0, 100, 400)
        went.notSpent.tenths shouldBe 250
        went.buckets.map { it.aMonth } shouldBe listOf(500.0, 0.0, 200.0, 800.0)
        rangeTiles(range).run { listOf(spentAMonth, toSpendAMonth, billsAMonth, putAway) } shouldBe
            listOf(800.0, 1_300.0, 500.0, 400.0)
        rangeTiles(range).run { listOf(billsTenths, putAwayTenths) } shouldBe listOf(250, 100)
    }

    @Test
    fun `before any income came in, the rows and the tiles have what went out, of no salary`() = runTest {
        // given
        beforePayday()

        // when: November alone, by its dates
        val range = range(dates("2026-11-01", "2026-11-30"))
        val went = salaryWent(range, salaryFromIncome = true)

        // then
        went.buckets.map { it.amount } shouldBe listOf(500.0, 0.0, 200.0, 200.1)
        went.buckets.map { it.tenths } shouldBe listOf(null, null, null, null)
        went.notSpent shouldBe SalaryLeft(amount = 0.0, notOver = null, tenths = null, awaitsIncome = true)
        rangeTiles(range).run { listOf(toSpendAMonth, billsAMonth, putAway) } shouldBe listOf(null, 500.0, 200.0)
    }

    @Test
    fun `a range says that nothing has come in this month yet, not that it's over`() {
        // given
        beforePayday()

        // when
        read(SinceSeptember)

        // then: in Buckets so far, and in Where the salary went
        words shouldContain "Not spent, carried\nNothing has come in this month yet"
        words shouldContain "Nothing has come in this month yet"
        words.filter { "over" in it } shouldBe listOf("What a month doesn't spend carries over", TakesFromIt)
        words shouldNotContain "Over"

        // when: once it's in
        transactions += received("2026-11-14", 2_000.0)
        read(SinceSeptember)

        // then
        words shouldContain "Not spent, carried\n1,099.90 EUR of it is this month's".unbrokenAmount()
        words shouldContain "1,099.90 EUR of it is this month's".unbrokenAmount()
        words.none { "Nothing has come in" in it } shouldBe true
    }

    @Test
    fun `a range within a month that waits for its income says so in place of what there was to spend`() {
        // given
        beforePayday()

        listOf(dates("2026-11-08", "2026-11-30"), dates("2026-11-01", "2026-11-10")).forEach { period ->
            // when
            read(period)

            // then
            words shouldContain "0.00 EUR left".unbrokenAmount()
            words shouldContain "Nothing has come in this month yet"
        }
    }

    @Test
    fun `a range that leaves out the day its month's income came in doesn't wait for it`() = runTest {
        // given
        beforePayday()
        transactions += received("2026-11-03", 2_000.0)

        // then
        range(dates("2026-11-04", "2026-11-30")).parts.single().awaitsIncome shouldBe false
    }

    @Test
    fun `a month still to come waits for its income too`() = runTest {
        // given
        beforePayday()

        // when
        val range = range(dates("2026-09-01", "2026-12-31"))

        // then: its 200 set aside isn't over
        range.parts.map { it.awaitsIncome } shouldBe listOf(false, false, true, true)
        notSpent(range).amount shouldBe (1_000.0 plusOrMinus Tiny)
    }

    @Test
    fun `a year has what its other months have left while one of them waits`() = runTest {
        // given
        beforePayday()
        transactions += received("2023-01-02", 2_000.0)

        // when: 47 months
        val range = range(dates("2023-01-01", "2026-11-30"))

        // then
        val year = range.parts.last()
        val others = range.months.filter { it.first.year == 2026 && !it.awaitsIncome }
        others.size shouldBe 10
        year.awaitsIncome shouldBe true
        year.left shouldBe (others.sumOf { it.left } plusOrMinus Tiny)
        year.free shouldBe (others.sumOf { it.free } + 200.1 plusOrMinus Tiny)
        soFar(range).shouldNotBeNull().notSpent shouldBe (notSpent(range).amount plusOrMinus Tiny)
        salaryWent(range, salaryFromIncome = true).run {
            buckets.sumOf { it.amount } + notSpent.amount shouldBe (salary plusOrMinus Tiny)
        }
    }

    // The salary each month's income, September's and October's in and November's not yet.
    private fun beforePayday() {
        fromIncome = true
        setAside = 200.0
        transactions = listOf(
            received("2026-09-04", 2_000.0), bill("2026-09-03", 500.0), spent("2026-09-10", 700.0),
            received("2026-10-04", 2_000.0), bill("2026-10-03", 500.0), spent("2026-10-10", 900.0),
            bill("2026-11-03", 500.0), spent("2026-11-05", 200.1),
        )
    }

    private suspend fun range(
        period: TimePeriod,
        budgets: List<Budget> = emptyList(),
        startDayOfMonth: Int = 1,
    ): BudgetRange = useCase.range(
        period = period,
        startDayOfMonth = startDayOfMonth,
        accounts = listOf(Card),
        categories = emptyList(),
        budgets = budgets,
        baseCurrency = "EUR",
    )

    // The tab's panels over [period], all of them in view.
    private fun read(period: TimePeriod) {
        lateinit var range: BudgetRange
        runTest { range = range(period) }
        tapThrough(phone = phoneAt2x(height = 5_000)) {
            NivyPreview(timeProvider = SampleToday) {
                Column { RangeSections(range, "EUR", fromIncome, onSetUp = {}, onBudget = {}) }
            }
        }
    }

    private companion object {
        const val Tiny = 1e-9
        const val TakesFromIt = "A month that goes over takes from it"

        val October: YearMonth = YearMonth.of(2026, 10)
        val November: YearMonth = YearMonth.of(2026, 11)
        val SinceSeptember = dates("2026-09-01", "2026-11-30")

        fun last(months: Int) =
            TimePeriod(lastNRange = LastNTimeRange(periodN = months, periodType = IntervalType.MONTH))

        fun received(date: String, amount: Double): Transaction = previewTransaction(
            type = TransactionType.INCOME,
            account = Card,
            amount = amount,
            time = startOf(date),
        )

        // A planned payment's, as the rent.
        fun bill(date: String, amount: Double): Transaction = (spent(date, amount, title = "Rent") as Expense)
            .run { copy(metadata = metadata.copy(recurringRuleId = UUID.randomUUID())) }

        // An amount and its code stay on one line.
        fun String.unbrokenAmount() = replace(" EUR", "\u00A0EUR")
    }
}
