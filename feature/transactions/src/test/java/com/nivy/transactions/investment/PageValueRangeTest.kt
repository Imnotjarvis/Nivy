package com.nivy.transactions.investment

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.AccountTransactionsLogic
import com.nivy.transactions.NextDaysLoader
import com.nivy.transactions.PageSample
import com.nivy.transactions.TransactionsEvent.NextMonth
import com.nivy.transactions.TransactionsEvent.SetValueRange
import com.nivy.transactions.TransactionsState
import com.nivy.transactions.TransactionsViewModel
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.util.UUID

/** The range of an investment's graph: its page's own, apart from the period the app's screens show. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageValueRangeTest {
    private val periodState = PeriodState(PageSample.Today24)
    private val nav = mockk<Navigation>(relaxed = true)
    private val broker = TransactionsScreen(accountId = Broker.id.value)
    private val pension = TransactionsScreen(accountId = Pension.id.value)

    private val viewModel = TransactionsViewModel(
        accountRepository = mockk<AccountRepository> {
            coEvery { findById(Broker.id) } returns Broker
            coEvery { findById(Pension.id) } returns Pension
            coEvery { findAll() } returns listOf(Broker, Pension)
        },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        periodState = periodState,
        accountLogic = mockk<AccountTransactionsLogic> {
            coEvery { upcoming(any(), any()) } returns emptyList()
            coEvery { overdue(any(), any()) } returns emptyList()
            coEvery { total(any()) } returns 0.0
        },
        nextDaysLoader = mockk<NextDaysLoader> { coEvery { load(any(), any()) } returns null },
        categoryPeriodLoader = mockk(),
        accountInvestmentData = mockk(),
        accountCategoryDeletion = mockk(),
        categoryCreator = mockk(),
        accountCreator = mockk(),
        dueTransactionsUseCase = mockk(),
        appPreferences = mockk<AppPreferences> {
            coEvery { transfersAsIncomeExpense() } returns false
            coEvery { periodChartExpanded() } returns true
        },
        accountTransactionsUseCase = mockk<AccountTransactionsUseCase> {
            coEvery { transactions(any(), any()) } returns emptyList()
        },
        transactionsWithDateDividersUseCase = mockk(relaxed = true),
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
        },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal(120)) }
        },
        accountIncomeExpenseUseCase = AccountIncomeExpenseUseCase(
            accountTransactionsUseCase = mockk(),
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = mockk(),
        creditCardRepository = mockk<CreditCardRepository> { coEvery { findByAccount(any()) } returns emptyList() },
        accountValueRepository = mockk(),
        transactionRepository = mockk(),
        loanTransactionsUseCase = mockk(),
        deleteWithUndo = mockk(),
        timeProvider = PageSample.Today24,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        userWrites = mockk(),
        dispatchers = TestDispatchersProvider,
        nav = nav,
    )

    @Before
    fun setUp() {
        // start() runs in viewModelScope before runTest() sets its own main dispatcher.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `it's each page's own, and Back finds it`() {
        // given
        every { nav.isOpen(broker) } returns true
        val states = mutableListOf<TransactionsState>()

        // when: another account's page is opened from one, and left
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.start(broker)
                viewModel.onEvent(SetValueRange(ValueRange.ThreeMonths))
                viewModel.start(pension)
                viewModel.onEvent(SetValueRange(ValueRange.Own(LastDecember)))
                viewModel.start(broker)
            },
        ) {
            // then
            account shouldBe Broker
            valueRange shouldBe ValueRange.ThreeMonths
            valuePeriod shouldBe null
        }
        states.filter { it.account != null }.map { it.account to it.valueRange }.distinct() shouldBe listOf(
            Broker to ValueRange.All,
            Broker to ValueRange.ThreeMonths,
            Pension to ValueRange.All,
            Pension to ValueRange.Own(LastDecember),
        )
    }

    @Test
    fun `dates picked for it aren't the page's period nor the app's, and are there to be picked again`() {
        // given
        viewModel.start(broker)

        // when
        viewModel.runTest(events = listOf(SetValueRange(ValueRange.Own(LastDecember)))) {
            // then
            valueRange shouldBe ValueRange.Own(LastDecember)
            valuePeriod shouldBe LastDecember
            period shouldBe PageSample.November
        }
        periodState.selected shouldBe PageSample.November

        // when: another range, then another month
        viewModel.runTest(events = listOf(SetValueRange(ValueRange.Year), NextMonth)) {
            // then
            valueRange shouldBe ValueRange.Year
            valuePeriod shouldBe LastDecember
            period shouldBe TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        }
    }

    private companion object {
        val Broker = previewAccount("Broker", color = Palette.Purple1, currency = "EUR", id = UUID(0, 40))
        val Pension = previewAccount("Pension", color = Palette.Green, currency = "EUR", id = UUID(0, 41))
        val LastDecember = TimePeriod(month = Month.fromMonthValue(12), year = 2025)
    }
}
