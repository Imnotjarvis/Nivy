package com.nivy.reports.usecase

import arrow.core.None
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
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
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.ConsumerPrices
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.spending.FigureTransactionsUseCase
import com.nivy.reports.trends.AdjustedNetWorth
import com.nivy.reports.trends.LikelyMilestone
import com.nivy.reports.trends.RangeStart
import com.nivy.reports.trends.TrendsRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.period
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.forecast.Shift
import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureCategories.AllBut
import com.nivy.wallet.domain.pure.spending.FigureCategories.Only
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

class TrendsUseCaseTest {
    private val bank = account("Bank", includeInBalance = true)
    private val savings = account("Savings", includeInBalance = false)

    private var firstPaid: Instant? = Instant.parse("2025-06-01T10:00:00Z")
    private val transactions = mutableListOf(
        income(bank, 1_000.0, "2026-11-05T10:00:00Z"),
        income(savings, 500.0, "2026-11-06T10:00:00Z"),
        expense(bank, 200.0, "2026-10-20T10:00:00Z"),
        transfer(bank, savings, 400.0, "2026-10-06T10:00:00Z"),
        expense(bank, 80.0, "2026-11-10T10:00:00Z", settled = false),
    )

    // What a balance is asked at, in time order; the bank answers with the month's number, or [bankAt] says, the
    // savings with 100.
    private val asked = mutableListOf<Pair<Account, Instant>>()
    private var bankAt: (Instant) -> Double = { it.atOffset(ZoneOffset.UTC).monthValue.toDouble() }

    private var prices = ConsumerPrices(emptyMap())

