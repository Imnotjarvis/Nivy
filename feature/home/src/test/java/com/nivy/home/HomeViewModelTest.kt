package com.nivy.home

import android.database.sqlite.SQLiteFullException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withCompositionLocals
import arrow.core.right
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.design.system.colors.Palette
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.domain.usecase.planned.DueTransactionsInfo
import com.nivy.domain.usecase.planned.DueTransactionsInfoUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.NoTransferExchangeRate
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.domain.usecase.split.LeftADayUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletIncomeExpenseUseCase
import com.nivy.home.customerjourney.CustomerJourneyCardsProvider
import com.nivy.home.usecase.HistoryWithDateDividersUseCase
import com.nivy.navigation.Navigation
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class HomeViewModelTest : ComposeViewModelTest() {
    private val monthsTransactions = persistentListOf<TransactionHistoryItem>(
        TransactionHistoryDateDivider(date = LocalDate.of(2026, 11, 6), income = 0.0, expenses = 12.5),
    )
    private val monthsTotals = IncomeExpensePair(income = BigDecimal("100"), expense = BigDecimal("40"))

    // The balance reads every transaction there is: it comes when this completes.
    private val balance = CompletableDeferred<BigDecimal>()
    private val walletBalance = mockk<WalletBalanceUseCase> {
        coEvery { balance(any(), any()) } coAnswers { balance.await() }
    }
    private val syncExchangeRates = mockk<SyncExchangeRatesUseCase>(relaxed = true)
    private val dueTransactions = mockk<DueTransactionsUseCase>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val historyWithDateDividers = mockk<HistoryWithDateDividersUseCase> {
        coEvery { history(any(), any()) } returns monthsTransactions
    }

    private val dueTransactionsInfo = mockk<DueTransactionsInfoUseCase> {
        val nothingDue = DueTransactionsInfo(IncomeExpensePair.zero(), emptyList())
        coEvery { upcoming(any(), any()) } returns nothingDue
        coEvery { overdue(any(), any()) } returns nothingDue
    }

    // What's left a day in the running month.
    private val leftADayUseCase = mockk<LeftADayUseCase> {
        coEvery { leftADay(any(), any(), any(), any()) } returns LeftADay(34.72, lastDay = false)
    }

    // The day the current month is counted from: a test moves it on, as the app stays open.
    private var today = FixedTime.localDateNow()
    private val calendar = object : TimeProvider by FixedTime {
        override fun localDateNow() = today
    }
    private val periodState = PeriodState(calendar)

    // Whether amounts are hidden, as the settings keep it.
    private val hidden = MutableStateFlow(false)
    private val preferences = mockk<AppPreferences>(relaxed = true) {
        every { hideAmounts } returns hidden
        coEvery { setHideAmounts(any()) } answers { hidden.value = firstArg() }
    }

    private val cards = mockk<CustomerJourneyCardsProvider> { coEvery { loadCards() } returns emptyList() }

    // Whether an OpenRouter key is kept.
    private val insightsKey = MutableStateFlow(false)

    private val viewModel = HomeViewModel(
        periodState = periodState,
        mainScreenState = mockk(relaxed = true),
        nav = Navigation(),
        dueTransactionsUseCase = dueTransactions,
        customerJourneyLogic = cards,
        historyWithDateDividersUseCase = historyWithDateDividers,
        walletIncomeExpenseUseCase = mockk<WalletIncomeExpenseUseCase> {
            coEvery { incomeExpense(any(), any(), any()) } returns monthsTotals
        },
        walletBalanceUseCase = walletBalance,
        leftADayUseCase = leftADayUseCase,
        appPreferences = preferences,
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
        accountRepository = mockk { coEvery { findAll() } returns persistentListOf() },
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        dueTransactionsInfoUseCase = dueTransactionsInfo,
        transactionDao = mockk(relaxed = true),
        startDayOfMonthUseCase = mockk { coEvery { startDay() } returns 1 },
        timeProvider = calendar,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        syncExchangeRatesUseCase = syncExchangeRates,
        userWrites = UserWrites(toaster, saveHaptics),
        dispatchers = TestDispatchersProvider,
        insightsSettings = mockk { every { keyAdded } returns insightsKey },
    )

    @Test
    fun `the month's transactions and totals show before the balance is computed`() {
        viewModel.runTest {
            history shouldBe monthsTransactions
            historyLoaded shouldBe true
            stats shouldBe monthsTotals
            statsLoaded shouldBe true
            balanceLoaded shouldBe false
        }
    }

    @Test
    fun `the balance shows once computed`() {
        balance.complete(BigDecimal("1234.50"))

        viewModel.runTest {
            balance shouldBe BigDecimal("1234.50")
            balanceLoaded shouldBe true
        }
    }

    @Test
    fun `what's left a day in the running month comes with its totals, before its transactions`() {
        // given: the transactions don't come
        coEvery { historyWithDateDividers.history(any(), any()) } coAnswers { awaitCancellation() }
        val states = mutableListOf<HomeState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            leftADay shouldBe LeftADay(34.72, lastDay = false)
            historyLoaded shouldBe false
        }
        states.forEach { (it.leftADay != null) shouldBe it.statsLoaded }
        coVerify(exactly = 1) {
            leftADayUseCase.leftADay(
                startDayOfMonth = 1,
                accounts = emptyList(),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `what's upcoming comes with what's overdue, so that a payment moved from one to the other isn't in both`() {
        // given: what's overdue doesn't come
        val rent = previewTransaction(TransactionType.EXPENSE, previewAccount("Bank", Palette.Blue), 650.0)
        coEvery { dueTransactionsInfo.upcoming(any(), any()) } returns
            DueTransactionsInfo(IncomeExpensePair.zero(), listOf(rent))
        coEvery { dueTransactionsInfo.overdue(any(), any()) } coAnswers { awaitCancellation() }

        // when
        viewModel.runTest {
            // then
            upcoming.trns shouldBe emptyList()
        }
    }

    @Test
    fun `another month has nothing left a day to say, until the running one is back`() {
        balance.complete(BigDecimal("1234.50"))

        viewModel.runTest(events = listOf(HomeEvent.SelectNextMonth)) {
            period shouldBe December
            leftADay shouldBe null
        }
        viewModel.runTest(events = listOf(HomeEvent.SelectPreviousMonth)) {
            period shouldBe November
            leftADay shouldBe LeftADay(34.72, lastDay = false)
        }
    }

    @Test
    fun `the eye saves that amounts are hidden, then that they show again`() {
        // when
        viewModel.runTest(events = listOf(HomeEvent.HideAmounts(true))) {}

        // then
        hidden.value shouldBe true

        // when
        viewModel.runTest(events = listOf(HomeEvent.HideAmounts(false))) {}

        // then
        hidden.value shouldBe false
        coVerifyOrder {
            preferences.setHideAmounts(true)
            preferences.setHideAmounts(false)
        }
    }

    @Test
    fun `the eye on a phone that can't keep it says so, and the amounts stay as they were`() {
        coEvery { preferences.setHideAmounts(any()) } throws IOException("No space left on device")

        viewModel.runTest(events = listOf(HomeEvent.HideAmounts(true))) {}

        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        hidden.value shouldBe false
    }

    @Test
    fun `a card put away on a phone that can't keep it says so, and Home stays`() {
        coEvery { cards.dismissCard(any()) } throws IOException("No space left on device")

        viewModel.runTest(events = listOf(HomeEvent.DismissCustomerJourneyCard(mockk()))) {
            history shouldBe monthsTransactions
        }

        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
    }

    @Test
    fun `a payment the database refuses shows that it failed, and Home stays`() {
        coEvery { dueTransactions.pay(any()) } throws SQLiteFullException("database or disk is full")

        viewModel.runTest(events = listOf(HomeEvent.PayOrGetPlanned(DueRent))) {
            history shouldBe monthsTransactions
        }

        coVerify { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `a planned transfer without the rate it needs stays due, and the message asks for one`() {
        coEvery { dueTransactions.pay(any()) } throws
            NoTransferExchangeRate(from = AssetCode.EUR, to = AssetCode.unsafe("USD"))

        viewModel.runTest(events = listOf(HomeEvent.PayOrGetPlanned(DueRent))) {
            history shouldBe monthsTransactions
        }

        coVerify { toaster.show(R.string.msg_enter_exchange_rate) }
    }

    @Test
    fun `the phone clicks for a payment paid, not for one skipped`() {
        viewModel.runTest(events = listOf(HomeEvent.SkipPlanned(DueRent))) {}

        coVerify(exactly = 1) { dueTransactions.skip(listOf(DueRent)) }
        verify { saveHaptics wasNot Called }

        viewModel.runTest(events = listOf(HomeEvent.PayOrGetPlanned(DueRent))) {}

        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a period chosen for Home is the one the app's screens show`() {
        val january = TimePeriod(month = Month.monthsList()[0], year = 2027)

        viewModel.runTest(events = listOf(HomeEvent.SetPeriod(january))) {
            period shouldBe january
        }

        periodState.selected shouldBe january
    }

    @Test
    fun `the exchange rates don't sync while Home is loading`() {
        viewModel.runTest {
            balanceLoaded shouldBe false
        }

        coVerify(exactly = 0) { syncExchangeRates.syncIfDue(any()) }
    }

    @Test
    fun `the exchange rates sync, if due, once Home has loaded`() {
        balance.complete(BigDecimal("1234.50"))

        viewModel.runTest {
            balanceLoaded shouldBe true
        }

        coVerify(exactly = 1) { syncExchangeRates.syncIfDue(AssetCode.unsafe("EUR")) }
    }

    @Test
    fun `exchange rates downloaded once Home has loaded load it again, on the month it shows`() {
        // given: 1,000 dollars count as nothing until the download Home starts has saved their rate
        periodState.select(December)
        balance.complete(BigDecimal("100"))
        val download = CompletableDeferred<Unit>()
        var changes by mutableIntStateOf(0)
        coEvery { syncExchangeRates.syncIfDue(any()) } coAnswers {
            download.await()
            coEvery { walletBalance.balance(any(), any()) } returns BigDecimal("600")
            // From then on none is due.
            coEvery { syncExchangeRates.syncIfDue(any()) } returns Unit.right()
            changes++
            Unit.right()
        }

        // when
        runComposeTest(
            present = { withCompositionLocals(LocalOutsideChanges provides changes) { viewModel.uiState() } },
            actions = { download.complete(Unit) },
        ) {
            // then
            balance shouldBe BigDecimal("600")
            period shouldBe December
        }
    }

    @Test
    fun `a month chosen after another shows its own transactions, even when the other one's load ends last`() {
        // December's transactions come slowly: January is chosen, and comes, before they do.
        val december = CompletableDeferred<Unit>()
        coEvery { historyWithDateDividers.history(any(), any()) } coAnswers {
            val month = firstArg<ClosedTimeRange>().from.atZone(ZoneId.of("UTC")).toLocalDate()
            if (month.monthValue == 12) december.await()
            persistentListOf(TransactionHistoryDateDivider(date = month, income = 0.0, expenses = 1.0))
        }

        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                viewModel.onEvent(HomeEvent.SelectNextMonth)
                viewModel.onEvent(HomeEvent.SelectNextMonth)
                december.complete(Unit)
            },
        ) {
            period.month?.monthValue shouldBe 1
            history shouldBe persistentListOf(
                TransactionHistoryDateDivider(date = LocalDate.of(2027, 1, 1), income = 0.0, expenses = 1.0)
            )
        }
    }

    @Test
    fun `the content's period follows a month picked once its content is loaded`() {
        // December's transactions come after Home has shown it picked.
        balance.complete(BigDecimal("1234.50"))
        val december = CompletableDeferred<Unit>()
        coEvery { historyWithDateDividers.history(any(), any()) } coAnswers {
            val month = firstArg<ClosedTimeRange>().from.atZone(ZoneId.of("UTC")).toLocalDate()
            if (month.monthValue == 12) december.await()
            persistentListOf(TransactionHistoryDateDivider(date = month, income = 0.0, expenses = 1.0))
        }
        val states = mutableListOf<HomeState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(HomeEvent.SelectNextMonth)
                december.complete(Unit)
            },
        ) {
            // then
            contentPeriod shouldBe December
        }
        val picked = states.drop(states.indexOfFirst { it.period == December })
        val whole = picked.indexOfFirst { it.contentPeriod != null }
        picked.take(whole).forEach { it.contentPeriod shouldBe null }
        picked[whole] shouldBe states.last()
    }

    @Test
    fun `a month picked back before the other's content came is whole only once it's loaded again`() {
        // December's transactions don't come: November is picked again first.
        balance.complete(BigDecimal("1234.50"))
        val december = CompletableDeferred<Unit>()
        coEvery { historyWithDateDividers.history(any(), any()) } coAnswers {
            val month = firstArg<ClosedTimeRange>().from.atZone(ZoneId.of("UTC")).toLocalDate()
            if (month.monthValue == 12) december.await()
            persistentListOf(TransactionHistoryDateDivider(date = month, income = 0.0, expenses = 1.0))
        }
        val states = mutableListOf<HomeState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(HomeEvent.SelectNextMonth)
                viewModel.onEvent(HomeEvent.SelectPreviousMonth)
            },
        ) {
            // then
            contentPeriod shouldBe November
        }
        val picked = states.drop(states.indexOfFirst { it.period == December })
        val whole = picked.indexOfFirst { it.contentPeriod != null }
        picked.take(whole).forEach { it.contentPeriod shouldBe null }
        picked[whole] shouldBe states.last()
    }

    @Test
    fun `during the first load, the content's period follows the period at once`() {
        // The balance doesn't come: the first load doesn't end.
        val states = mutableListOf<HomeState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.onEvent(HomeEvent.SelectNextMonth) },
        ) {
            // then
            period shouldBe December
            balanceLoaded shouldBe false
        }
        states.forEach { it.contentPeriod shouldBe it.period }
    }

    @Test
    fun `back on the screen after the month changed elsewhere, what it holds isn't the month's`() {
        balance.complete(BigDecimal("1234.50"))
        viewModel.runTest { contentPeriod shouldBe November }
        val states = mutableListOf<HomeState>()

        // when
        periodState.select(December)
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            contentPeriod shouldBe December
        }
        states.first().contentPeriod shouldBe null
    }

    @Test
    fun `back on another day, Home moves on to the month that began, where none was picked`() {
        // given
        balance.complete(BigDecimal("1234.50"))

        // when
        withOutsideChange({ today = LocalDate.of(2026, 12, 1) }) {
            // then
            period shouldBe December
            contentPeriod shouldBe December
        }
    }

    @Test
    fun `back on another day, a month picked on Home stays, and loads again`() {
        // given
        balance.complete(BigDecimal("1234.50"))
        viewModel.runTest(events = listOf(HomeEvent.SelectPreviousMonth)) { period shouldBe October }

        // when
        withOutsideChange({ today = LocalDate.of(2026, 12, 1) }) {
            // then
            period shouldBe October
        }
        // November, October as it's picked, and October each time Home opens and is back.
        coVerify(exactly = 4) { historyWithDateDividers.history(any(), any()) }
    }

    @Test
    fun `a quick add added over Home shows on it`() {
        // given
        balance.complete(BigDecimal("1234.50"))
        val lunch = persistentListOf<TransactionHistoryItem>(
            TransactionHistoryDateDivider(date = LocalDate.of(2026, 11, 6), income = 0.0, expenses = 20.0),
        )

        // when
        withOutsideChange({ coEvery { historyWithDateDividers.history(any(), any()) } returns lunch }) {
            // then
            history shouldBe lunch
        }
    }

    // Home as it shows, then once [change] has happened outside it.
    private fun withOutsideChange(change: () -> Unit, verify: HomeState.() -> Unit) {
        var changes by mutableIntStateOf(0)
        runComposeTest(
            present = { withCompositionLocals(LocalOutsideChanges provides changes) { viewModel.uiState() } },
            actions = {
                change()
                changes++
            },
            verify = verify,
        )
    }

    @Test
    fun `back on the screen in the same month, what it holds is still the month's`() {
        balance.complete(BigDecimal("1234.50"))
        viewModel.runTest { contentPeriod shouldBe November }
        val states = mutableListOf<HomeState>()

        // when
        runComposeTest(present = { viewModel.uiState().also { states += it } }) {
            // then
            contentPeriod shouldBe November
        }
        states.first().contentPeriod shouldBe November
    }

    @Test
    fun `quick access has no Insights until an OpenRouter key is added`() {
        viewModel.runTest {
            insights shouldBe false
        }
    }

    @Test
    fun `quick access has Insights once an OpenRouter key is added`() {
        insightsKey.value = true

        viewModel.runTest {
            insights shouldBe true
        }
    }

    private companion object {
        // A planned payment due today.
        val DueRent = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Rent"),
            description = null,
            category = null,
            time = Instant.parse("2026-11-06T09:00:00Z"),
            settled = false,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanId = null,
                loanRecordId = null,
                purchaseDateTime = null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(800.0), AssetCode.unsafe("EUR")),
            account = AccountId(UUID.randomUUID()),
        )

        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        /** November 6, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 6, 12, 0))
    }
}
