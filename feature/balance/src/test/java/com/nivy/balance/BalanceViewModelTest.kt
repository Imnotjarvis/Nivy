package com.nivy.balance

import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.SimulatorScreen
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.utils.ioThread
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class BalanceViewModelTest {

    // 1,000 now; by the end of November, a card purchase of 300 is charged, and 100 more is due.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balance(any(), isNull()) } returns BigDecimal(1_000)
        coEvery { balance(any(), isNull(inverse = true)) } returns BigDecimal(700)
    }

    private val periodState = PeriodState(FixedTime)
    private val nav = Navigation().apply { navigateTo(BalanceScreen) }

    private val monthDetailUseCase = mockk<MonthDetailUseCase> {
        coEvery { detail(any(), any(), any()) } returns MonthDetail.Empty
    }

    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase> {
        coEvery { dueBalance(any(), any()) } returns -100.0
    }

    private val viewModel = BalanceViewModel(
        dueTransactionsUseCase = dueTransactionsUseCase,
        periodState = periodState,
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
        },
        walletBalanceUseCase = walletBalanceUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        monthDetailUseCase = monthDetailUseCase,
        nav = nav,
    )

    @Before
    fun setUp() {
        mockkStatic("com.nivy.wallet.utils.MVVMExtKt")
        coEvery { ioThread<Any?>(any()) } coAnswers { firstArg<suspend () -> Any?>().invoke() }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `the balance after planned payments counts the card purchases charged by the period's end`() {
        viewModel.runTest {
            currentBalance shouldBe 1_000.0
            plannedPaymentsAmount shouldBe -400.0
            balanceAfterPlannedPayments shouldBe 600.0
        }
    }

    @Test
    fun `the planned payments are counted to the period's last day, which the screen names`() {
        viewModel.runTest {
            plannedBy shouldBe LocalDate.of(2026, 11, 30)
        }
    }

    @Test
    fun `a range with only a first day is planned by today, or by that day when it's still to come`() {
        viewModel.runTest(events = listOf(BalanceEvent.OnSetPeriod(from("2026-10-05T00:00:00Z")))) {
            plannedBy shouldBe LocalDate.of(2026, 11, 15)
        }
        coVerify {
            dueTransactionsUseCase.dueBalance(
                Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2026-11-15T23:59:59.999999999Z"),
            )
        }

        viewModel.runTest(events = listOf(BalanceEvent.OnSetPeriod(from("2026-12-10T00:00:00Z")))) {
            plannedBy shouldBe LocalDate.of(2026, 12, 10)
        }
        coVerify {
            dueTransactionsUseCase.dueBalance(
                Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2026-12-10T23:59:59.999999999Z"),
            )
        }
    }

    @Test
    fun `a period chosen for the Balance page is the one the app's screens show`() {
        val january = TimePeriod(month = Month.monthsList()[0], year = 2027)

        viewModel.runTest(events = listOf(BalanceEvent.OnSetPeriod(january))) {
            period shouldBe january
        }

        periodState.selected shouldBe january
    }

    @Test
    fun `the month in detail loads under the balances`() {
        viewModel.runTest {
            detail shouldBe MonthDetail.Empty
        }
    }

    @Test
    fun `a period that has ended adds no charges to come`() {
        viewModel.runTest(events = listOf(BalanceEvent.OnPreviousMonth)) {
            plannedPaymentsAmount shouldBe -100.0
            balanceAfterPlannedPayments shouldBe 900.0
            plannedBy shouldBe LocalDate.of(2026, 10, 31)
        }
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

    private fun from(first: String) =
        TimePeriod(fromToRange = FromToTimeRange(from = Instant.parse(first), to = null))

    private companion object {
        val FifthOfNovember: LocalDate = LocalDate.of(2026, 11, 5)

        // Any page over the screen.
        val Covering = SimulatorScreen()

        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        // Each month's detail, told apart by how the balance moved.
        val NovemberDetail = MonthDetail.Empty.copy(sinceStart = 120.0)
        val DecemberDetail = MonthDetail.Empty.copy(sinceStart = -45.0)

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
