package com.nivy.transactions

import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.investment.ValueRange
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.io.IOException
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {

    private val bank = account("Bank", Eur)
    private val dollars = account("Dollars", Usd)
    private val bankPage = TransactionsScreen(accountId = bank.id.value)

    /** The bank's transactions in November, the month the page opens on: 50 came in and 30 went out. */
    private var accountTransactions = listOf<Transaction>(
        income(bank, 50.0, "2026-11-03T10:00:00Z"),
        expense(bank, settled = true, amount = 30.0),
    )

    /** The account's transactions in [range]: November's, or December's, when 70 came in and 30 went out. */
    private fun transactionsIn(range: ClosedTimeRange): List<Transaction> = when (range.from) {
        Instant.parse("2026-11-01T00:00:00Z") -> accountTransactions
        Instant.parse("2026-12-01T00:00:00Z") -> listOf(
            income(bank, 70.0, "2026-12-03T10:00:00Z"),
            expense(bank, settled = true, amount = 30.0, time = "2026-12-10T10:00:00Z"),
        )
        else -> emptyList()
    }

    private val accountRepository = mockk<AccountRepository> {
        coEvery { findById(bank.id) } returns bank
        coEvery { findById(dollars.id) } returns dollars
        coEvery { findAll() } returns listOf(bank, dollars)
    }
    private val accountTransactionsUseCase = mockk<AccountTransactionsUseCase> {
        coEvery { transactions(any(), any()) } answers { transactionsIn(secondArg()) }
    }
    private val shownInHistory = slot<List<Transaction>>()
    private val transactionsWithDateDividersUseCase = mockk<TransactionsWithDateDividersUseCase> {
        coEvery { withDateDividers(any(), capture(shownInHistory)) } returns emptyList()
    }
    private val accountCategoryDeletion = mockk<AccountCategoryDeletion>(relaxUnitFun = true)
    private val categoryPeriodLoader = mockk<CategoryPeriodLoader> {
        coEvery { forCategory(any(), any(), any(), any(), any()) } answers {
            firstArg<PageContent>().copy(category = secondArg())
        }
    }
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxUnitFun = true) {
        coEvery { pay(any()) } returns null
    }
    private val accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal(120)) }
    }
    private val periodState = PeriodState(FixedTime)
    private val categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() }
    private var transfersCounted = false
    private var chartExpanded = true
    private val appPreferences = mockk<AppPreferences>(relaxUnitFun = true) {
        coEvery { transfersAsIncomeExpense() } answers { transfersCounted }
        coEvery { periodChartExpanded() } answers { chartExpanded }
    }
    private val nav = mockk<Navigation>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val accountLogic = mockk<AccountTransactionsLogic> {
        coEvery { upcoming(any(), any()) } returns emptyList()
        coEvery { overdue(any(), any()) } returns emptyList()
        coEvery { total(any()) } answers {
            firstArg<List<Transaction>>().sumOf { (it as Expense).value.amount.value }
        }
    }
    private val nextDaysLoader = mockk<NextDaysLoader> {
        coEvery { load(any(), any()) } returns null
    }

    private val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)

    private val viewModel = TransactionsViewModel(
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        periodState = periodState,
        accountLogic = accountLogic,
        nextDaysLoader = nextDaysLoader,
        categoryPeriodLoader = categoryPeriodLoader,
        accountInvestmentData = mockk(relaxed = true),
        accountCategoryDeletion = accountCategoryDeletion,
        categoryCreator = mockk<CategoryCreator> {
            coEvery { editCategory(any(), any()) } coAnswers {
                coEvery { categoryRepository.findById(any()) } returns firstArg()
                secondArg<suspend (Category) -> Unit>().invoke(firstArg())
            }
        },
        accountCreator = mockk(relaxed = true),
        dueTransactionsUseCase = dueTransactionsUseCase,
        appPreferences = appPreferences,
        accountTransactionsUseCase = accountTransactionsUseCase,
        transactionsWithDateDividersUseCase = transactionsWithDateDividersUseCase,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
        accountBalanceUseCase = accountBalanceUseCase,
        accountIncomeExpenseUseCase = AccountIncomeExpenseUseCase(
            accountTransactionsUseCase = accountTransactionsUseCase,
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = mockk<ExchangeUseCase> {
            // 1 USD = 0.5 EUR
            coEvery { convert(any(), any()) } answers {
                Some(PositiveValue(PositiveDouble.unsafe(firstArg<PositiveValue>().amount.value / 2), Eur))
            }
        },
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findByAccount(any()) } returns emptyList()
        },
        accountValueRepository = mockk(relaxUnitFun = true),
        transactionRepository = mockk(),
        loanTransactionsUseCase = mockk(),
        deleteWithUndo = deleteWithUndo,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        userWrites = UserWrites(toaster, saveHaptics),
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
    fun `an account's page shows its balance and the month's income and expenses`() {
        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest {
            account shouldBe bank
            balance shouldBe 120.0
            income shouldBe 50.0
            expenses shouldBe 30.0
        }
    }

    @Test
    fun `an account's page reads its transactions in the period once, for its totals, history and chart`() {
        // when
        viewModel.start(bankPage)

        // then
        coVerify(exactly = 1) { accountTransactionsUseCase.transactions(bank.id.value, any()) }
    }

    @Test
    fun `an account in another currency also shows its balance in the base currency`() {
        // when
        viewModel.start(TransactionsScreen(accountId = dollars.id.value))

        // then
        viewModel.runTest {
            currency shouldBe "USD"
            balance shouldBe 120.0
            balanceBaseCurrency shouldBe 60.0
        }
    }

    @Test
    fun `an account in the base currency has no converted balance`() {
        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest {
            balanceBaseCurrency shouldBe null
        }
    }

    @Test
    fun `the history leaves out what isn't paid yet`() {
        // given
        val paid = expense(bank, settled = true)
        val due = expense(bank, settled = false)
        accountTransactions = listOf(paid, due)

        // when
        viewModel.start(bankPage)

        // then
        shownInHistory.captured shouldBe listOf(paid)
    }

    @Test
    fun `the next month's arrow shows the next month and its figures`() {
        // given
        viewModel.start(bankPage)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.NextMonth)) {
            // then
            period shouldBe TimePeriod(month = December, year = 2026)
            income shouldBe 70.0
        }
    }

    @Test
    fun `a month chosen after another shows its own figures, even when the other one's load ends last`() {
        // December's figures come slowly: January is chosen, and comes, before they do.
        val december = CompletableDeferred<Unit>()
        coEvery { accountTransactionsUseCase.transactions(any(), any()) } coAnswers {
            val range = secondArg<ClosedTimeRange>()
            if (range.from == Instant.parse("2026-12-01T00:00:00Z")) december.await()
            transactionsIn(range)
        }
        viewModel.start(bankPage)

        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                viewModel.onEvent(TransactionsEvent.NextMonth)
                viewModel.onEvent(TransactionsEvent.NextMonth)
                december.complete(Unit)
            },
        ) {
            period shouldBe TimePeriod(month = January, year = 2027)
            income shouldBe 0.0
        }
    }

    @Test
    fun `the content's period follows a month picked once its content is loaded`() {
        // December's figures come after the page has shown it picked.
        val december = CompletableDeferred<Unit>()
        coEvery { accountTransactionsUseCase.transactions(any(), any()) } coAnswers {
            val range = secondArg<ClosedTimeRange>()
            if (range.from == Instant.parse("2026-12-01T00:00:00Z")) december.await()
            transactionsIn(range)
        }
        viewModel.start(bankPage)
        val states = mutableListOf<TransactionsState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(TransactionsEvent.NextMonth)
                december.complete(Unit)
            },
        ) {
            // then
            contentPeriod shouldBe TimePeriod(month = December, year = 2026)
        }
        states.first { it.contentPeriod == TimePeriod(month = December, year = 2026) } shouldBe states.last()
    }

    @Test
    fun `a month picked back before the other's content came is there at once, as it was`() {
        // given: nothing more is read
        viewModel.start(bankPage)
        val left = mutableListOf<TransactionsState>()
        viewModel.runTest { left += this }
        coEvery { accountTransactionsUseCase.transactions(any(), any()) } coAnswers { awaitCancellation() }

        // when, then
        val nextAndBack = listOf(TransactionsEvent.NextMonth, TransactionsEvent.PreviousMonth)
        viewModel.runTest(events = nextAndBack) { this shouldBe left.single() }
    }

    @Test
    fun `a payment saved only once another page is open reads that one again, not its own over it`() {
        // given: the payment is saved once this completes
        val paid = CompletableDeferred<Unit>()
        coEvery { dueTransactionsUseCase.pay(any()) } coAnswers {
            paid.await()
            null
        }
        viewModel.start(bankPage)
        viewModel.onEvent(TransactionsEvent.PayOrGet(expense(bank, settled = false)))
        val dollarsPage = TransactionsScreen(accountId = dollars.id.value)
        viewModel.start(dollarsPage)

        // when, then
        runComposeTest(present = { viewModel.uiState(dollarsPage) }, actions = { paid.complete(Unit) }) {
            contentPeriod shouldBe TimePeriod(month = November, year = 2026)
            account shouldBe dollars
        }
        coVerify(exactly = 2) { accountBalanceUseCase.balance(dollars, any()) }
    }

    @Test
    fun `a category edited while its page is read again shows as it was edited`() {
        // given: the page is read again, with the category as it was, until this completes
        coEvery { categoryRepository.findById(Food.id) } returns Food
        val page = TransactionsScreen(categoryId = Food.id.value)
        viewModel.start(page)
        val read = CompletableDeferred<Unit>()
        coEvery { categoryPeriodLoader.forCategory(any(), any(), any(), any()) } coAnswers {
            read.await()
            firstArg<PageContent>().copy(category = secondArg())
        }
        viewModel.start(page)
        val groceries = Food.copy(name = NotBlankTrimmedString.unsafe("Groceries"))

        // when
        viewModel.onEvent(TransactionsEvent.EditCategory(groceries))
        read.complete(Unit)

        // then
        viewModel.runTest { category shouldBe groceries }
    }

    @Test
    fun `back on the screen after the month changed elsewhere, it's as it was left until the month's content comes`() {
        // given
        viewModel.start(bankPage)
        val left = mutableListOf<TransactionsState>()
        viewModel.runTest { left += this }
        val states = mutableListOf<TransactionsState>()

        // when
        periodState.select(TimePeriod(month = December, year = 2026))
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.start(bankPage) },
        ) {
            // then
            contentPeriod shouldBe TimePeriod(month = December, year = 2026)
            income shouldBe 70.0
        }
        states.first() shouldBe left.single()
        states.filter { it.contentPeriod != null }.distinct() shouldBe listOf(left.single(), states.last())
    }

    @Test
    fun `back on the screen in the same month, what it holds is still the month's`() {
        // given
        viewModel.start(bankPage)
        viewModel.runTest { contentPeriod shouldBe TimePeriod(month = November, year = 2026) }
        val states = mutableListOf<TransactionsState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.start(bankPage) },
        ) {
            // then
            contentPeriod shouldBe TimePeriod(month = November, year = 2026)
        }
        states.forEach { it.contentPeriod shouldBe TimePeriod(month = November, year = 2026) }
    }

    @Test
    fun `another page in the same month isn't whole until it's loaded`() {
        // given: the dollars' balance comes once this completes
        val dollarsBalance = CompletableDeferred<Unit>()
        coEvery { accountBalanceUseCase.balance(dollars, any()) } coAnswers {
            dollarsBalance.await()
            AccountBalanceDetails(firstArg(), BigDecimal(120))
        }
        viewModel.start(bankPage)
        viewModel.runTest { contentPeriod shouldBe TimePeriod(month = November, year = 2026) }

        // when
        runComposeTest(
            present = { viewModel.uiState() },
            actions = { viewModel.start(TransactionsScreen(accountId = dollars.id.value)) },
        ) {
            // then
            contentPeriod shouldBe null
        }
        runComposeTest(present = { viewModel.uiState() }, actions = { dollarsBalance.complete(Unit) }) {
            contentPeriod shouldBe TimePeriod(month = November, year = 2026)
            account shouldBe dollars
        }
    }

    @Test
    fun `a period chosen for a page is the one the app's screens show`() {
        // given
        viewModel.start(bankPage)
        val january = TimePeriod(month = January, year = 2027)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.SetPeriod(january))) {
            // then
            period shouldBe january
        }
        periodState.selected shouldBe january
    }

    @Test
    fun `the previous month's arrow goes back across a year`() {
        // given
        periodState.select(TimePeriod(month = January, year = 2027))
        viewModel.start(bankPage)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.PreviousMonth)) {
            // then
            period shouldBe TimePeriod(month = December, year = 2026)
            income shouldBe 70.0
        }
    }

    @Test
    fun `the arrows do nothing when the period isn't a month`() {
        // given
        val range = TimePeriod(
            fromToRange = FromToTimeRange(
                from = Instant.parse("2026-11-01T00:00:00Z"),
                to = Instant.parse("2026-11-10T00:00:00Z"),
            )
        )
        viewModel.start(bankPage, timePeriod = range)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.NextMonth)) {
            // then
            period shouldBe range
        }
    }

    @Test
    fun `a page whose account is gone goes back instead of loading`() {
        // given the account deleted on a page opened from this one, which went back here
        coEvery { accountRepository.findById(bank.id) } returns null

        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest { account shouldBe null }
        coVerify { nav.backFrom(bankPage) }
    }

    @Test
    fun `a page whose category is gone goes back instead of loading`() {
        // given
        val gone = CategoryId(UUID.randomUUID())
        val gonePage = TransactionsScreen(categoryId = gone.value)
        coEvery { categoryRepository.findById(gone) } returns null

        // when
        viewModel.start(gonePage)

        // then
        viewModel.runTest { category shouldBe null }
        coVerify { nav.backFrom(gonePage) }
    }

    @Test
    fun `deleting needs the page's exact name`() {
        // given
        viewModel.start(bankPage)

        viewModel.runTest(events = listOf(TransactionsEvent.UpdateAccountDeletionState("Ban"))) {
            enableDeletionButton shouldBe false
        }
        viewModel.runTest(events = listOf(TransactionsEvent.UpdateAccountDeletionState("Bank"))) {
            enableDeletionButton shouldBe true
        }
    }

    @Test
    fun `the question before deleting names the budgets that go too`() {
        // given
        val pets = mockk<Budget> { every { name } returns NotBlankTrimmedString.unsafe("Pets") }
        coEvery { accountCategoryDeletion.budgetsDeletedWith(account = bank.id, category = null) } returns listOf(pets)
        viewModel.start(bankPage)

        // when, then
        viewModel.runTest(events = listOf(TransactionsEvent.OnDeleteModalVisible(true))) {
            deleteModalVisible shouldBe true
            budgetsDeletedToo shouldBe listOf("Pets")
        }
        // Closing, it still names them.
        viewModel.runTest(events = listOf(TransactionsEvent.OnDeleteModalVisible(false))) {
            deleteModalVisible shouldBe false
            budgetsDeletedToo shouldBe listOf("Pets")
        }
    }

    @Test
    fun `deleting an account's page deletes the account, a category's the category`() {
        // given
        val categoryId = UUID.randomUUID()
        val categoryPage = TransactionsScreen(categoryId = categoryId)

        // when
        viewModel.onEvent(TransactionsEvent.Delete(bankPage))
        viewModel.onEvent(TransactionsEvent.Delete(categoryPage))

        // then
        coVerify(exactly = 1) { accountCategoryDeletion.deleteAccount(bank.id.value) }
        coVerify(exactly = 1) { accountCategoryDeletion.deleteCategory(categoryId) }
    }

    @Test
    fun `paying a due transaction pays it, then refreshes the page`() {
        // given
        val due = expense(bank, settled = false)
        viewModel.start(bankPage)

        // when
        viewModel.onEvent(TransactionsEvent.PayOrGet(due))

        // then
        coVerify(exactly = 1) { dueTransactionsUseCase.pay(due) }
        coVerify(exactly = 2) { accountBalanceUseCase.balance(bank, any()) }
    }

    @Test
    fun `the phone clicks for a due transaction paid and for a value saved`() {
        // given
        viewModel.start(bankPage)

        // when
        viewModel.onEvent(TransactionsEvent.PayOrGet(expense(bank, settled = false)))
        viewModel.onEvent(TransactionsEvent.SaveValue(worth(bank)))

        // then
        verify(exactly = 2) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `skipping a due transaction, and deleting a value or the account, is silent`() {
        // given
        val due = expense(bank, settled = false)
        val worth = worth(bank)
        viewModel.start(bankPage)

        // when
        viewModel.onEvent(TransactionsEvent.SkipTransaction(due))
        viewModel.onEvent(TransactionsEvent.DeleteValue(worth))
        viewModel.onEvent(TransactionsEvent.Delete(bankPage))

        // then
        coVerify(exactly = 1) { dueTransactionsUseCase.skip(listOf(due)) }
        coVerify(exactly = 1) { deleteWithUndo.accountValue(worth, bank.asset) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a category's page loads its own figures, or those Reports passed, without a period each time`() {
        // given
        coEvery { categoryRepository.findById(Food.id) } returns Food
        val fromReports = listOf<Transaction>(expense(bank, settled = true))
        val ofReports = TransactionsScreen(
            categoryId = Food.id.value,
            transactions = fromReports,
            withoutPeriod = true,
        )

        // when: opened, read again as after Undo, and once the category is edited
        viewModel.start(TransactionsScreen(categoryId = Food.id.value))
        viewModel.start(ofReports)
        viewModel.start(ofReports)
        viewModel.onEvent(TransactionsEvent.EditCategory(Food))
        viewModel.start(ofReports.copy(categoryId = null, unspecifiedCategory = true))

        // then
        coVerify(exactly = 1) { categoryPeriodLoader.forCategory(any(), Food, any(), given = emptyList()) }
        coVerify(exactly = 3) { categoryPeriodLoader.forCategory(any(), Food, any(), fromReports, true) }
        coVerify(exactly = 1) { categoryPeriodLoader.forCategory(any(), null, any(), fromReports, true) }
    }

    @Test
    fun `an account's page adds up what came into it and went out of it, to today`() {
        // given: it's November 15
        accountTransactions = listOf(
            income(bank, 100.0, "2026-11-03T10:00:00Z"),
            expense(bank, settled = true),
            transferIn(bank, dollars, 40.0, "2026-11-12T10:00:00Z"),
        )

        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest {
            val chart = periodChart!!
            chart.through shouldBe LocalDate.of(2026, 11, 15)
            chart.income!!.size shouldBe 15
            chart.income.last() shouldBe 100.0
            chart.expenses!!.last() shouldBe 10.0
        }
    }

    @Test
    fun `with transfers counted as income and expenses, a transfer in adds to what came in`() {
        // given
        transfersCounted = true
        accountTransactions = listOf(transferIn(bank, dollars, 40.0, "2026-11-12T10:00:00Z"))

        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest {
            periodChart!!.income!!.last() shouldBe 40.0
        }
    }

    @Test
    fun `the chart of the period opens, or stays folded, as it was last left`() {
        // given
        chartExpanded = false

        // when
        viewModel.start(bankPage)

        // then
        viewModel.runTest {
            periodChartExpanded shouldBe false
        }
        viewModel.runTest(events = listOf(TransactionsEvent.SetPeriodChartExpanded(true))) {
            periodChartExpanded shouldBe true
        }
        coVerify { appPreferences.setPeriodChartExpanded(true) }
    }

    @Test
    fun `the chart of the period folded on a phone that can't keep it says so, and opens again`() {
        // given
        coEvery { appPreferences.setPeriodChartExpanded(any()) } throws IOException("No space left on device")
        viewModel.start(bankPage)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.SetPeriodChartExpanded(false))) {
            // then
            periodChartExpanded shouldBe true
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
    }

    @Test
    fun `an account opened from a budget's page lists only the budget's expenses from it, in the budget's range`() {
        // given: food's budget over November 10 to 20; the bank paid for food and fuel, got income
        // and a transfer in then, and paid for food before
        val groceries = expense(bank, settled = true, amount = 25.0, time = "2026-11-12T10:00:00Z", category = Food.id)
        coEvery { accountTransactionsUseCase.transactions(bank.id.value, BudgetRange) } returns listOf(
            groceries,
            expense(bank, settled = true, amount = 40.0, time = "2026-11-13T10:00:00Z"),
            income(bank, 100.0, "2026-11-14T10:00:00Z"),
            transferIn(bank, dollars, 30.0, "2026-11-15T10:00:00Z"),
        )
        accountTransactions = listOf(expense(bank, settled = true, amount = 8.0, category = Food.id))
        // and has a bill due, which isn't something the budget spent
        val bill = expense(bank, settled = false, amount = 50.0, time = "2026-11-18T10:00:00Z", category = Food.id)
        coEvery { accountLogic.upcoming(bank, any()) } returns listOf(bill)
        val page = TransactionsScreen(accountId = bank.id.value, budgetPage = budgetPage(Food.id))

        // when
        viewModel.start(page)

        // then
        shownInHistory.captured shouldBe listOf(groceries)
        viewModel.runTest {
            income shouldBe 0.0
            expenses shouldBe 25.0
            upcoming shouldBe emptyList()
            upcomingExpenses shouldBe 0.0
        }
    }

    @Test
    fun `an account's page looks at its next days from the balance it shows, whatever the month`() {
        // given
        coEvery { nextDaysLoader.load(bank, 120.0) } returns NextDaysAhead

        // when: opened, then on to the next month
        viewModel.start(bankPage)

        // then
        viewModel.runTest(events = listOf(TransactionsEvent.NextMonth)) {
            nextDays shouldBe NextDaysAhead
        }
    }

    @Test
    fun `a budget's page and a category's don't look ahead`() {
        // given: the bank's page looked ahead
        coEvery { categoryRepository.findById(Food.id) } returns Food
        coEvery { nextDaysLoader.load(bank, any()) } returns NextDaysAhead
        val pages = listOf(
            TransactionsScreen(accountId = bank.id.value, budgetPage = budgetPage(Food.id)),
            TransactionsScreen(categoryId = Food.id.value),
        )

        pages.forEach { page ->
            runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(bankPage) }) {
                nextDays shouldBe NextDaysAhead
            }

            // when
            runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(page) }) {
                // then
                nextDays shouldBe null
            }
        }
        coVerify(exactly = 2) { nextDaysLoader.load(any(), any()) }
    }

    @Test
    fun `a category opened from a budget's page loads it over the budget's range`() {
        // given
        coEvery { categoryRepository.findById(Food.id) } returns Food
        val given = listOf<Transaction>(
            expense(bank, settled = true, time = "2026-11-12T10:00:00Z", category = Food.id),
        )
        val periods = mutableListOf<TimePeriod?>()
        coEvery { categoryPeriodLoader.forCategory(any(), any(), any(), given) } answers {
            firstArg<PageContent>().also { periods += it.period }
        }

        // when
        viewModel.start(TransactionsScreen(categoryId = Food.id.value, transactions = given, budgetPage = budgetPage()))
        viewModel.start(TransactionsScreen(unspecifiedCategory = true, transactions = given, budgetPage = budgetPage()))

        // then
        periods shouldBe listOf(BudgetPeriod, BudgetPeriod)
    }

    @Test
    fun `a page opened from a budget's page shows the budget's period and leaves the app's as it was`() {
        // given
        val pages = listOf(
            TransactionsScreen(accountId = bank.id.value, budgetPage = budgetPage(Food.id)),
            TransactionsScreen(
                unspecifiedCategory = true,
                transactions = listOf(expense(bank, settled = true)),
                budgetPage = budgetPage(),
            ),
        )

        pages.forEach { page ->
            runComposeTest(
                present = { viewModel.uiState() },
                // when: opened, and its arrows tapped
                actions = {
                    viewModel.start(page)
                    viewModel.onEvent(TransactionsEvent.NextMonth)
                    viewModel.onEvent(TransactionsEvent.PreviousMonth)
                },
            ) {
                // then
                period shouldBe BudgetPeriod
                contentPeriod shouldBe BudgetPeriod
                initWithTransactions shouldBe true
            }
            periodState.selected shouldBe TimePeriod(month = November, year = 2026)
        }
    }

    @Test
    fun `the range of an investment's graph, and all its values shown, are each page's own, and Back finds them`() {
        // given
        every { nav.isOpen(bankPage) } returns true
        val pages = mutableListOf<Triple<Account?, ValueRange, Boolean>>()

        // when: another account's page is opened from one, and left
        runComposeTest(
            present = {
                viewModel.uiState().also { pages += Triple(it.account, it.valueRange, it.allValuesShown) }
            },
            actions = {
                viewModel.start(bankPage)
                viewModel.onEvent(TransactionsEvent.SetValueRange(ValueRange.ThreeMonths))
                viewModel.onEvent(TransactionsEvent.ShowAllValues)
                viewModel.start(TransactionsScreen(accountId = dollars.id.value))
                viewModel.start(bankPage)
            },
        ) {
            // then
            pages.last() shouldBe Triple(bank, ValueRange.ThreeMonths, true)
            pages.filter { (account) -> account == dollars }.distinct() shouldBe
                listOf(Triple(dollars, ValueRange.All, false))
        }
    }

    @Test
    fun `dates picked for an investment's graph aren't the page's period nor the app's, and stay to be picked again`() {
        // given
        val lastDecember = TimePeriod(month = December, year = 2025)
        viewModel.start(bankPage)

        // when
        viewModel.runTest(events = listOf(TransactionsEvent.SetValueRange(ValueRange.Own(lastDecember)))) {
            // then
            valueRange shouldBe ValueRange.Own(lastDecember)
            valuePeriod shouldBe lastDecember
            period shouldBe TimePeriod(month = November, year = 2026)
        }
        periodState.selected shouldBe TimePeriod(month = November, year = 2026)

        // when: another range, then another month
        val yearAndNext = listOf(TransactionsEvent.SetValueRange(ValueRange.Year), TransactionsEvent.NextMonth)
        viewModel.runTest(events = yearAndNext) {
            // then
            valueRange shouldBe ValueRange.Year
            valuePeriod shouldBe lastDecember
            period shouldBe TimePeriod(month = December, year = 2026)
        }
    }
}

