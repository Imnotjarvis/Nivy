package com.nivy.transactions

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.transactions.insights.LentSample
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/**
 * The value chart of Broker, an investment account in EUR, on November 24, 2026, at noon: its page's, and
 * the same asked for on its own.
 */
class AccountInvestmentDataTest {

    /** The money moved into Broker, and out of it below zero, by when. */
    private var moved = mapOf<Instant, Double>()

    /** The values entered, the oldest first. */
    private var values = listOf<AccountValue>()

    private val clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 24, 12, 0))
    private val periodState = PeriodState(clock)
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { balance(any(), any(), any()) } answers {
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            moved.filterKeys { it in dated }.values.sum()
        }
    }
    private val accountValueRepository = mockk<AccountValueRepository> {
        coEvery { findByAccount(Broker.id) } answers { values }
    }
    private val investmentData = AccountInvestmentData(
        periodState = periodState,
        accountTransactionsUseCase = mockk<AccountTransactionsUseCase> {
            coEvery { transactions(any(), any()) } returns emptyList()
        },
        accountBalanceUseCase = AccountBalanceUseCase(
            transactionRepository,
            accountValueRepository,
            clock,
            TestDispatchersProvider,
        ),
        accountValueRepository = accountValueRepository,
        timeProvider = clock,
        timeConverter = StandardTimeConverter(clock),
    )

    @Test
    fun `the page's chart has each month's end, from the first value's month to now`() = runTest {
        // given
        valuedSinceJune()

        // then
        pageChart() shouldBe listOf(
            point(June, value = 5_000.0, invested = 5_000.0),
            point(July, value = 5_240.0, invested = 5_000.0),
            point(August, value = 6_180.0, invested = 6_000.0),
            point(September, value = 5_910.0, invested = 6_000.0),
            point(October, value = 7_350.0, invested = 7_000.0),
            point(November, value = 7_820.0, invested = 7_000.0),
        )
    }

    @Test
    fun `a month without a value of its own has the last one, with the money moved in since`() = runTest {
        // given: 200 more in October, not valued again
        moved = mapOf(at("2026-09-05") to 1_000.0, at("2026-10-10") to 200.0)
        values = listOf(value(1_100.0, "2026-09-20"))

        // then
        pageChart() shouldBe listOf(
            point(September, value = 1_100.0, invested = 1_000.0),
            point(October, value = 1_300.0, invested = 1_200.0),
            point(November, value = 1_300.0, invested = 1_200.0),
        )
    }

    @Test
    fun `the cash a value has counts in it, and isn't invested`() = runTest {
        // given: 1,000 in, of which 300 bought what's now worth 330, and 700 left as cash
        moved = mapOf(at("2026-10-05") to 1_000.0)
        values = listOf(value(330.0, "2026-10-10", cash = 700.0))

        // then
        pageChart() shouldBe listOf(
            point(October, value = 1_030.0, invested = 300.0),
            point(November, value = 1_030.0, invested = 300.0),
        )
    }

    @Test
    fun `after a cash of 0, the money moved in each month is invested in that month`() = runTest {
        // given: 100 more in October and in November, neither valued again
        moved = mapOf(at("2026-09-05") to 1_000.0, at("2026-10-10") to 100.0, at("2026-11-10") to 100.0)
        values = listOf(value(1_050.0, "2026-09-20", cash = 0.0))

        // then
        pageChart() shouldBe listOf(
            point(September, value = 1_050.0, invested = 1_000.0),
            point(October, value = 1_150.0, invested = 1_100.0),
            point(November, value = 1_250.0, invested = 1_200.0),
        )
    }

    @Test
    fun `months starting on the 25th end on the 24th`() = runTest {
        // given: valued on the last day of the month that starts in August, and once in each of the next two
        periodState.setStartDayOfMonth(25)
        valuedSinceSeptember()

        // then
        pageChart() shouldBe listOf(
            point(August, value = 1_050.0, invested = 1_000.0),
            point(September, value = 1_100.0, invested = 1_000.0),
            point(October, value = 1_200.0, invested = 1_000.0),
        )
    }

    @Test
    fun `an account valued for longer has its last 12 months`() = runTest {
        // given
        moved = mapOf(at("2025-03-01") to 1_000.0)
        values = listOf(value(1_010.0, "2025-03-10"))

        // when
        val chart = pageChart()

        // then
        chart.map { it.month.monthValue } shouldBe listOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
        chart.map { it.value to it.invested }.toSet() shouldBe setOf(1_010.0 to 1_000.0)
    }

    @Test
    fun `without a value there's no chart`() = runTest {
        // given
        moved = mapOf(at("2026-06-10") to 5_000.0)

        // then
        pageChart() shouldBe emptyList()
        investmentData.valueChart(Broker, startDayOfMonth = 1) shouldBe emptyList()
    }

    @Test
    fun `asked for on its own, the chart is the page's, its months with their years`() = runTest {
        // given
        valuedSinceJune()

        // then
        investmentData.valueChart(Broker, startDayOfMonth = 1) shouldBe LentSample.BrokerMonths

        // given: valued since last year
        values = listOf(value(4_000.0, "2025-03-10")) + values

        // then
        val months = investmentData.valueChart(Broker, startDayOfMonth = 1).map { it.month }
        months.first() shouldBe YearMonth.of(2025, 12)
        months.last() shouldBe YearMonth.of(2026, 11)
        months.size shouldBe 12
    }

    @Test
    fun `asked for on its own, its months start on the day given, whatever the page's`() = runTest {
        // given
        valuedSinceSeptember()

        // then
        investmentData.valueChart(Broker, startDayOfMonth = 25) shouldBe listOf(
            MonthValue(YearMonth.of(2026, 8), value = 1_050.0, invested = 1_000.0),
            MonthValue(YearMonth.of(2026, 9), value = 1_100.0, invested = 1_000.0),
            MonthValue(YearMonth.of(2026, 10), value = 1_200.0, invested = 1_000.0),
        )
        pageChart() shouldBe listOf(
            point(September, value = 1_050.0, invested = 1_000.0),
            point(October, value = 1_100.0, invested = 1_000.0),
            point(November, value = 1_200.0, invested = 1_000.0),
        )
    }

    // 5,000 put in in June, 1,000 more in August and in October, and a value entered at the end of each month.
    private fun valuedSinceJune() {
        moved = mapOf(at("2026-06-10") to 5_000.0, at("2026-08-15") to 1_000.0, at("2026-10-20") to 1_000.0)
        values = listOf(
            value(5_000.0, "2026-06-28"),
            value(5_240.0, "2026-07-30"),
            value(6_180.0, "2026-08-29"),
            value(5_910.0, "2026-09-29"),
            value(7_350.0, "2026-10-30"),
            value(7_820.0, "2026-11-20"),
        )
    }

    // 1,000 put in, and valued on September 24, October 20 and November 2.
    private fun valuedSinceSeptember() {
        moved = mapOf(at("2026-09-05") to 1_000.0)
        values = listOf(value(1_050.0, "2026-09-24"), value(1_100.0, "2026-10-20"), value(1_200.0, "2026-11-02"))
    }

    private suspend fun pageChart(): List<ValuePoint> = investmentData.investmentData(
        account = Broker,
        balance = 7_820.0,
        gain = 820.0,
        cash = null,
    ).chart

    private fun point(month: Int, value: Double, invested: Double) =
        ValuePoint(Month.fromMonthValue(month), value = value, invested = invested)

    private fun value(amount: Double, day: String, cash: Double? = null) = AccountValue(
        id = AccountValueId(UUID.randomUUID()),
        account = Broker.id,
        time = at(day),
        value = NonNegativeDouble.unsafe(amount),
        cash = cash?.let(NonNegativeDouble::unsafe),
    )

    private companion object {
        const val June = 6
        const val July = 7
        const val August = 8
        const val September = 9
        const val October = 10
        const val November = 11

        val Broker = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Broker"),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.INVESTMENT,
            archived = false,
            orderNum = 0.0,
        )

        /** [day], at 10 in the morning. */
        fun at(day: String): Instant = Instant.parse("${day}T10:00:00Z")
    }
}
