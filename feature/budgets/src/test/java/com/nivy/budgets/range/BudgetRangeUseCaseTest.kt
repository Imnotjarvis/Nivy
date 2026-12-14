package com.nivy.budgets.range

import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.countedInStats
import com.nivy.data.model.leftOutOfStats
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

class BudgetRangeUseCaseTest {
    private var transactions = listOf<Transaction>()
    private var firstPaid: Instant? = null

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findFirstPaidTime() } answers { firstPaid }
    }

    // A month's split, as the settings give it: 2,000 of salary, 500 of bills, 100 invested and 400
    // set aside a month, that many times as the month is in the range; what's spent is what was paid,
    // and what was left out of the statistics, what the split says it left out.
    private val monthSplitUseCase = mockk<MonthSplitUseCase> {
        coEvery { split(any(), any(), any(), any(), any(), any()) } answers {
            val range = firstArg<ClosedTimeRange>()
            val paid = secondArg<List<Transaction>>().filterIsInstance<Expense>().countedInStats()
            val leftOut = secondArg<List<Transaction>>().filterIsInstance<Expense>().leftOutOfStats()
            val months = arg<Double>(5)
            MonthSplit(
                salary = 2_000.0 * months,
                bills = Bills(paid = 500.0 * months, due = persistentListOf()),
                investments = Investments(moved = 100.0 * months, planned = 0.0, accounts = persistentListOf()),
                setAside = 400.0 * months,
                firstDay = range.from.atOffset(ZoneOffset.UTC).toLocalDate(),
                days = 30,
                current = false,
                spentByDay = persistentListOf(paid.sumOf { it.value.amount.value }),
                chargedLaterByDay = persistentListOf(),
                whereItWent = paid.groupBy { it.title?.value }
                    .map { (name, spends) ->
                        CategorySpend(name, spends.sumOf { it.value.amount.value }, colors[name])
                    }
                    .sortedByDescending { it.amount }
                    .toImmutableList(),
                leftOut = LeftOut(spending = leftOut.sumOf { it.value.amount.value }),
            )
        }
    }

    private val useCase = useCaseOn(FixedTime)

    // The use case as it is on the day [time] gives.
    private fun useCaseOn(time: FixedTimeProvider) = BudgetRangeUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplitUseCase,
        exchangeUseCase = mockk<ExchangeUseCase> {
            // 1 USD = 0.5 EUR
            coEvery { convert(any<PositiveValue>(), Eur) } answers {
                val value = firstArg<PositiveValue>()
                val rate = if (value.asset == Usd) 0.5 else 1.0
                Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * rate), Eur))
            }
        },
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a range of whole months is a part a month, each whole, from its own transactions`() = runTest {
        // given
        transactions = listOf(
            expense(30.0, "2026-09-03"),
            expense(40.0, "2026-10-20"),
            expense(25.0, "2026-10-21"),
        )

        // when
        val range = range(from = "2026-09-01", to = "2026-10-31")

        // then
        range.step shouldBe ChartStep.Month
        range.parts shouldBe listOf(
            part("2026-09-01", "2026-09-30", months = 1.0, elapsed = 1.0, whole = true, spent = 30.0),
            part("2026-10-01", "2026-10-31", months = 1.0, elapsed = 1.0, whole = true, spent = 65.0),
        )
        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = closed("2026-10-01", "2026-10-31"),
                paid = transactions.drop(1),
                accounts = Accounts,
                categories = emptyList(),
                baseCurrency = "EUR",
                months = 1.0,
            )
        }
        coVerify(exactly = 1) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `a range cutting its first and last months has their share by days, and neither is whole`() = runTest {
        // when: 15 of September's 30 days, and 10 of October's 31
        val range = range(from = "2026-09-16", to = "2026-10-10")

        // then
        range.parts.map { it.first to it.last } shouldBe listOf(
            day("2026-09-16") to day("2026-09-30"),
            day("2026-10-01") to day("2026-10-10"),
        )
        range.parts.map { it.whole } shouldBe listOf(false, false)
        range.parts.map { it.cut } shouldBe listOf(true, true)
        range.parts[0].months shouldBe 0.5
        range.parts[0].elapsed shouldBe 0.5
        range.parts[0].salary shouldBe 1_000.0
        range.parts[1].months shouldBe (10.0 / 31 plusOrMinus Tiny)
        range.parts[1].setAside shouldBe (400.0 * 10 / 31 plusOrMinus Tiny)
        coVerify {
            monthSplitUseCase.split(closed("2026-09-16", "2026-09-30"), any(), any(), any(), any(), 0.5)
        }
    }

    @Test
    fun `the month with today in it is elapsed to today, a month to come not at all, neither whole`() = runTest {
        // when: today is November 15th
        val range = range(from = "2026-10-01", to = "2026-12-31")

        // then
        range.parts.map { Triple(it.months, it.elapsed, it.whole) } shouldBe listOf(
            Triple(1.0, 1.0, true),
            Triple(1.0, 0.5, false),
            Triple(1.0, 0.0, false),
        )
        range.parts.map { it.running } shouldBe listOf(false, true, false)
        range.parts.map { it.over } shouldBe listOf(true, false, false)
    }

    @Test
    fun `on a month's last day the month is still running, all of it gone but not over`() = runTest {
        // when: today is November 30th
        val range = useCaseOn(FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0)))
            .range(TimePeriod(fromToRange = FromToTimeRange(start("2026-10-01"), end("2026-11-30"))))

        // then
        range.parts.map { Triple(it.months, it.elapsed, it.whole) } shouldBe listOf(
            Triple(1.0, 1.0, true),
            Triple(1.0, 1.0, false),
        )
        range.parts.map { it.running } shouldBe listOf(false, true)
        range.parts.map { it.over } shouldBe listOf(true, false)
    }

    @Test
    fun `the months follow the day they start on`() = runTest {
        // when: months from the 10th, October's to November 9th
        val range = useCase.range(
            period = TimePeriod(fromToRange = FromToTimeRange(start("2026-10-10"), end("2026-11-09"))),
            startDayOfMonth = 10,
            accounts = Accounts,
            categories = emptyList(),
            budgets = emptyList(),
            baseCurrency = "EUR",
        )

        // then
        range.parts shouldBe listOf(
            part("2026-10-10", "2026-11-09", months = 1.0, elapsed = 1.0, whole = true, spent = 0.0),
        )
    }

    @Test(timeout = 10_000)
    fun `all time runs from the first paid transaction's day to the running month's end`() = runTest {
        // given
        firstPaid = Instant.parse("2026-09-10T08:00:00Z")

        // when
        val range = useCase.range(TimePeriod(fromToRange = FromToTimeRange(null, null)))

        // then: 21 of September's 30 days, October, and all of November, running on the 15th
        range.parts.map { it.first to it.last } shouldBe listOf(
            day("2026-09-10") to day("2026-09-30"),
            day("2026-10-01") to day("2026-10-31"),
            day("2026-11-01") to day("2026-11-30"),
        )
        range.parts[0].months shouldBe (21.0 / 30 plusOrMinus Tiny)
        range.parts.drop(1).map { it.months to it.elapsed } shouldBe listOf(1.0 to 1.0, 1.0 to 0.5)
        range.parts.map { it.whole } shouldBe listOf(false, true, false)
        range.parts.map { it.running } shouldBe listOf(false, false, true)
        range.parts.map { it.over } shouldBe listOf(true, true, false)
        useCase.bounded(TimePeriod(fromToRange = FromToTimeRange(null, null)), startDayOfMonth = 1) shouldBe
            FromToTimeRange(start("2026-09-10"), end("2026-11-30"))
    }

    @Test(timeout = 10_000)
    fun `all time without a transaction is today to the running month's end`() = runTest {
        // when
        val range = useCase.range(TimePeriod(fromToRange = FromToTimeRange(null, null)))

        // then
        range.parts.map { it.first to it.last } shouldBe listOf(day("2026-11-15") to day("2026-11-30"))
        range.parts.single().running shouldBe true
    }

    @Test(timeout = 10_000)
    fun `a range with only a first day runs to the running month's end`() = runTest {
        // when
        val range = useCase.range(TimePeriod(fromToRange = FromToTimeRange(start("2026-10-01"), null)))

        // then
        range.parts.map { it.first to it.last } shouldBe listOf(
            day("2026-10-01") to day("2026-10-31"),
            day("2026-11-01") to day("2026-11-30"),
        )
        range.parts.map { it.months to it.elapsed } shouldBe listOf(1.0 to 1.0, 1.0 to 0.5)
    }

    @Test(timeout = 10_000)
    fun `the last N run from N back to the running month's end`() = runTest {
        // given: the last two months, from September 15th, noon
        val period = TimePeriod(lastNRange = LastNTimeRange(periodN = 2, periodType = IntervalType.MONTH))

        // when
        val range = useCase.range(period)

        // then: September's last 16 days, October, and all of November
        range.parts.map { it.first to it.last } shouldBe listOf(
            day("2026-09-15") to day("2026-09-30"),
            day("2026-10-01") to day("2026-10-31"),
            day("2026-11-01") to day("2026-11-30"),
        )
        range.parts.map { it.months to it.elapsed }.last() shouldBe (1.0 to 0.5)
        range.parts.last().over shouldBe false
        useCase.bounded(period, startDayOfMonth = 1) shouldBe
            FromToTimeRange(Instant.parse("2026-09-15T12:00:00Z"), end("2026-11-30"))
    }

    @Test(timeout = 10_000)
    fun `a range with its own last day keeps it`() = runTest {
        useCase.bounded(TimePeriod(fromToRange = FromToTimeRange(start("2026-10-01"), end("2026-11-10"))), 1) shouldBe
            FromToTimeRange(start("2026-10-01"), end("2026-11-10"))
    }

    @Test
    fun `more than 36 months are a part a year, each the sum of its months`() = runTest {
        // given
        transactions = listOf(expense(30.0, "2022-03-03"), expense(20.0, "2022-11-03"), expense(10.0, "2026-02-03"))

        // when: 58 months, the last year's ten
        val range = range(from = "2022-01-01", to = "2026-10-31")

        // then
        range.step shouldBe ChartStep.Year
        range.parts.map { it.first to it.last } shouldBe (2022..2026).map {
            LocalDate.of(it, 1, 1) to if (it == 2026) day("2026-10-31") else LocalDate.of(it, 12, 31)
        }
        range.parts[0] shouldBe part(
            "2022-01-01", "2022-12-31", months = 12.0, elapsed = 12.0, whole = true, spent = 50.0,
        )
        range.parts[4].months shouldBe 10.0
        range.parts[4].whole shouldBe false
        range.parts[4].salary shouldBe 20_000.0
        range.parts[4].spent shouldBe 10.0
        // A month at a time all the same.
        range.months.size shouldBe 58
        range.months.first() shouldBe part(
            "2022-01-01", "2022-01-31", months = 1.0, elapsed = 1.0, whole = true, spent = 0.0,
        )
        range.months.last().first shouldBe day("2026-10-01")
    }

    @Test
    fun `36 months stay a part a month`() = runTest {
        // when
        val range = range(from = "2023-11-01", to = "2026-10-31")

        // then
        range.step shouldBe ChartStep.Month
        range.parts.size shouldBe 36
    }

    @Test
    fun `a year is whole only with all twelve of its months, each whole`() {
        // given: 2023 cut in March, 2024 whole, 2025 with a month still running
        val months = monthsOf("2023-03-15", "2025-12-31").map { (first, last) ->
            RangeMonth(
                firstDay = first.withDayOfMonth(1),
                part = RangePart(
                    first = first,
                    last = last,
                    months = 1.0,
                    elapsed = if (first.year == 2025 && first.monthValue == 12) 0.5 else 1.0,
                    whole = !(first.year == 2023 && first.monthValue == 3) &&
                        !(first.year == 2025 && first.monthValue == 12),
                    running = first.year == 2025 && first.monthValue == 12,
                    cut = first.year == 2023 && first.monthValue == 3,
                    salary = 2_000.0,
                    bills = 500.0,
                    investments = 100.0,
                    setAside = 400.0,
                    spent = 800.0,
                ),
                budgets = listOf(10.0, 1.0),
            )
        }

        // when
        val years = byYear(months)

        // then
        years.map { it.part.whole } shouldBe listOf(false, true, false)
        years.map { it.part.cut } shouldBe listOf(true, false, false)
        years.map { it.part.running } shouldBe listOf(false, false, true)
        years.map { it.part.months } shouldBe listOf(10.0, 12.0, 12.0)
        years.map { it.part.elapsed } shouldBe listOf(10.0, 12.0, 11.5)
        years.map { it.part.first to it.part.last } shouldBe listOf(
            day("2023-03-15") to day("2023-12-31"),
            day("2024-01-01") to day("2024-12-31"),
            day("2025-01-01") to day("2025-12-31"),
        )
        years[1].part.salary shouldBe 24_000.0
        years[1].part.spent shouldBe 9_600.0
        years[1].budgets shouldBe listOf(120.0, 12.0)
    }

    @Test
    fun `where it went is added up by name across the parts, most first, colors kept`() = runTest {
        // given
        transactions = listOf(
            expense(30.0, "2026-09-03", title = "Groceries"),
            expense(50.0, "2026-09-04", title = "Leisure"),
            expense(40.0, "2026-10-20", title = "Groceries"),
            expense(5.0, "2026-10-21", title = null),
        )

        // when
        val range = range(from = "2026-09-01", to = "2026-10-31")

        // then
        range.whereItWent shouldBe listOf(
            CategorySpend("Groceries", 70.0, colors["Groceries"]),
            CategorySpend("Leisure", 50.0, colors["Leisure"]),
            CategorySpend(null, 5.0, null),
        )
    }

    @Test
    fun `each budget has what each part spent of it, in the base currency, in the budgets' order`() = runTest {
        // given
        val all = budget("All")
        val dollars = budget("Dollars", accounts = listOf(DollarsAccount.id))
        transactions = listOf(
            expense(30.0, "2026-09-03"),
            expense(10.0, "2026-09-04", account = DollarsAccount),
            expense(40.0, "2026-10-20"),
        )

        // when
        val range = useCase.range(
            period = TimePeriod(fromToRange = FromToTimeRange(start("2026-09-01"), end("2026-10-31"))),
            startDayOfMonth = 1,
            accounts = Accounts,
            categories = emptyList(),
            budgets = listOf(all, dollars),
            baseCurrency = "EUR",
        )

        // then
        range.budgets shouldBe listOf(
            BudgetSpent(all, persistentListOf(35.0, 40.0)),
            BudgetSpent(dollars, persistentListOf(5.0, 0.0)),
        )
    }

    @Test
    fun `what the months left out of the statistics is added up, and no budget counts it`() = runTest {
        // given
        val all = budget("All")
        transactions = listOf(
            expense(30.0, "2026-09-03"),
            expense(10_000.0, "2026-09-04").leftOut(),
            expense(40.0, "2026-10-20"),
            expense(2_000.0, "2026-10-21").leftOut(),
        )

        // when
        val range = useCase.range(
            period = TimePeriod(fromToRange = FromToTimeRange(start("2026-09-01"), end("2026-10-31"))),
            startDayOfMonth = 1,
            accounts = Accounts,
            categories = emptyList(),
            budgets = listOf(all),
            baseCurrency = "EUR",
        )

        // then
        range.budgets shouldBe listOf(BudgetSpent(all, persistentListOf(30.0, 40.0)))
        range.leftOut shouldBe LeftOut(spending = 12_000.0)
    }

    @Test
    fun `what the months carried over didn't spend is each one's left added up, one over taking from it`() =
        runTest {
            // given: 1,000 of spending money a month, 1,200 of it spent in July, and November running
            firstPaid = Instant.parse("2026-06-03T09:00:00Z")
            transactions = listOf(
                expense(640.0, "2026-06-03"),
                expense(1_200.0, "2026-07-10"),
                expense(700.0, "2026-08-12"),
                expense(900.0, "2026-09-20"),
                expense(650.0, "2026-10-05"),
                expense(219.2, "2026-11-04"),
            )

            // when: from June up to November
            val carried = carried(since = YearMonth.of(2026, 6), until = YearMonth.of(2026, 11))

            // then: 360, -200, 300, 100 and 350; November isn't counted
            carried!!.amount shouldBe (910.0 plusOrMinus Tiny)
            carried.first shouldBe YearMonth.of(2026, 6)
            coVerify(exactly = 5) { monthSplitUseCase.split(any(), any(), any(), any(), any(), 1.0) }
            coVerify(exactly = 1) {
                monthSplitUseCase.split(closed("2026-10-01", "2026-10-31"), any(), any(), any(), any(), 1.0)
            }
        }

    @Test
    fun `the months carried over follow the day they start on`() = runTest {
        // given: months from the 10th, October's to November 9th, November's running on the 15th
        firstPaid = Instant.parse("2026-10-12T09:00:00Z")
        transactions = listOf(expense(100.0, "2026-10-12"), expense(50.0, "2026-11-05"), expense(400.0, "2026-11-12"))

        // when
        val carried = carried(since = YearMonth.of(2026, 10), until = YearMonth.of(2026, 11), startDayOfMonth = 10)

        // then: October's 1,000 less the 150 spent in it
        carried!!.amount shouldBe (850.0 plusOrMinus Tiny)
    }

    @Test
    fun `from the month carrying stops at or a later one, nothing is carried, and nothing read`() = runTest {
        // given
        firstPaid = Instant.parse("2026-06-03T09:00:00Z")
        transactions = listOf(expense(219.2, "2026-11-04"))

        // then
        carried(since = YearMonth.of(2026, 11), until = YearMonth.of(2026, 11)) shouldBe null
        carried(since = YearMonth.of(2026, 12), until = YearMonth.of(2026, 11)) shouldBe null
        coVerify(exactly = 0) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `carrying over never starts before the first recorded month`() = runTest {
        // given: the first transaction paid in October, a fixed salary every month before it too
        firstPaid = Instant.parse("2026-10-05T09:00:00Z")
        transactions = listOf(expense(650.0, "2026-10-05"))

        // when: from June up to November
        val carried = carried(since = YearMonth.of(2026, 6), until = YearMonth.of(2026, 11))

        // then: October alone, its 1,000 less the 650 spent
        carried shouldBe Carried(350.0, YearMonth.of(2026, 10))
        coVerify(exactly = 1) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `without a transaction nothing is carried, and nothing read`() = runTest {
        carried(since = YearMonth.of(2026, 6), until = YearMonth.of(2026, 11)) shouldBe null
        coVerify(exactly = 0) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `the first transaction paid in the running month leaves nothing before it to carry`() = runTest {
        firstPaid = Instant.parse("2026-11-03T09:00:00Z")

        carried(since = YearMonth.of(2026, 6), until = YearMonth.of(2026, 11)) shouldBe null
    }

    @Test
    fun `the first recorded month is the one the first paid transaction's day belongs to`() = runTest {
        useCase.firstMonth(startDayOfMonth = 1) shouldBe null

        firstPaid = Instant.parse("2026-10-05T09:00:00Z")
        useCase.firstMonth(startDayOfMonth = 1) shouldBe YearMonth.of(2026, 10)
        // Months from the 10th: October 5th is in September's.
        useCase.firstMonth(startDayOfMonth = 10) shouldBe YearMonth.of(2026, 9)
        firstPaid = Instant.parse("2026-10-10T09:00:00Z")
        useCase.firstMonth(startDayOfMonth = 10) shouldBe YearMonth.of(2026, 10)
    }

    @Test
    fun `months from the 31st follow each other with no gap and no overlap, February too`() = runTest {
        // given: January to April 2027, months from the 31st
        fun month(number: Int) =
            TimePeriod(Month.fromMonthValue(number), 2027).toRange(31, TestTimeConverter(), FixedTime)

        // when
        val range = useCase.range(
            period = TimePeriod(fromToRange = FromToTimeRange(month(1).from, month(4).to)),
            startDayOfMonth = 31,
            accounts = Accounts,
            categories = emptyList(),
            budgets = emptyList(),
            baseCurrency = "EUR",
        )

        // then: each part the month itself, January 31st to February 27th, February 28th to March 30th, ...
        range.parts.map { it.first to it.last } shouldBe (1..4).map { month(it) }.map {
            it.from().atOffset(ZoneOffset.UTC).toLocalDate() to it.to().atOffset(ZoneOffset.UTC).toLocalDate()
        }
        range.parts.zipWithNext().forEach { (part, next) -> next.first shouldBe part.last.plusDays(1) }
        (range.parts[1].first to range.parts[1].last) shouldBe (day("2027-02-28") to day("2027-03-30"))
        range.parts.map { it.months } shouldBe List(4) { 1.0 }
    }

    @Test
    fun `what's carried stops before the running month, with months from the 10th`() = runTest {
        // given: November's month, from the 10th, runs on the 15th
        firstPaid = Instant.parse("2026-09-12T09:00:00Z")
        transactions = listOf(expense(100.0, "2026-09-12"), expense(50.0, "2026-11-05"), expense(400.0, "2026-11-12"))

        // when: up to the running month
        val carried = carried(since = YearMonth.of(2026, 9), until = YearMonth.of(2026, 11), startDayOfMonth = 10)

        // then: September's and October's months, the last ending on November 9th, the day before
        // the running one starts
        carried!!.amount shouldBe (1_850.0 plusOrMinus Tiny)
        coVerify(exactly = 2) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
        val october = TimePeriod(Month.fromMonthValue(10), 2026).toRange(10, TestTimeConverter(), FixedTime)
        october.to().atOffset(ZoneOffset.UTC).toLocalDate() shouldBe day("2026-11-09")
        coVerify(exactly = 1) {
            monthSplitUseCase.split(ClosedTimeRange(october.from(), october.to()), any(), any(), any(), any(), 1.0)
        }
    }

    @Test
    fun `the salary before a month is the most recent month's whose income came in`() = runTest {
        // given: September's income came in, October's didn't
        firstPaid = Instant.parse("2026-06-03T09:00:00Z")
        transactions = listOf(expense(100.0, "2026-09-12"), expense(50.0, "2026-10-05"))
        incomes(YearMonth.of(2026, 6) to 1_900.0, YearMonth.of(2026, 9) to 2_000.0)

        // when: November waits for its own
        val salary = earlierSalary(YearMonth.of(2026, 11))

        // then: September's, each month split from its own transactions; nothing read before it
        salary shouldBe EarlierSalary(YearMonth.of(2026, 9), 2_000.0)
        coVerify(exactly = 2) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = closed("2026-09-01", "2026-09-30"),
                paid = transactions.take(1),
                accounts = Accounts,
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `the month before is the one planned from when its income came in`() = runTest {
        firstPaid = Instant.parse("2026-06-03T09:00:00Z")
        incomes(YearMonth.of(2026, 9) to 2_000.0, YearMonth.of(2026, 10) to 2_100.0)

        earlierSalary(YearMonth.of(2026, 11)) shouldBe EarlierSalary(YearMonth.of(2026, 10), 2_100.0)
        coVerify(exactly = 1) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `before the first income came in there's no salary to plan from, and nothing before the first month read`() =
        runTest {
            // given: the first transaction paid in June, no income since
            firstPaid = Instant.parse("2026-06-03T09:00:00Z")
            incomes()

            // then: October back to June read, nothing before
            earlierSalary(YearMonth.of(2026, 11)) shouldBe null
            coVerify(exactly = 5) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `without a transaction there's no salary to plan from, and nothing read`() = runTest {
        incomes(YearMonth.of(2026, 10) to 2_000.0)

        earlierSalary(YearMonth.of(2026, 11)) shouldBe null
        coVerify(exactly = 0) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `the salary before a month is looked for back to the same month a year earlier, not to it`() = runTest {
        // given: incomes in November and December 2025, none since
        firstPaid = Instant.parse("2024-01-03T09:00:00Z")
        incomes(YearMonth.of(2025, 11) to 1_800.0, YearMonth.of(2025, 12) to 1_900.0)

        // then: December 2025's for November 2026, read back to it; none for December 2026
        earlierSalary(YearMonth.of(2026, 11)) shouldBe EarlierSalary(YearMonth.of(2025, 12), 1_900.0)
        coVerify(exactly = 11) { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) }
        earlierSalary(YearMonth.of(2026, 12)) shouldBe null
    }

    @Test
    fun `with months from the 10th, each month before is read from its 10th`() = runTest {
        // given: September's month, from the 10th, had its income
        firstPaid = Instant.parse("2026-09-12T09:00:00Z")
        incomes(YearMonth.of(2026, 9) to 2_000.0)

        // when
        val salary = earlierSalary(YearMonth.of(2026, 11), startDayOfMonth = 10)

        // then
        salary shouldBe EarlierSalary(YearMonth.of(2026, 9), 2_000.0)
        val september = TimePeriod(Month.fromMonthValue(9), 2026).toRange(10, TestTimeConverter(), FixedTime)
        val dates = ClosedTimeRange(september.from(), september.to())
        coVerify(exactly = 1) { monthSplitUseCase.split(dates, any(), any(), any(), any(), any()) }
    }

    // Each month's salary taken from its income: [salaries]' for its month, none for the others.
    private fun incomes(vararg salaries: Pair<YearMonth, Double>) {
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any(), any()) } answers {
            val first = firstArg<ClosedTimeRange>().from.atOffset(ZoneOffset.UTC).toLocalDate()
            MonthSplit(
                salary = salaries.toMap()[YearMonth.from(first)] ?: 0.0,
                bills = Bills(paid = 500.0, due = persistentListOf()),
                investments = Investments(moved = 100.0, planned = 0.0, accounts = persistentListOf()),
                setAside = 0.0,
                firstDay = first,
                days = 30,
                current = false,
                spentByDay = persistentListOf(),
                chargedLaterByDay = persistentListOf(),
                whereItWent = persistentListOf(),
                fromIncome = true,
            )
        }
    }

    private suspend fun earlierSalary(month: YearMonth, startDayOfMonth: Int = 1) = useCase.earlierSalary(
        month = month,
        startDayOfMonth = startDayOfMonth,
        accounts = Accounts,
        categories = emptyList(),
        baseCurrency = "EUR",
    )

    private suspend fun carried(since: YearMonth, until: YearMonth, startDayOfMonth: Int = 1) = useCase.carried(
        since = since,
        until = until,
        startDayOfMonth = startDayOfMonth,
        accounts = Accounts,
        categories = emptyList(),
        baseCurrency = "EUR",
    )

    private suspend fun range(from: String, to: String) =
        useCase.range(TimePeriod(fromToRange = FromToTimeRange(start(from), end(to))))

    private suspend fun BudgetRangeUseCase.range(period: TimePeriod) = range(
        period = period,
        startDayOfMonth = 1,
        accounts = Accounts,
        categories = emptyList(),
        budgets = emptyList(),
        baseCurrency = "EUR",
    )

    private companion object {
        const val Tiny = 1e-9

        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        val Bank = account("Bank", Eur)
        val DollarsAccount = account("Dollars", Usd)
        val Accounts = listOf(Bank, DollarsAccount)

        val colors = mapOf("Groceries" to ColorInt(1), "Leisure" to ColorInt(2))

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun day(date: String): LocalDate = LocalDate.parse(date)

        fun start(date: String): Instant = day(date).atStartOfDay().toInstant(ZoneOffset.UTC)

        fun end(date: String): Instant = day(date).atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC)

        fun closed(from: String, to: String) = ClosedTimeRange(start(from), end(to))

        // Each month's first and last day from [from] to [to], the first and last cut by them.
        fun monthsOf(from: String, to: String): List<Pair<LocalDate, LocalDate>> =
            generateSequence(day(from).withDayOfMonth(1)) { it.plusMonths(1) }
                .takeWhile { it <= day(to) }
                .map { maxOf(it, day(from)) to minOf(it.withDayOfMonth(it.lengthOfMonth()), day(to)) }
                .toList()

        // A part of the sample split: its amounts are the settings' a month, that many times.
        fun part(first: String, last: String, months: Double, elapsed: Double, whole: Boolean, spent: Double) =
            RangePart(
                first = day(first),
                last = day(last),
                months = months,
                elapsed = elapsed,
                whole = whole,
                salary = 2_000.0 * months,
                bills = 500.0 * months,
                investments = 100.0 * months,
                setAside = 400.0 * months,
                spent = spent,
            )

        fun expense(amount: Double, date: String, title: String? = null, account: Account = Bank) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = title?.let(NotBlankTrimmedString::unsafe),
            description = null,
            category = null,
            time = start(date).plusSeconds(9 * 3600L),
            settled = true,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun Expense.leftOut(): Expense = copy(metadata = metadata.copy(leftOut = true))

        fun budget(name: String, accounts: List<AccountId> = emptyList()) = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            amount = PositiveDouble.unsafe(300.0),
            categories = emptyList(),
            accounts = accounts,
            orderNum = 0.0,
        )

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}
