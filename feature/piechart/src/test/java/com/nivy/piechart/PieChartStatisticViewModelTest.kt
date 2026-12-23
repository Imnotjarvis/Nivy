package com.nivy.piechart

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.piechart.usecase.PieChartData
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.utils.ioThread
import io.kotest.matchers.shouldBe
import io.mockk.MockKMatcherScope
import io.mockk.coEvery
import io.mockk.Runs
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class PieChartStatisticViewModelTest {

    private val bank = AccountId(UUID.randomUUID())
    private val groceries = CategoryId(UUID.randomUUID())
    private val rent = CategoryId(UUID.randomUUID())

    private val lunch = expense(25.0, "2026-11-03T12:00:00Z", groceries)
    private val dinner = expense(40.0, "2026-11-05T20:00:00Z", groceries)
    private var stored = listOf<Transaction>(lunch, dinner)

    private val november = ClosedTimeRange(
        from = Instant.parse("2026-11-01T00:00:00Z"),
        to = Instant.parse("2026-11-30T23:59:59Z"),
    )
    private val food = PieChartStatisticScreen(
        type = TransactionType.EXPENSE,
        budgetPage = BudgetPage(budget = budget("Food", listOf(groceries)), month = "November 2026", range = november),
    )

    private val pieChartUseCase = mockk<PieChartUseCase> {
        coEvery { pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            PieChartData(totalAmount = 0.0, categoryAmounts = persistentListOf())
    }
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers { stored }
        coEvery { findByIds(any()) } answers { stored.filter { it.id in firstArg<List<TransactionId>>() } }
    }
    private val appPreferences = mockk<AppPreferences> {
        coEvery { transfersAsIncomeExpense() } returns false
        coEvery { pieChartByAccount() } returns false
        coEvery { setPieChartByAccount(any()) } just Runs
    }
    private val periodState = PeriodState(FixedTime)
    private val viewModel = PieChartStatisticViewModel(
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
        periodState = periodState,
        pieChartUseCase = pieChartUseCase,
        appPreferences = appPreferences,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        accountRepository = mockk { coEvery { findAll() } returns listOf(account(bank)) },
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        // The list under the chart: its rows, without the days' headers.
        transactionsWithDateDividersUseCase = mockk {
            coEvery { withDateDividers(any(), any()) } answers {
                secondArg<List<Transaction>>().map { TransactionHistoryEntry(it) }
            }
        },
        features = mockk(relaxed = true),
        transactionRepository = transactionRepository,
        dispatchers = TestDispatchersProvider,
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
    fun `a budget's page shows its expenses as they are now, without one deleted since`() {
        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(food))) {
            history shouldBe listOf(lunch, dinner).map { TransactionHistoryEntry(it) }
        }

        // The dinner is deleted from the page; back on it, the page shows again.
        stored = listOf(lunch)

        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(food))) {
            history shouldBe listOf(lunch).map { TransactionHistoryEntry(it) }
        }
    }

    @Test
    fun `a budget's page lists only the budget's expenses, of its month`() {
        stored = listOf(lunch, expense(800.0, "2026-11-01T09:00:00Z", rent))

        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(food))) {
            history shouldBe listOf(lunch).map { TransactionHistoryEntry(it) }
        }
        coVerify { transactionRepository.findAllBetween(november.from, november.to) }
    }

    @Test
    fun `a month chosen after another stays chosen, even when the other one's load ends last`() {
        // December's chart comes slowly: January is chosen, and comes, before it does.
        val december = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val month = secondArg<FromToTimeRange>().from!!.atZone(ZoneId.of("UTC")).monthValue
            if (month == 12) december.await()
            PieChartData(totalAmount = month.toDouble(), categoryAmounts = persistentListOf())
        }

        val expenses = PieChartStatisticScreen(type = TransactionType.EXPENSE)
        val januaryPeriod = TimePeriod(month = Month.fromMonthValue(1), year = 2027)
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                viewModel.onEvent(PieChartStatisticEvent.OnStart(expenses))
                viewModel.onEvent(
                    PieChartStatisticEvent.OnSetPeriod(TimePeriod(month = Month.fromMonthValue(12), year = 2026))
                )
                viewModel.onEvent(PieChartStatisticEvent.OnSetPeriod(januaryPeriod))
                december.complete(Unit)
            },
        ) {
            period shouldBe januaryPeriod
            totalAmount shouldBe 1.0
        }
    }

    @Test
    fun `split by account where the chart covers more than one, and the split is remembered`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount

        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnBreakdownSelected(Breakdown.Accounts))) {
            showBreakdownToggle shouldBe true
            breakdown shouldBe Breakdown.Accounts
            accountAmounts shouldBe byAccount.accountAmounts
        }
        coVerify { appPreferences.setPieChartByAccount(true) }
    }

    @Test
    fun `the chart says how much of its type was left out of the statistics`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            PieChartData(totalAmount = 30.0, categoryAmounts = persistentListOf(), leftOut = 10_000.0)

        viewModel.runTest(events = listOf(start)) {
            totalAmount shouldBe 30.0
            leftOut shouldBe 10_000.0
        }
    }

    @Test
    fun `the chart opens split as last chosen`() {
        coEvery { appPreferences.pieChartByAccount() } returns true
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount

        viewModel.runTest(events = listOf(start)) {
            breakdown shouldBe Breakdown.Accounts
        }
    }

    @Test
    fun `with one account, the chart splits by category, whatever was chosen`() {
        coEvery { appPreferences.pieChartByAccount() } returns true
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            byAccount.copy(accountsCovered = 1)

        viewModel.runTest(events = listOf(start)) {
            showBreakdownToggle shouldBe false
            breakdown shouldBe Breakdown.Categories
        }
    }

    @Test
    fun `a tapped account is selected, its row first, and a second tap clears it`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount
        val selectCard = PieChartStatisticEvent.OnAccountClicked(card)

        viewModel.runTest(events = listOf(start, selectCard)) {
            selectedAccount shouldBe card
            accountAmounts.map { it.account } shouldBe listOf(card, account(bank))
        }
        viewModel.runTest(events = listOf(selectCard)) {
            selectedAccount shouldBe null
            accountAmounts.map { it.account } shouldBe listOf(account(bank), card)
        }
    }

    @Test
    fun `a tap on the Unspecified slice selects it, its row first, and a second tap clears it`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byCategory
        val selectUnspecified = PieChartStatisticEvent.OnCategoryClicked(SelectedCategory(category = null))

        viewModel.runTest(events = listOf(start, selectUnspecified)) {
            selectedCategory shouldBe SelectedCategory(category = null)
            categoryAmounts.map { it.category } shouldBe listOf(null, groceriesCategory)
        }
        viewModel.runTest(events = listOf(selectUnspecified)) {
            selectedCategory shouldBe null
            categoryAmounts.map { it.category } shouldBe listOf(groceriesCategory, null)
        }
    }

    @Test
    fun `a tap off the slices clears the selection, Unspecified's too`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byCategory
        val selectUnspecified = PieChartStatisticEvent.OnCategoryClicked(SelectedCategory(category = null))
        val tapOffTheSlices = PieChartStatisticEvent.OnCategoryClicked(null)

        viewModel.runTest(events = listOf(start, selectUnspecified, tapOffTheSlices)) {
            selectedCategory shouldBe null
            categoryAmounts.map { it.category } shouldBe listOf(groceriesCategory, null)
        }
    }

    @Test
    fun `opened again after the month changed, what it holds isn't the month's`() {
        // given
        viewModel.runTest(events = listOf(start)) { contentPeriod shouldBe November }
        val states = mutableListOf<PieChartStatisticState>()

        // when
        periodState.select(December)
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = { viewModel.onEvent(start) },
        ) {
            // then
            contentPeriod shouldBe December
        }
        states.first().contentPeriod shouldBe null
    }

    @Test
    fun `opened for income after expenses, the chart isn't whole until it's loaded`() {
        // given: the income's chart comes once this completes
        val income = CompletableDeferred<Unit>()
        coEvery {
            pieChartUseCase.pieChart(any(), any(), TransactionType.INCOME, any(), any(), any(), any())
        } coAnswers {
            income.await()
            byCategory
        }
        viewModel.runTest(events = listOf(start)) { contentPeriod shouldBe November }

        // when
        val incomePage = PieChartStatisticEvent.OnStart(PieChartStatisticScreen(type = TransactionType.INCOME))
        viewModel.runTest(events = listOf(incomePage)) {
            // then
            contentPeriod shouldBe null
        }
        runComposeTest(present = { viewModel.uiState() }, actions = { income.complete(Unit) }) {
            contentPeriod shouldBe November
            totalAmount shouldBe byCategory.totalAmount
        }
    }

    @Test
    fun `a month picked changes label and content together`() {
        // given: each month's total is its number, December's coming once this completes
        val december = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val month = secondArg<FromToTimeRange>().from!!.atZone(ZoneId.of("UTC")).monthValue
            if (month == 12) december.await()
            PieChartData(totalAmount = month.toDouble(), categoryAmounts = persistentListOf())
        }
        viewModel.runTest(events = listOf(start)) { contentPeriod shouldBe November }
        val states = mutableListOf<PieChartStatisticState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(PieChartStatisticEvent.OnSelectNextMonth)
                december.complete(Unit)
            },
        ) {
            // then
            contentPeriod shouldBe December
        }
        states.forEach { state ->
            state.totalAmount shouldBe (if (state.period == December) 12.0 else 11.0)
            if (state.contentPeriod != null) state.contentPeriod shouldBe state.period
        }
    }

    @Test
    fun `an Undo leaves the picked category picked, unless nothing is left of it`() {
        // given
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byCategory
        val selectUnspecified = PieChartStatisticEvent.OnCategoryClicked(SelectedCategory(category = null))
        val undone = start.copy(opening = false)

        viewModel.runTest(events = listOf(start, selectUnspecified, undone)) {
            // then
            selectedCategory shouldBe SelectedCategory(category = null)
            categoryAmounts.map { it.category } shouldBe listOf(null, groceriesCategory)
        }

        // given
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            byCategory.copy(categoryAmounts = persistentListOf(CategoryAmount(groceriesCategory, 70.0)))

        viewModel.runTest(events = listOf(undone)) {
            // then
            selectedCategory shouldBe null
        }
    }

    @Test
    fun `a report's chart no longer counts what Undo took back, then or once opened again`() {
        // given: a report's lunch and dinner, the dinner planned
        val report = PieChartStatisticEvent.OnStart(
            PieChartStatisticScreen(type = TransactionType.EXPENSE, transactions = persistentListOf(dinner, lunch)),
        )
        viewModel.runTest(events = listOf(report)) { showCloseButtonOnly shouldBe true }
        coVerify { charted(listOf(dinner, lunch)) }

        // when: the dinner is due again
        stored = listOf(lunch, dinner.copy(settled = false))
        viewModel.runTest(events = listOf(report.copy(opening = false))) { showCloseButtonOnly shouldBe true }

        // then
        coVerify(exactly = 1) { charted(listOf(lunch)) }

        // when: nothing is left of them, and the chart opens again
        stored = emptyList()
        viewModel.runTest(events = listOf(report)) { showCloseButtonOnly shouldBe true }

        // then: none of the month's others show
        coVerify(exactly = 1) { charted(emptyList()) }
    }

    private suspend fun MockKMatcherScope.charted(transactions: List<Transaction>) = pieChartUseCase.pieChart(
        baseCurrency = any(),
        range = any(),
        type = any(),
        accountIdFilterList = any(),
        treatTransferAsIncExp = any(),
        existingTransactions = transactions,
        onlyExisting = true,
    )

    private val start = PieChartStatisticEvent.OnStart(PieChartStatisticScreen(type = TransactionType.EXPENSE))
    private val card = account(AccountId(UUID.randomUUID())).copy(name = NotBlankTrimmedString.unsafe("Card"))

    // The bank paid 70.00 EUR of the month's expenses, the card 20.00 EUR.
    private val byAccount
        get() = PieChartData(
            totalAmount = 90.0,
            categoryAmounts = persistentListOf(),
            accountAmounts = persistentListOf(AccountAmount(account(bank), 70.0), AccountAmount(card, 20.0)),
            accountsCovered = 2,
        )

    private val groceriesCategory = Category(
        id = groceries,
        name = NotBlankTrimmedString.unsafe("Groceries"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )

    // Groceries took 70.00 EUR of the month's expenses; 20.00 EUR went without a category.
    private val byCategory
        get() = PieChartData(
            totalAmount = 90.0,
            categoryAmounts = persistentListOf(
                CategoryAmount(groceriesCategory, 70.0),
                CategoryAmount(null, 20.0, isCategoryUnspecified = true),
            ),
        )

    private fun budget(name: String, categories: List<CategoryId>) = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(400.0),
        categories = categories,
        accounts = emptyList(),
        orderNum = 0.0,
    )

    private fun expense(amount: Double, time: String, category: CategoryId) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = category,
        time = Instant.parse(time),
        settled = true,
        metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe("EUR")),
        account = bank,
    )

    private fun account(id: AccountId) = Account(
        id = id,
        name = NotBlankTrimmedString.unsafe("Bank"),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
