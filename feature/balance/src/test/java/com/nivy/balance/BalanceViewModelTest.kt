package com.nivy.balance

import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.SimulatorScreen
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

class BalanceViewModelTest {

    private val periodState = PeriodState(FixedTime)
    private val nav = Navigation().apply { navigateTo(BalanceScreen) }

    private val monthDetailUseCase = mockk<MonthDetailUseCase> {
        coEvery { detail(any(), any(), any()) } returns EmptyMonth
    }

    private val viewModel = BalanceViewModel(
        periodState = periodState,
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
        },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balance("EUR") } returns BigDecimal(1_000)
        },
        monthDetailUseCase = monthDetailUseCase,
        nav = nav,
    )

    @Test
    fun `a period chosen for the Balance page is the one the app's screens show`() {
        val january = TimePeriod(month = Month.monthsList()[0], year = 2027)

        viewModel.runTest(events = listOf(BalanceEvent.OnSetPeriod(january))) {
            period shouldBe january
        }

        periodState.selected shouldBe january
    }

    @Test
    fun `opened for the first time, the page is whole only once its balance and its month are read`() {
        // given
        val states = mutableListOf<BalanceState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            contentPeriod shouldBe November
        }
        states.first().contentPeriod shouldBe null
        states.forEach { (it.contentPeriod != null) shouldBe (it.detail == EmptyMonth) }
        states.forEach { it.currentBalance shouldBe if (it.detail == null) 0.0 else 1_000.0 }
    }

    @Test
    fun `the content's period follows a month picked only once its content is loaded`() {
        // December's detail comes after the screen has shown it picked.
        val december = CompletableDeferred<Unit>()
        coEvery { monthDetailUseCase.detail(any(), any(), any()) } coAnswers {
            if (firstArg<TimePeriod>() == December) {
                december.await()
                DecemberDetail
            } else {
                NovemberDetail
            }
        }
        val states = mutableListOf<BalanceState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BalanceEvent.OnNextMonth)
                december.complete(Unit)
            },
        ) {
            // then
            contentPeriod shouldBe December
        }
        val picked = states.filter { it.period == December }
        val whole = picked.indexOfFirst { it.contentPeriod != null }
        picked.take(whole).forEach { it.contentPeriod shouldBe null }
        picked[whole].contentPeriod shouldBe December
        picked[whole].detail shouldBe DecemberDetail
    }

    @Test
    fun `the same month loading again keeps its detail`() {
        // The month's detail comes again only after the screen has asked for it.
        var loads = 0
        val again = CompletableDeferred<Unit>()
        coEvery { monthDetailUseCase.detail(any(), any(), any()) } coAnswers {
            if (loads++ > 0) again.await()
            NovemberDetail
        }
        val states = mutableListOf<BalanceState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BalanceEvent.OnSetPeriod(November))
                again.complete(Unit)
            },
        ) {
            // then
            detail shouldBe NovemberDetail
        }
        loads shouldBe 2
        states.drop(states.indexOfFirst { it.detail != null }).forEach { it.detail shouldNotBe null }
    }

    @Test
    fun `back on the screen after the month changed elsewhere, what it holds isn't the month's`() {
        viewModel.runTest { contentPeriod shouldBe November }
        val states = mutableListOf<BalanceState>()

        // when
        periodState.select(December)
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            contentPeriod shouldBe December
        }
        states.first().contentPeriod shouldBe null
    }

    @Test
    fun `back on the screen in the same month, what it holds is still the month's`() {
        viewModel.runTest { contentPeriod shouldBe November }
        val states = mutableListOf<BalanceState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            contentPeriod shouldBe November
        }
        states.first().contentPeriod shouldBe November
    }

    @Test
    fun `back from a page opened from the screen, the day picked is still marked`() {
        viewModel.runTest(events = listOf(BalanceEvent.OnPick(FifthOfNovember))) {
            picked shouldBe FifthOfNovember
            // The screen goes as the day's transactions open over it.
            nav.navigateTo(Covering)
        }

        // when
        nav.back()

        // then
        viewModel.runTest { picked shouldBe FifthOfNovember }
    }

    @Test
    fun `left, the screen marks no day the next time`() {
        // given the screen left by going back to Home
        nav.resetBackStack()
        nav.navigateTo(MainScreen)
        nav.navigateTo(BalanceScreen)
        viewModel.runTest(events = listOf(BalanceEvent.OnPick(FifthOfNovember))) {
            picked shouldBe FifthOfNovember
            nav.back()
        }

        // then
        viewModel.runTest { picked shouldBe null }
    }

    @Test
    fun `another month marks none of its days`() {
        viewModel.runTest(events = listOf(BalanceEvent.OnPick(FifthOfNovember), BalanceEvent.OnNextMonth)) {
            contentPeriod shouldBe December
            picked shouldBe null
        }
    }

    private companion object {
        val FifthOfNovember: LocalDate = LocalDate.of(2026, 11, 5)

        // Any page over the screen.
        val Covering = SimulatorScreen()

        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        // Each month's detail, told apart by how the balance moved.
        val NovemberDetail = EmptyMonth.copy(sinceStart = 120.0)
        val DecemberDetail = EmptyMonth.copy(sinceStart = -45.0)

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
