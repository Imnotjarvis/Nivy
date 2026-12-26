package com.nivy.domain.usecase.split

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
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
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * What's left to spend a day in the running month, on November 15, 2026 unless another day, with a
 * salary of 1,500 a month unless another: 15 days are left after today.
 */
class LeftADayUseCaseTest {
    private val numbers = HomeNumbers()
    private val bank = runBlocking { numbers.account("Bank") }
    private var salary = 1_500.0
    private var fromIncome = false
    private var carrySince: YearMonth? = null

    private val transactions = spyk(numbers.transactions)
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { salaryFromIncome() } answers { fromIncome }
        coEvery { setAsideShare() } returns null
        coEvery { settings() } returns null
        coEvery { carrySince() } answers { carrySince }
    }

    @Test
    fun `what's left of the month's spending money goes over the days after today`() = runTest {
        // given: 300 spent this month, and 700 the month before
        spend("2026-10-31" to 700.0, "2026-11-02" to 200.0, "2026-11-15" to 100.0)

        // then: 1,200 over the 15 days to come
        leftADay() shouldBe LeftADay(amount = 80.0, lastDay = false)
    }

    @Test
    fun `what earlier months saved doesn't add to it, a cushion and not more to spend each day`() = runTest {
        // given: 1,400 not spent in October
        carrySince = October
        spend("2026-10-05" to 100.0, "2026-11-02" to 300.0)

        leftADay() shouldBe LeftADay(amount = 80.0, lastDay = false)
    }

    @Test
    fun `what earlier months went over takes from it in full`() = runTest {
        // given: 450 over in October, and 300 spent this month
        carrySince = October
        spend("2026-10-05" to 1_950.0, "2026-11-02" to 300.0)

        // then: 750 in all over the 15 days to come
        leftADay() shouldBe LeftADay(amount = 50.0, lastDay = false)
    }

    @Test
    fun `without carrying over, what earlier months went over isn't counted`() = runTest {
        spend("2026-10-05" to 1_950.0, "2026-11-02" to 300.0)

        leftADay() shouldBe LeftADay(amount = 80.0, lastDay = false)
    }

    @Test
    fun `once more was spent than there was, it's below zero`() = runTest {
        spend("2026-11-02" to 1_650.0)

        leftADay() shouldBe LeftADay(amount = -10.0, lastDay = false)
    }

    @Test
    fun `on the month's last day it's all that's left, for today`() = runTest {
        // given: 450 over in October, carried over
        carrySince = October
        spend("2026-10-05" to 1_950.0, "2026-11-02" to 300.0)

        // then
        leftADay(today = noon("2026-11-29")) shouldBe LeftADay(amount = 750.0, lastDay = false)
        leftADay(today = noon("2026-11-30")) shouldBe LeftADay(amount = 750.0, lastDay = true)
    }

    @Test
    fun `the running month is the one today is in, by the day months start on`() = runTest {
        // given: months from the 10th, November's to December 9th
        spend("2026-11-09" to 1_000.0, "2026-11-12" to 300.0)

        // then: on the 15th, 1,200 over the 24 days to come; on the 9th, October's last, its own 500
        leftADay(startDayOfMonth = 10) shouldBe LeftADay(amount = 50.0, lastDay = false)
        leftADay(today = noon("2026-11-09"), startDayOfMonth = 10) shouldBe LeftADay(amount = 500.0, lastDay = true)
    }

    @Test
    fun `with the salary taken from each month's income, it waits for this month's`() = runTest {
        // given
        fromIncome = true
        spend("2026-11-02" to 300.0)
        leftADay() shouldBe null

        // when: 1,800 planned for the 27th, as pay comes in
        numbers.planned(bank, TransactionType.INCOME, 1_800.0, due = Instant.parse("2026-11-27T12:00:00Z"))

        // then
        leftADay().shouldNotBeNull().amount shouldBe (100.0 plusOrMinus Cent)
    }

    @Test
    fun `without a salary there's nothing to say, and nothing is read`() = runTest {
        salary = 0.0
        spend("2026-11-02" to 300.0)

        leftADay() shouldBe null
        coVerify(exactly = 0) { transactions.findAllBetween(any(), any()) }
    }

    private suspend fun spend(vararg spent: Pair<String, Double>) {
        spent.forEach { (day, amount) -> numbers.expense(bank, amount, on = Instant.parse("${day}T12:00:00Z")) }
    }

    private suspend fun leftADay(
        today: FixedTimeProvider = noon("2026-11-15"),
        startDayOfMonth: Int = 1,
    ): LeftADay? {
        val monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = transactions,
            countedDueUseCase = numbers.countedDue,
            exchangeUseCase = numbers.exchange,
            appPreferences = appPreferences,
            timeProvider = today,
            timeConverter = timeConverter,
            dispatchers = TestDispatchersProvider,
        )
        return LeftADayUseCase(
            transactionRepository = transactions,
            monthSplitUseCase = monthSplitUseCase,
            carriedOverUseCase = CarriedOverUseCase(
                transactionRepository = transactions,
                monthSplitUseCase = monthSplitUseCase,
                appPreferences = appPreferences,
                timeConverter = timeConverter,
                dispatchers = TestDispatchersProvider,
            ),
            appPreferences = appPreferences,
            timeProvider = today,
            timeConverter = timeConverter,
            dispatchers = TestDispatchersProvider,
        ).leftADay(
            startDayOfMonth = startDayOfMonth,
            accounts = listOf(bank),
            categories = emptyList(),
            baseCurrency = Euros,
        )
    }

    private companion object {
        val October: YearMonth = YearMonth.of(2026, 10)

        fun noon(day: String) = FixedTimeProvider(LocalDateTime.parse("${day}T12:00:00"))
    }
}