private val Eur = AssetCode.unsafe("EUR")
private val Usd = AssetCode.unsafe("USD")
private val November = Month.fromMonthValue(11)
private val December = Month.fromMonthValue(12)
private val January = Month.fromMonthValue(1)

private val Metadata = TransactionMetadata(
    recurringRuleId = null,
    paidForDateTime = null,
    loanRecordId = null,
    purchaseDateTime = null,
)

/** November 15, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

/** A budget's page over November 10 to 20, and the period it shows. */
private val BudgetRange = ClosedTimeRange(
    from = Instant.parse("2026-11-10T00:00:00Z"),
    to = Instant.parse("2026-11-20T23:59:59Z"),
)
private val BudgetPeriod = TimePeriod(fromToRange = FromToTimeRange(BudgetRange.from, BudgetRange.to))

/** The bank's next days: nothing moves it. */
private val NextDaysAhead = NextDays(
    currency = "EUR",
    today = LocalDate.of(2026, 11, 15),
    closes = List(NextDaysCount) { 120.0 }.toImmutableList(),
    scheduled = persistentListOf(),
    overdue = persistentListOf(),
)

private fun account(name: String, asset: AssetCode) = Account(
    id = AccountId(UUID.randomUUID()),
    name = NotBlankTrimmedString.unsafe(name),
    asset = asset,
    color = ColorInt(0),
    icon = null,
    includeInBalance = true,
    type = AccountType.BANK,
    archived = false,
    orderNum = 0.0,
)

