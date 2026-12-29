package com.nivy.transactions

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
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.TransactionsEvent.OnDismissAccountModal
import com.nivy.transactions.TransactionsEvent.OnEditAccountClick
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCreditCard
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** The account's dialog on its page: what it opens on, and when it closes. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountDialogTest {
    // Writes nothing until a test says so.
    private val accountCreator = mockk<AccountCreator>(relaxed = true)
    private val open = OnEditAccountClick(adjustBalance = false)
    private val save = TransactionsEvent.EditAccount(Abroad, newBalance = null, creditCards = null)

    private val viewModel = TransactionsViewModel(
        accountRepository = mockk<AccountRepository> {
            coEvery { findById(Abroad.id) } returns Abroad
            coEvery { findAll() } returns listOf(Abroad)
        },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        periodState = PeriodState(PageSample.Today24),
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
        accountCreator = accountCreator,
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
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("USD")
        },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal(120)) }
        },
        accountIncomeExpenseUseCase = AccountIncomeExpenseUseCase(
            accountTransactionsUseCase = mockk(),
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = mockk(),
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findByAccount(Abroad.id) } returns listOf(Visa)
        },
        accountValueRepository = mockk(),
        deleteWithUndo = mockk(),
        timeProvider = PageSample.Today24,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        userWrites = mockk(),
        dispatchers = TestDispatchersProvider,
        nav = mockk(),
    )

    @Before
    fun setUp() {
        // start() runs in viewModelScope before runTest() sets its own main dispatcher.
        Dispatchers.setMain(Dispatchers.Unconfined)
        viewModel.start(TransactionsScreen(accountId = Abroad.id.value))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `it opens on the account's balance and its cards, on the number keys from the balance`() {
        listOf(true, false).forEach { adjustBalance ->
            // when
            viewModel.runTest(events = listOf(OnEditAccountClick(adjustBalance))) {
                // then
                accountModalData shouldBe AccountModalData(
                    account = Abroad,
                    baseCurrency = "USD",
                    balance = 120.0,
                    creditCards = listOf(Visa),
                    adjustBalanceMode = adjustBalance,
                    autoFocusKeyboard = false,
                    id = accountModalData!!.id,
                )
            }

            // when
            viewModel.runTest(events = listOf(OnDismissAccountModal)) {
                // then
                accountModalData shouldBe null
            }
        }
    }

    @Test
    fun `it stays open while the account isn't saved, and closes once it is`() {
        // given
        var dialog: AccountModalData? = null
        viewModel.runTest(events = listOf(open)) { dialog = accountModalData }

        // when: refused, or not written
        viewModel.runTest(events = listOf(save)) {
            // then
            accountModalData shouldBe dialog
        }

        // given
        coEvery { accountCreator.editAccount(any(), any(), any(), any()) } coAnswers {
            arg<suspend () -> Unit>(3)()
        }

        // when
        viewModel.runTest(events = listOf(save)) {
            // then
            accountModalData shouldBe null
        }
    }

    @Test
    fun `it saves once however often Save is tapped, and closes no dialog opened since`() {
        // given: the save ends once this completes
        val saved = CompletableDeferred<Unit>()
        coEvery { accountCreator.editAccount(any(), any(), any(), any()) } coAnswers {
            saved.await()
            arg<suspend () -> Unit>(3)()
        }

        // when: closed with × meanwhile, and opened again
        viewModel.runTest(events = listOf(open, save, save, OnDismissAccountModal, open, save)) {}
        runComposeTest(present = { viewModel.uiState() }, actions = { saved.complete(Unit) }) {
            // then
            accountModalData?.account shouldBe Abroad
        }
        coVerify(exactly = 1) { accountCreator.editAccount(any(), any(), any(), any()) }

        // when: saved, then tapped once more as it closes
        viewModel.runTest(events = listOf(save, save)) {
            // then
            accountModalData shouldBe null
        }
        coVerify(exactly = 2) { accountCreator.editAccount(any(), any(), any(), any()) }
    }

    private companion object {
        val Abroad = previewAccount("Savings abroad", color = Palette.Green, currency = "USD")
        val Visa = previewCreditCard("Visa", Abroad)
    }
}