    // Today: November 15th at noon, or the day a test sets.
    private var clock: TimeProvider = FixedTime

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findFirstPaidTime() } answers { firstPaid }
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { balanceChanges(any(), any()) } answers { changes(firstArg(), secondArg()) }
    }
    private val accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(bank, savings) }
    private val categoryRepository =
        mockk<CategoryRepository> { coEvery { findAll() } returns listOf(Groceries) + Small }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val useCase = TrendsUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balances(any(), any()) } answers {
                val times = secondArg<List<Instant>>()
                firstArg<List<Account>>().map { account ->
                    asked += times.sorted().map { account to it }
                    times.map { time ->
                        val balance = if (account == bank) bankAt(time) else 100.0
                        AccountBalanceDetails(account, balance.toBigDecimal())
                    }
                }
            }
        },
        exchangeUseCase = exchangeUseCase,
        consumerPricesRepository = mockk<ConsumerPricesRepository> { coEvery { prices() } answers { prices } },
        timeProvider = object : TimeProvider {
            override fun getZoneId(): ZoneId = clock.getZoneId()
            override fun utcNow(): Instant = clock.utcNow()
            override fun localNow(): LocalDateTime = clock.localNow()
            override fun localDateNow(): LocalDate = clock.localDateNow()
            override fun localTimeNow(): LocalTime = clock.localTimeNow()
        },
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    // What the page of an amount's transactions lists, from the same fakes.
    private val figureTransactions = FigureTransactionsUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = mockk<CountedDueUseCase>(),
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        appPreferences = mockk<AppPreferences>(),
        exchangeUseCase = exchangeUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `net worth counts every account, at each month's end and now for the current month`() = runTest {
        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then: December 2025 to November 2026, after November 2025's end, which the outlook needs
        // for December's change
        trends.months.map { it.netWorth } shouldBe (listOf(12.0) + (1..11).map { it.toDouble() }).map { it + 100.0 }
        asked.map { it.first }.toSet() shouldBe setOf(bank, savings)
        asked.first().second.atOffset(ZoneOffset.UTC).toLocalDate() shouldBe LocalDate.of(2025, 11, 30)
        asked.last().second shouldBe FixedTime.utcNow()
    }

    @Test
    fun `the outlook moves the net worth as the last 12 complete months did, whatever the range`() = runTest {
        // given a bank that gains 50 every month
        bankAt = { at ->
            val month = YearMonth.from(at.atOffset(ZoneOffset.UTC))
            1_000.0 + 50.0 * ChronoUnit.MONTHS.between(YearMonth.of(2025, 1), month)
        }

        // when
        val outlook = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).outlook!!

        // then: 2,200 now, 50 more each month ahead, and 2,500 reached in May
        outlook.months.map { it.likely } shouldBe listOf(2_250.0, 2_300.0, 2_350.0)
        outlook.months.forEach { it.low shouldBe it.high }
        outlook.milestone shouldBe LikelyMilestone(
            amount = 2_500.0,
            likely = YearMonth.of(2027, 5),
            early = YearMonth.of(2027, 5),
            late = YearMonth.of(2027, 5),
        )
        // A quarter's trends still read the 13 month ends before now.
        asked.first().second.atOffset(ZoneOffset.UTC).toLocalDate() shouldBe LocalDate.of(2025, 11, 30)
    }

    @Test
    fun `the pay still to come this month is counted before the months ahead`() = runTest {
        // given today the 9th, and a bank that pays the rent on the 3rd and gets the pay on the 27th
        clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
        bankAt = ::paydayBank

        // when
        val outlook = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).outlook!!

        // then: 2,000 now, the bank's 1,900 and the savings' 100; 1,400 of pay to come by November's
        // end, as every past month still got after its 9th at noon; then 100 more a month
        outlook.months.map { it.likely } shouldBe listOf(2_000.0 + 1_400.0 + 100.0, 3_600.0, 3_700.0)
        outlook.months.forEach { it.low shouldBe it.high }
    }

    @Test
    fun `each month the outlook draws on is read as far into it as today is, then at its end`() = runTest {
        // when, on the 15th at noon
        useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then: December 2025 to October 2026 read on their 15th at noon, each just before its end
        val months = (1L..11L).map { YearMonth.of(2025, 11).plusMonths(it) }
        val read = asked.filter { it.first == bank }.map { it.second.atOffset(ZoneOffset.UTC).toLocalDateTime() }
        read.map { it.toLocalDate() } shouldBe listOf(LocalDate.of(2025, 11, 30)) +
            months.flatMap { listOf(it.atDay(15), it.atEndOfMonth()) } + LocalDate.of(2026, 11, 15)
        read.filter { it.toLocalTime() == LocalTime.NOON }.dropLast(1) shouldBe
            months.map { it.atDay(15).atTime(12, 0) }
        asked.first().second.atOffset(ZoneOffset.UTC).toLocalDate() shouldBe LocalDate.of(2025, 11, 30)
        asked.last().second shouldBe FixedTime.utcNow()
    }

    @Test
    fun `at a month's last instant, nothing is left of it and the outlook moves a month at a time`() = runTest {
        // given today at December's last instant, and a bank that gains 50 every month
        clock = FixedTimeProvider(LocalDate.of(2026, 12, 31).atTime(LocalTime.MAX))
        bankAt = { at ->
            val month = YearMonth.from(at.atOffset(ZoneOffset.UTC))
            1_000.0 + 50.0 * ChronoUnit.MONTHS.between(YearMonth.of(2025, 1), month)
        }

        // when
        val outlook = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).outlook!!

        // then: 2,250 now, 50 more each month ahead, 2,500 reached in May; only the months' ends read
        outlook.months.map { it.likely } shouldBe listOf(2_300.0, 2_350.0, 2_400.0)
        outlook.milestone?.likely shouldBe YearMonth.of(2027, 5)
        asked.count { it.first == bank } shouldBe 13
    }

    @Test
    fun `with months from the 26th, the pay of the 27th is in by the 9th and none is left to come`() = runTest {
        // given today November 9th, in the month from October 26th, and the bank paid on the 27th
        clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
        bankAt = ::paydayBank

        // when
        val outlook = useCase.trends(TrendsRange.Year, startDayOfMonth = 26, baseCurrency = Eur).outlook!!

        // then: 2,000 now and 100 more a month; September 26th's month read 14 and a half days in
        outlook.months.map { it.likely } shouldBe listOf(2_100.0, 2_200.0, 2_300.0)
        asked.map { it.second } shouldContain LocalDateTime.of(2026, 10, 10, 12, 0).toInstant(ZoneOffset.UTC)
    }

    @Test
    fun `a month shorter than today is far into the current one leaves nothing to come`() = runTest {
        // given today the 30th, and 500 in on each month's last evening
        clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0))
        bankAt = { at ->
            val time = at.atOffset(ZoneOffset.UTC)
            val months = ChronoUnit.MONTHS.between(YearMonth.of(2025, 1), YearMonth.from(time))
            val lastEvening = time.dayOfMonth == time.toLocalDate().lengthOfMonth() && time.hour >= 18
            1_000.0 + 100.0 * months + if (lastEvening) 500.0 else 0.0
        }

        // when
        val outlook = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).outlook!!

        // then: every past month is read on its 30th at noon but February, which ended before it
        val noon = asked.filter { it.first == bank }.map { it.second.atOffset(ZoneOffset.UTC).toLocalDateTime() }
            .filter { it.toLocalTime() == LocalTime.NOON }.dropLast(1)
        noon shouldBe (1L..11L).map { YearMonth.of(2025, 11).plusMonths(it) }
            .filter { it.lengthOfMonth() >= 30 }.map { it.atDay(30).atTime(12, 0) }
        // 3,300 now, 500 to come as in most months, and 100 a month; February's nothing draws little
        outlook.months.first().likely shouldBe (3_900.0 plusOrMinus 50.0)
    }

    @Test
    fun `a card purchase counts at the month's close, before the card charges it and after`() = runTest {
        // given 1,000 in the bank and 100 in the savings every month, so each month ahead closes as November
        // does; and 400 bought on the bank's card yesterday, charged on the 20th, when the bank holds 600
        val purchase = expense(bank, 400.0, "2026-11-20T10:00:00Z").byCard("2026-11-14T18:00:00Z")
        bankAt = { at -> if (purchase in transactions && !at.isBefore(purchase.time)) 600.0 else 1_000.0 }

        // when: today, without it and with it
        val withoutToday = close()
        transactions += purchase
        val withToday = close()
        // and the day after the card charges it, with it and without it
        clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 21, 12, 0))
        val withAfter = close()
        transactions -= purchase
        val withoutAfter = close()

        // then: 400 lower both days
        listOf(withoutToday, withToday, withoutAfter, withAfter) shouldBe listOf(1_100.0, 700.0, 1_100.0, 700.0)
    }

    @Test
    fun `3, 6 and 12 months are measured from the end of the month before, all from its first month's`() = runTest {
        // when
        val starts = TrendsRange.entries.associateWith { range ->
            useCase.trends(range, startDayOfMonth = 1, baseCurrency = Eur).start
        }

        // then: with 100 in the savings and the month's number in the bank
        starts shouldBe mapOf(
            TrendsRange.ThreeMonths to RangeStart(YearMonth.of(2026, 8).period(), netWorth = 108.0),
            TrendsRange.SixMonths to RangeStart(YearMonth.of(2026, 5).period(), netWorth = 105.0),
            TrendsRange.Year to RangeStart(YearMonth.of(2025, 11).period(), netWorth = 111.0),
            TrendsRange.All to null,
        )
    }

    @Test
    fun `a range that starts before the app was in use isn't measured from the month before it`() = runTest {
        suspend fun start() = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).start

        // given the first paid transaction on August's last day, then on the day after
        firstPaid = Instant.parse("2026-08-31T10:00:00Z")
        start()?.netWorth shouldBe 108.0
        firstPaid = Instant.parse("2026-09-01T10:00:00Z")
        start() shouldBe null
        // and with none yet
        firstPaid = null
        start() shouldBe null
    }

    @Test
    fun `over a year, the net worth is adjusted to the prices of the month it's measured from`() = runTest {
        // given prices up 1 a month from November 2025's 100, and no index for this November yet
        prices = pricesFrom(YearMonth.of(2025, 11), months = 12)

        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then: December's 112 at 101, to October's 110 and November's 111, both at 111
        val adjusted = trends.adjustedNetWorth.shouldNotBeNull()
        adjusted.pricesOf shouldBe YearMonth.of(2025, 11)
        adjusted.values.size shouldBe 12
        adjusted.values.first() shouldBe (112.0 * 100 / 101 plusOrMinus Tiny)
        adjusted.values.takeLast(2).zip(listOf(110.0 * 100 / 111, 111.0 * 100 / 111)) { worth, expected ->
            worth shouldBe (expected plusOrMinus Tiny)
        }
    }

    @Test
    fun `over all, it's adjusted to the prices of the first month, whose own stays as it is`() = runTest {
        // given the app in use since September 2026, and prices up 1 a month from August's 100
        firstPaid = Instant.parse("2026-09-03T10:00:00Z")
        prices = pricesFrom(YearMonth.of(2026, 8), months = 3)

        // when
        val adjusted = useCase.trends(TrendsRange.All, startDayOfMonth = 1, baseCurrency = Eur).adjustedNetWorth

        // then: October's and November's at October's 102, where September's is 101
        adjusted shouldBe AdjustedNetWorth(
            pricesOf = YearMonth.of(2026, 9),
            values = persistentListOf(109.0, 110.0 * (1 / (102.0 / 101)), 111.0 * (1 / (102.0 / 101))),
        )
    }

    @Test
    fun `with months from the 25th, each balance goes by the prices of the month it's dated in`() = runTest {
        // given today November 15th, in the month from October 25th, and prices up 1 a month from
        // November 2025's 100
        prices = pricesFrom(YearMonth.of(2025, 11), months = 13)

        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 25, baseCurrency = Eur)

        // then: measured from October 25th's month a year ago, that ended on November 24th
        trends.start shouldBe RangeStart(YearMonth.of(2025, 10).period(), netWorth = 111.0)
        val adjusted = trends.adjustedNetWorth.shouldNotBeNull()
        adjusted.pricesOf shouldBe YearMonth.of(2025, 11)
        // The first from November 25th to December 24th, 2025, at December's 101; the last today's, at 112.
        trends.months.first().period.month?.monthValue shouldBe 11
        trends.months.first().netWorth shouldBe 112.0
        adjusted.values.first() shouldBe (112.0 * 100 / 101 plusOrMinus Tiny)
        trends.months.last().period.month?.monthValue shouldBe 10
        trends.months.last().netWorth shouldBe 111.0
        adjusted.values.last() shouldBe (111.0 * 100 / 112 plusOrMinus Tiny)
    }

    @Test
    fun `the running month goes by today's prices, not those of the month it ends in`() = runTest {
        // given today October 28th, in the month from October 25th, prices up 1 a month from August's 100,
        // and November's known already
        clock = FixedTimeProvider(LocalDateTime.of(2026, 10, 28, 12, 0))
        firstPaid = Instant.parse("2026-08-26T10:00:00Z")
        prices = pricesFrom(YearMonth.of(2026, 8), months = 4)

        // when
        val adjusted = useCase.trends(TrendsRange.All, startDayOfMonth = 25, baseCurrency = Eur)
            .adjustedNetWorth.shouldNotBeNull()

        // then: the month from August 25th at September's 101, the one after and today's at October's 102
        adjusted.pricesOf shouldBe YearMonth.of(2026, 9)
        adjusted.values.zip(listOf(109.0, 110.0 * 101 / 102, 110.0 * 101 / 102)) { worth, expected ->
            worth shouldBe (expected plusOrMinus Tiny)
        }
        adjusted.values.size shouldBe 3
    }

    @Test
    fun `a year that starts before the app was in use is adjusted to the prices of its first month`() = runTest {
        // given the app in use since December 3rd, 2025
        firstPaid = Instant.parse("2025-12-03T10:00:00Z")
        prices = pricesFrom(YearMonth.of(2025, 11), months = 12)

        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then: December's 112 is as it was
        trends.start shouldBe null
        trends.adjustedNetWorth?.pricesOf shouldBe YearMonth.of(2025, 12)
        trends.adjustedNetWorth?.values?.first() shouldBe 112.0
    }

    @Test
    fun `over 3 or 6 months, the net worth isn't adjusted for inflation`() = runTest {
        // given an index for every month
        prices = pricesFrom(YearMonth.of(2025, 11), months = 12)

        // then
        listOf(TrendsRange.ThreeMonths, TrendsRange.SixMonths).forEach { range ->
            useCase.trends(range, startDayOfMonth = 1, baseCurrency = Eur).adjustedNetWorth shouldBe null
        }
    }

    @Test
    fun `there's no net worth adjusted for inflation without each month's index, or in another currency`() = runTest {
        // given no index for the month the year is measured from
        prices = pricesFrom(YearMonth.of(2025, 12), months = 11)

        // then
        useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).adjustedNetWorth shouldBe null

        // given none for a month in it
        prices = ConsumerPrices(pricesFrom(YearMonth.of(2025, 11), months = 12).index - YearMonth.of(2026, 4))

        // then
        useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).adjustedNetWorth shouldBe null

        // given each month's, in dollars
        prices = pricesFrom(YearMonth.of(2025, 11), months = 12)

        // then: the index is Italy's
        val inDollars = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = AssetCode.USD)
        inDollars.adjustedNetWorth shouldBe null
    }

    // Prices from 100 in [first] on, up 1 a month for as many [months].
    private fun pricesFrom(first: YearMonth, months: Int) =
        ConsumerPrices((0 until months).associate { first.plusMonths(it.toLong()) to 100.0 + it })

    @Test
    fun `habit shifts come from the range's full months`() = runTest {
        // given 100 of groceries each month to May, then 200
        transactions += (0..10).map { back ->
            val month = YearMonth.of(2026, 10).minusMonths(back.toLong())
            val amount = if (month.isBefore(YearMonth.of(2026, 6))) 100.0 else 200.0
            expense(bank, amount, "$month-12T10:00:00Z", category = Groceries)
        }

        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        val shift = trends.shifts.single()
        shift.category shouldBe Groceries
        shift.shift shouldBe Shift.Step(at = 6, before = 100.0, after = 200.0)
        shift.periods[6].month?.monthValue shouldBe 6
        // A quarter shows no shifts: it has too few full months.
        useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).shifts shouldBe emptyList()
    }

    @Test
    fun `a loan paid off is no habit that shifted`() = runTest {
        // given 200 paid back each month to May, when the loan ended
        transactions += (5..10).map { back ->
            val month = YearMonth.of(2026, 10).minusMonths(back.toLong())
            expense(bank, 200.0, "$month-12T10:00:00Z", category = Groceries).ofLoan()
        }

        // when
        val trends = useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        trends.shifts shouldBe emptyList()
    }

    @Test
    fun `an amount in a currency without a rate is left out, not counted as nothing`() = runTest {
        // given a purchase in dollars, with no rate to euros, beside October's 200 euros
        transactions += expense(bank, 50.0, "2026-10-22T10:00:00Z").let { (it as Expense).copy(value = usd(50.0)) }

        // when
        val trends = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        trends.months.map { it.expense } shouldBe listOf(0.0, 200.0, 0.0)
        trends.habits.typical shouldBe 200.0
    }

    @Test
    fun `income and expenses count in their month, of the accounts included in the balance`() = runTest {
        // when
        val months = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).months

        // then: September to November
        months.map { it.income } shouldBe listOf(0.0, 0.0, 1_000.0)
        months.map { it.expense } shouldBe listOf(0.0, 200.0, 0.0)
    }

    @Test
    fun `transactions left out of the statistics are neither income nor expenses, and the net worth is the same`() =
        runTest {
            // given
            val without = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur)
            transactions += expense(bank, 10_000.0, "2026-10-21T10:00:00Z").leftOut()
            transactions += income(bank, 10_000.0, "2026-11-07T10:00:00Z").leftOut()
            transactions += transfer(bank, savings, 3_000.0, "2026-11-08T10:00:00Z").leftOut()

            // when
            val trends = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur)

            // then
            trends shouldBe without
        }

    @Test
    fun `the transactions an amount opens come to it`() = runTest {
        // given three full months of groceries and a shop, a loan's repayment and a deposit left out
        transactions += (8..10).flatMap { month ->
            listOf(
                expense(bank, 100.0 + month, "2026-%02d-04T10:00:00Z".format(month), category = Groceries),
                expense(savings, 75.0, "2026-%02d-05T10:00:00Z".format(month), category = Groceries),
            )
        }
        transactions += expense(bank, 60.0, "2026-10-21T10:00:00Z").ofLoan()
        transactions += expense(bank, 10_000.0, "2026-10-22T10:00:00Z").leftOut()

        // when
        val trends = useCase.trends(TrendsRange.SixMonths, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        trends.months.map { it.expense }.takeLast(4) shouldBe listOf(108.0, 109.0, 370.0, 0.0)
        trends.months.forEachIndexed { index, month ->
            val range = month.period.range()
            opened(FigureKind.Income, range) shouldBe month.income
            opened(FigureKind.Expenses, range) shouldBe month.expense
            trends.categories.forEach { series ->
                opened(FigureKind.Purchases, range, Only(series.category?.id)) shouldBe series.values[index]
            }
        }
        // Biggest changes' average is of the three full months before the current one.
        val lastThree = ClosedTimeRange(
            from = trends.months[2].period.range().from,
            to = trends.months[4].period.range().to,
        )
        trends.changes.map { it.category }.toSet() shouldBe setOf(Groceries, null)
        trends.changes.forEach { shift ->
            opened(FigureKind.Purchases, lastThree, Only(shift.category?.id)) / ChangeMonths shouldBe
                (shift.average plusOrMinus Cent)
        }
    }

    @Test
    fun `the others' amount comes to every category but those drawn on their own`() = runTest {
        // given, beside October's 200 euros without a category, five categories that took less and less
        transactions += Small.mapIndexed { index, category ->
            expense(bank, 100.0 - 10 * index, "2026-10-21T10:00:00Z", category = category)
        }

        // when
        val trends = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        val others = trends.categories.single { it.other }
        val drawn = (trends.categories - others).map { it.category?.id }.toSet()
        others.values shouldBe listOf(0.0, 130.0, 0.0)
        opened(FigureKind.Purchases, trends.months[1].period.range(), AllBut(drawn)) shouldBe 130.0
    }

    private fun TimePeriod.range(): ClosedTimeRange =
        toRange(startDateOfMonth = 1, TestTimeConverter(), FixedTime).toCloseTimeRange()

    // What the page an amount opens comes to.
    private suspend fun opened(
        kind: FigureKind,
        range: ClosedTimeRange,
        categories: FigureCategories = FigureCategories.All,
    ): Double = figureTransactions.transactions(Figure(kind, range, categories), Eur).total

    @Test
    fun `transfers aren't income or expenses, and planned payments don't count until paid`() = runTest {
        // when
        val months = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).months

        // then: the 400 moved to the savings in October, and the 80 due on November 10th, aren't spent.
        months[1].expense shouldBe 200.0
        months[2].expense shouldBe 0.0
    }

    @Test
    fun `the trends carry the range they were computed for`() = runTest {
        // when
        val trends = useCase.trends(TrendsRange.SixMonths, startDayOfMonth = 1, baseCurrency = Eur)

        // then
        trends.range shouldBe TrendsRange.SixMonths
    }

    @Test
    fun `all goes back to the first paid transaction's month`() = runTest {
        // given
        firstPaid = Instant.parse("2026-09-03T10:00:00Z")

        // when
        val months = useCase.trends(TrendsRange.All, startDayOfMonth = 1, baseCurrency = Eur).months

        // then
        months.map { it.period.month?.monthValue } shouldBe listOf(9, 10, 11)
    }

    @Test
    fun `days before the first paid transaction aren't days without spending`() = runTest {
        // given
        firstPaid = Instant.parse("2026-10-06T10:00:00Z")

        // when
        val months = useCase.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).months

        // then: September before the app was used, October from the 6th, November to the 15th.
        months.map { it.habits.days } shouldBe listOf(0, 26, 15)
        months.map { it.full } shouldBe listOf(false, false, false)
    }

    // A bank that held 1,000 in January 2025 and 100 more each month since: the rent of 1,300 out on
    // the 3rd, the pay of 1,400 in on the 27th.
    private fun paydayBank(at: Instant): Double {
        val time = at.atOffset(ZoneOffset.UTC)
        val months = ChronoUnit.MONTHS.between(YearMonth.of(2025, 1), YearMonth.from(time))
        val rent = if (time.dayOfMonth >= 3) 1_300.0 else 0.0
        val pay = if (time.dayOfMonth >= 27) 1_400.0 else 0.0
        return 1_000.0 + 100.0 * months - rent + pay
    }

    private fun income(account: Account, amount: Double, time: String): Transaction = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = Metadata,
        value = eur(amount),
        account = account.id,
    )

    private fun expense(
        account: Account,
        amount: Double,
        time: String,
        settled: Boolean = true,
        category: Category? = null,
    ): Transaction = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = category?.id,
        time = Instant.parse(time),
        settled = settled,
        metadata = Metadata,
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
        metadata = Metadata,
        fromAccount = from.id,
        fromValue = eur(amount),
        toAccount = to.id,
        toValue = eur(amount),
    )

    private fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

    private fun Transaction.ofLoan(): Transaction = copy(metadata = metadata.copy(loanId = UUID(7L, 7L)))

    // Paid with the bank's card, bought at [bought]: its time is when the card charges it.
    private fun Transaction.byCard(bought: String): Transaction =
        copy(metadata = metadata.copy(purchaseDateTime = Instant.parse(bought), creditCard = BankCard))

    // What the paid transactions dated from [from] to [to] moved each account by, as the database counts
    // them: one into an account from when it was made, though a card charges it later.
    private fun changes(from: Instant, to: Instant): List<BalanceChange> = transactions.filter { it.settled }
        .flatMap { paid ->
            val made = paid.metadata.purchaseDateTime ?: paid.time
            listOfNotNull(paid.getFromAccount() to paid.time, paid.getToAccount()?.let { it to made })
                .map { (account, at) ->
                    BalanceChange(account.value, at, AccountValueFunctions.balance(paid, account.value).toDouble())
                }
        }
        .filter { it.time in from..to }

    // The likely end of the month after the current one: with past months that moved nothing, the
    // current one's end too.
    private suspend fun close(): Double =
        useCase.trends(TrendsRange.Year, startDayOfMonth = 1, baseCurrency = Eur).outlook!!.months.first().likely

    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), Eur)

    private fun usd(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe("USD"))

    private fun account(name: String, includeInBalance: Boolean) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = Eur,
        color = ColorInt(0),
        icon = null,
        includeInBalance = includeInBalance,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        const val Cent = 0.01

        // What a rounding of the last digits comes to.
        const val Tiny = 1e-9
        val Eur = AssetCode.unsafe("EUR")
        val BankCard = CreditCardId(UUID(7L, 1L))
        val Groceries = Category(
            id = CategoryId(UUID(9L, 1L)),
            name = NotBlankTrimmedString.unsafe("Groceries"),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )
        val Small = (2L..6L).map { n ->
            Groceries.copy(id = CategoryId(UUID(9L, n)), name = NotBlankTrimmedString.unsafe("Small $n"))
        }
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanId = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
