package com.nivy.domain.usecase.split

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.wallet.domain.pure.split.Cent
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

/**
 * What the months carried over didn't spend, each split from its own transactions, with 1,000 of
 * spending money a month: the salary, nothing else taken out of it.
 */
class CarriedOverUseCaseTest {
    private val numbers = HomeNumbers()
    private val bank = runBlocking { numbers.account("Bank") }
    private var carrySince: YearMonth? = null
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } returns 1_000.0
        coEvery { salaryFromIncome() } returns false
        coEvery { setAsideShare() } returns null
        coEvery { settings() } returns null
        coEvery { carrySince() } answers { carrySince }
    }
    private val monthSplitUseCase = spyk(
        MonthSplitUseCase(
            transactionRepository = numbers.transactions,
            countedDueUseCase = numbers.countedDue,
            exchangeUseCase = numbers.exchange,
            appPreferences = appPreferences,
            timeProvider = Today,
            timeConverter = timeConverter,
            dispatchers = TestDispatchersProvider,
        )
    )
    private val useCase = CarriedOverUseCase(
        transactionRepository = numbers.transactions,
        monthSplitUseCase = monthSplitUseCase,
        appPreferences = appPreferences,
        timeConverter = timeConverter,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `what the months carried over didn't spend is each one's left added up, one over taking from it`() = runTest {
        // given: 1,200 spent in July, and November running
        spend(
            "2026-06-03" to 640.0,
            "2026-07-10" to 1_200.0,
            "2026-08-12" to 700.0,
            "2026-09-20" to 900.0,
            "2026-10-05" to 650.0,
            "2026-11-04" to 219.2,
        )

        // when: from June up to November
        val carried = carried(since = June, until = November).shouldNotBeNull()

        // then: 360, -200, 300, 100 and 350; November isn't counted
        carried.amount shouldBe (910.0 plusOrMinus Cent)
        carried.first shouldBe June
    }

    @Test
    fun `gone over by more than the others kept, what's carried is below zero`() = runTest {
        spend("2026-09-20" to 1_600.0, "2026-10-05" to 900.0)

        carried(since = September, until = November) shouldBe Carried(-500.0, September)
    }

    @Test
    fun `a month's first and last moments are its own`() = runTest {
        // given: 100 spent as October starts and 200 as it ends, and as much a second before and after
        spend(
            "2026-09-30T23:59:59Z" to 100.0,
            "2026-10-01T00:00:00Z" to 100.0,
            "2026-10-31T23:59:59.999Z" to 200.0,
            "2026-11-01T00:00:00Z" to 200.0,
        )

        carried(since = October, until = November) shouldBe Carried(700.0, October)
    }

    @Test
    fun `the months carried over follow the day they start on, and stop where the running one starts`() = runTest {
        // given: months from the 10th, September's to October 9th and October's to November 9th
        spend("2026-09-12" to 100.0, "2026-10-09" to 30.0, "2026-11-05" to 50.0, "2026-11-12" to 400.0)

        // when: November's month runs, from the 10th
        val both = carried(since = September, until = November, startDayOfMonth = 10)
        val last = carried(since = October, until = November, startDayOfMonth = 10)

        // then: what's left of 1,000 each, less the 130 of the one and the 50 of the other
        both shouldBe Carried(1_820.0, September)
        last shouldBe Carried(950.0, October)
    }

    @Test
    fun `carrying over never starts before the first recorded month`() = runTest {
        // given: the first transaction paid in October, a fixed salary every month before it too
        spend("2026-10-05" to 650.0)

        // when: from June up to November
        val carried = carried(since = June, until = November)

        // then: October alone, its 1,000 less the 650 spent
        carried shouldBe Carried(350.0, October)
    }

    @Test
    fun `from the month carrying stops at or a later one, nothing is carried, and no month is split`() = runTest {
        spend("2026-06-03" to 640.0, "2026-11-04" to 219.2)

        carried(since = November, until = November) shouldBe null
        carried(since = YearMonth.of(2026, 12), until = November) shouldBe null
        coVerify(exactly = 0) { monthSplitUseCase.splits(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `without a transaction before the running month nothing is carried, and no month is split`() = runTest {
        carried(since = June, until = November) shouldBe null

        spend("2026-11-03" to 20.0)
        carried(since = June, until = November) shouldBe null
        coVerify(exactly = 0) { monthSplitUseCase.splits(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `into the running month it carries from the month picked in Budgets`() = runTest {
        // given: 100 over in September, 350 kept in October
        spend("2026-09-20" to 1_100.0, "2026-10-05" to 650.0)

        // then
        carrySince = September
        carriedInto(November) shouldBe Carried(250.0, September)
        carrySince = October
        carriedInto(November) shouldBe Carried(350.0, October)
    }

    @Test
    fun `with no month picked nothing is carried, and no month is split`() = runTest {
        spend("2026-09-20" to 1_100.0, "2026-10-05" to 650.0)

        carriedInto(November) shouldBe null
        coVerify(exactly = 0) { monthSplitUseCase.splits(any(), any(), any(), any(), any()) }
    }

    // Each amount spent by choice at noon of its day, or at its moment.
    private suspend fun spend(vararg spent: Pair<String, Double>) {
        spent.forEach { (at, amount) ->
            numbers.expense(bank, amount, on = Instant.parse(if ('T' in at) at else "${at}T12:00:00Z"))
        }
    }

    private suspend fun carried(since: YearMonth, until: YearMonth, startDayOfMonth: Int = 1) = useCase.carried(
        since = since,
        until = until,
        startDayOfMonth = startDayOfMonth,
        accounts = listOf(bank),
        categories = emptyList(),
        baseCurrency = Euros,
    )

    private suspend fun carriedInto(running: YearMonth) = useCase.carriedInto(
        running = running,
        startDayOfMonth = 1,
        accounts = listOf(bank),
        categories = emptyList(),
        baseCurrency = Euros,
    )

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)
        val September: YearMonth = YearMonth.of(2026, 9)
        val October: YearMonth = YearMonth.of(2026, 10)
        val November: YearMonth = YearMonth.of(2026, 11)
    }
}