private val Food = Category(
    id = CategoryId(UUID.randomUUID()),
    name = NotBlankTrimmedString.unsafe("Food"),
    color = ColorInt(0),
    icon = null,
    orderNum = 0.0,
)

private fun budgetPage(category: CategoryId? = null) = BudgetPage(
    budget = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        amount = PositiveDouble.unsafe(300.0),
        categories = listOfNotNull(category),
        accounts = emptyList(),
        orderNum = 0.0,
    ),
    range = BudgetRange,
)

private fun income(account: Account, amount: Double, time: String) = Income(
    id = TransactionId(UUID.randomUUID()),
    title = null,
    description = null,
    category = null,
    time = Instant.parse(time),
    settled = true,
    metadata = Metadata,
    value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
    account = account.id,
)

private fun transferIn(account: Account, from: Account, amount: Double, time: String) = Transfer(
    id = TransactionId(UUID.randomUUID()),
    title = null,
    description = null,
    category = null,
    time = Instant.parse(time),
    settled = true,
    metadata = Metadata,
    fromAccount = from.id,
    fromValue = PositiveValue(PositiveDouble.unsafe(amount * 2), from.asset),
    toAccount = account.id,
    toValue = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
)

private fun expense(
    account: Account,
    settled: Boolean,
    amount: Double = 10.0,
    time: String = "2026-11-10T10:00:00Z",
    category: CategoryId? = null,
) = Expense(
    id = TransactionId(UUID.randomUUID()),
    title = null,
    description = null,
    category = category,
    time = Instant.parse(time),
    settled = settled,
    metadata = Metadata,
    value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
    account = account.id,
)

private fun worth(account: Account) = AccountValue(
    id = AccountValueId(UUID.randomUUID()),
    account = account.id,
    time = FixedTime.utcNow(),
    value = NonNegativeDouble.unsafe(1_200.0),
    cash = null,
)
