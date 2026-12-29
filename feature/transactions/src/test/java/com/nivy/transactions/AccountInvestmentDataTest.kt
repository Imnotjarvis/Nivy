package com.nivy.transactions

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.transactions.insights.LentSample
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID
import kotlin.math.abs

/**
 * Broker, an investment account in EUR, on November 24, 2026, at noon: its value month by month, as answers draw it,
 * and what its page shows.
 */
class AccountInvestmentDataTest {

    /** The money moved into Broker, and out of it below zero, by when. */
    private var moved = mapOf<Instant, Double>()

    /** The values entered, the oldest first. */
    private var values = listOf<AccountValue>()

    private val clock = FixedTimeProvider(LocalDateTime.of(2026, 11, 24, 12, 0))
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { balance(any(), any(), any()) } answers {
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            moved.filterKeys { it in dated }.values.sum()
        }
    }
    private val accountValueRepository = mockk<AccountValueRepository> {
        coEvery { findByAccount(Broker.id) } answers { values }
    }
    private val accountBalanceUseCase = AccountBalanceUseCase(
        transactionRepository,
        accountValueRepository,
        clock,
        TestDispatchersProvider,
    )
    private val investmentData = AccountInvestmentData(
        periodState = PeriodState(clock),
        accountTransactionsUseCase = mockk<AccountTransactionsUseCase> {
            coEvery { transactions(any(), any()) } answers {
                val range = secondArg<ClosedTimeRange>()
                moved.filterKeys { it in range.from..range.to }.map { (time, amount) -> transfer(time, amount) }
            }
        },
        accountBalanceUseCase = accountBalanceUseCase,
        accountValueRepository = accountValueRepository,
        timeProvider = clock,
        timeConverter = StandardTimeConverter(clock),
    )

    @Test
    fun `it has each month's end, from the first value's month to now`() = runTest {
        // given
        valuedSinceJune()

        // then
        months() shouldBe listOf(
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
        months() shouldBe listOf(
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
        months() shouldBe listOf(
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
        months() shouldBe listOf(
            point(September, value = 1_050.0, invested = 1_000.0),
            point(October, value = 1_150.0, invested = 1_100.0),
            point(November, value = 1_250.0, invested = 1_200.0),
        )
    }

    @Test
    fun `months starting on the 25th end on the 24th`() = runTest {
        // given: valued on the last day of the month that starts in August, and once in each of the next two
        valuedSinceSeptember()

        // then
        months(startDayOfMonth = 25) shouldBe listOf(
            point(August, value = 1_050.0, invested = 1_000.0),
            point(September, value = 1_100.0, invested = 1_000.0),
            point(October, value = 1_200.0, invested = 1_000.0),
        )
        months(startDayOfMonth = 1) shouldBe listOf(
            point(September, value = 1_050.0, invested = 1_000.0),
            point(October, value = 1_100.0, invested = 1_000.0),
            point(November, value = 1_200.0, invested = 1_000.0),
        )
    }

    @Test
    fun `an account valued for longer has its last 12 months`() = runTest {
        // given
        moved = mapOf(at("2025-03-01") to 1_000.0)
        values = listOf(value(1_010.0, "2025-03-10"))

        // when
        val chart = months()

        // then
        chart.map { it.month.monthValue } shouldBe listOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
        chart.map { it.value to it.invested }.toSet() shouldBe setOf(1_010.0 to 1_000.0)
    }

    @Test
    fun `without a value there's no chart`() = runTest {
        // given
        moved = mapOf(at("2026-06-10") to 5_000.0)

        // then
        months() shouldBe emptyList()
    }

    @Test
    fun `its months have their years`() = runTest {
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
    fun `what the page shows adds up to its balance, gain and cash, and to each value's`() = runTest {
        // given: 1,000 in, 300 of it cash at first; 200 more in October and 50 out in November, not valued since
        moved = mapOf(
            at("2025-03-01") to 1_000.0,
            at("2026-10-10") to 200.0,
            at("2026-11-10") to -50.0,
            // dated after now
            at("2026-12-10") to 400.0,
        )
        values = listOf(value(720.0, "2025-03-10", cash = 300.0), value(990.0, "2026-10-01", cash = 100.0))

        // when
        val page = page()

        // then
        val history = page.history.shouldNotBeNull()
        val balance = accountBalanceUseCase.balance(Broker)
        history.worthNow shouldBe balance.balance.toDouble()
        history.worthNow shouldBe 1_240.0
        history.gain(history.updates.last()) shouldBe page.gain
        history.cash(history.now) shouldBe page.cash
        history.invested(history.now) shouldBe page.invested
        page.invested shouldBe 900.0
        page.transfersIn shouldBe 2
        page.values shouldBe listOf(
            ValueEntry(values[1], invested = 900.0, since = at("2025-03-10"), moved = 0.0, change = 70.0),
            ValueEntry(values[0], invested = 700.0, since = null, moved = 0.0, change = 20.0),
        )
    }

    @Test
    fun `an account a year old has a return a year, and its years`() = runTest {
        // given: 1,000 in for a year and a half, with nothing told near the end of 2025
        moved = mapOf(at("2025-05-01") to 1_000.0)
        values = listOf(value(1_020.0, "2025-06-10"), value(1_100.0, "2026-11-01"))

        // when
        val page = page()

        // then: 10% in 549 days, as 6.55% a year
        page.yearly shouldBe (0.0654635 plusOrMinus 1e-6)
        page.years.single().run {
            first to last shouldBe (2025 to 2026)
            running shouldBe true
            yearly shouldBe true
            returned shouldBe page.yearly
            gained shouldBe 100.0
        }

        // given: only since this year
        values = values.take(1)

        // then
        page().yearly.shouldBeNull()
    }

    @Test
    fun `without a value there's no history, nor any return`() = runTest {
        // given
        moved = mapOf(at("2024-06-10") to 5_000.0)

        // then
        page().run {
            history.shouldBeNull()
            yearly.shouldBeNull()
            years shouldBe emptyList()
            values shouldBe emptyList()
            invested shouldBe 5_000.0
        }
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

    private suspend fun months(startDayOfMonth: Int = 1): List<MonthValue> =
        investmentData.valueChart(Broker, startDayOfMonth)

    // As the page asks for it, with the balance in its header.
    private suspend fun page(): InvestmentData {
        val balance = accountBalanceUseCase.balance(Broker)
        return investmentData.investmentData(
            account = Broker,
            balance = balance.balance.toDouble(),
            gain = balance.gain?.toDouble(),
            cash = balance.cash?.toDouble(),
        )
    }

    private fun point(month: Int, value: Double, invested: Double) =
        MonthValue(YearMonth.of(2026, month), value = value, invested = invested)

    // Into Broker from another account, or out of it below zero.
    private fun transfer(time: Instant, amount: Double): Transfer {
        val value = PositiveValue(PositiveDouble.unsafe(abs(amount)), Broker.asset)
        val (from, to) = if (amount > 0) Bank to Broker.id else Broker.id to Bank
        return Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = time,
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
            ),
            fromAccount = from,
            fromValue = value,
            toAccount = to,
            toValue = value,
        )
    }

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

        val Bank = AccountId(UUID.randomUUID())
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
