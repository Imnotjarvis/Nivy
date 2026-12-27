package com.nivy.piechart

import androidx.compose.ui.graphics.Color
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.piechart.usecase.PieChartData
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.MonthBefore
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import io.mockk.MockKMatcherScope
import io.mockk.coEvery
import io.mockk.Runs
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import java.io.IOException
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

class PieChartStatisticViewModelTest {

    private val bank = AccountId(UUID.randomUUID())
    private val groceries = CategoryId(UUID.randomUUID())

    // The month the page asked last to be compared with, and whether transfers were to count.
    private var comparedWith: MonthBefore? = null
    private var transfersCounted: Boolean? = null
    private val pieChartUseCase = mockk<PieChartUseCase> {
        coEvery { pieChart(any(), any(), any(), any(), any(), any(), any()) } answers {
            comparedWith = arg(6)
            transfersCounted = arg(4)
            NothingSpent
        }
    }
    private var stored = emptyList<Transaction>()
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findByIds(any()) } answers { stored.filter { it.id in firstArg<List<TransactionId>>() } }
    }
    private val appPreferences = mockk<AppPreferences> {
        coEvery { pieChartByAccount() } returns false
        coEvery { setPieChartByAccount(any()) } just Runs
    }
    private val periodState = PeriodState(FixedTime)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val viewModel = PieChartStatisticViewModel(
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
        transactionRepository = transactionRepository,
        periodState = periodState,
        pieChartUseCase = pieChartUseCase,
        appPreferences = appPreferences,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
        userWrites = UserWrites(toaster, SaveHaptics()),
    )

    @Test
    fun `a month chosen after another stays chosen, even when the other one's load ends last`() {
        // December's total comes slowly: January is chosen, and comes, before it does.
        val december = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val month = secondArg<FromToTimeRange>().month()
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
    fun `split by account where the page covers more than one, and the split is remembered`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount

        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnBreakdownSelected(Breakdown.Accounts))) {
            showBreakdownToggle shouldBe true
            breakdown shouldBe Breakdown.Accounts
            accountAmounts shouldBe byAccount.accountAmounts
        }
        coVerify { appPreferences.setPieChartByAccount(true) }
    }

    @Test
    fun `a split the phone can't keep says so, and the page is split as it was`() {
        // given
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount
        coEvery { appPreferences.setPieChartByAccount(any()) } throws IOException("No space left on device")

        // when
        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnBreakdownSelected(Breakdown.Accounts))) {
            // then
            breakdown shouldBe Breakdown.Categories
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
    }

    @Test
    fun `the page says how much of its type was left out of the statistics`() {
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            PieChartData(totalAmount = 30.0, categoryAmounts = persistentListOf(), leftOut = 10_000.0)

        viewModel.runTest(events = listOf(start)) {
            totalAmount shouldBe 30.0
            leftOut shouldBe 10_000.0
        }
    }

    @Test
    fun `the page opens split as last chosen`() {
        coEvery { appPreferences.pieChartByAccount() } returns true
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns byAccount

        viewModel.runTest(events = listOf(start)) {
            breakdown shouldBe Breakdown.Accounts
        }
    }

    @Test
    fun `with one account, the page splits by category, whatever was chosen`() {
        coEvery { appPreferences.pieChartByAccount() } returns true
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            byAccount.copy(accountsCovered = 1)

        viewModel.runTest(events = listOf(start)) {
            showBreakdownToggle shouldBe false
            breakdown shouldBe Breakdown.Categories
        }
    }

    @Test
    fun `a month with nothing has no other split, and the next one with something has it as chosen`() {
        // given: nothing in December
        coEvery { appPreferences.pieChartByAccount() } returns true
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            if (secondArg<FromToTimeRange>().month() == 12) NothingSpent.copy(accountsCovered = 2) else byAccount
        }

        // then
        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnSetPeriod(December))) {
            showBreakdownToggle shouldBe false
            breakdown shouldBe Breakdown.Categories
        }
        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnSetPeriod(November))) {
            showBreakdownToggle shouldBe true
            breakdown shouldBe Breakdown.Accounts
        }
    }

    @Test
    fun `a finished month is compared with all of the one before`() {
        // given
        val september = TimePeriod(month = Month.fromMonthValue(9), year = 2026)

        // when
        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnSetPeriod(september))) {
            // then
            comparedWith?.month shouldBe YearMonth.of(2026, 8)
            comparedWith?.sameDay shouldBe null
        }
    }

    @Test
    fun `the running month is compared by the same day, from the day months start on`() {
        // when: on November 15, in the month from November 1
        viewModel.runTest(events = listOf(start)) {
            // then
            comparedWith?.month shouldBe YearMonth.of(2026, 10)
            comparedWith?.sameDay shouldBe LocalDate.of(2026, 10, 15)
        }

        // when: in the month from October 25
        periodState.setStartDayOfMonth(25)
        periodState.initSelected(startDayOfMonth = 25)
        viewModel.runTest(events = listOf(start)) {
            // then
            comparedWith?.month shouldBe YearMonth.of(2026, 9)
            comparedWith?.sameDay shouldBe LocalDate.of(2026, 10, 16)
        }
    }

    @Test
    fun `a range, and a page given its transactions, are compared with nothing`() {
        // given: compared, until the page is of something else
        val range = TimePeriod(fromToRange = November.toRange(1, TestTimeConverter(), FixedTime))
        val expense = previewTransaction(TransactionType.EXPENSE, previewAccount("Bank", Color.Blue), 25.0)
        val given = PieChartStatisticScreen(type = TransactionType.EXPENSE, transactions = persistentListOf(expense))

        // then
        viewModel.runTest(events = listOf(start)) { (comparedWith != null) shouldBe true }
        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(given))) { comparedWith shouldBe null }
        viewModel.runTest(events = listOf(start, PieChartStatisticEvent.OnSetPeriod(range))) {
            comparedWith shouldBe null
        }
    }

    @Test
    fun `transfers count as in the total the page is opened from, whatever the setting for accounts says`() {
        // given: a report's Expenses, transfers counted there or not
        val expense = previewTransaction(TransactionType.EXPENSE, previewAccount("Bank", Color.Blue), 25.0)
        fun report(countsTransfers: Boolean) = PieChartStatisticScreen(
            type = TransactionType.EXPENSE,
            accountList = persistentListOf(bank.value),
            transactions = persistentListOf(expense),
            treatTransfersAsIncomeExpense = countsTransfers,
        )

        for (setting in listOf(false, true)) {
            coEvery { appPreferences.transfersAsIncomeExpense() } returns setting
            for (inReport in listOf(true, false)) {
                // when
                viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(report(inReport)))) {
                    // then
                    transfersCounted shouldBe inReport
                }
            }
        }
    }

    @Test
    fun `how a month compares comes with its total, never beside another month's`() {
        // given: each month's change is its number, December's coming once this completes
        val december = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val month = secondArg<FromToTimeRange>().month()
            if (month == 12) december.await()
            NothingSpent.copy(
                totalAmount = month.toDouble(),
                change = ChangeFromBefore(month.toDouble(), YearMonth.of(2026, month - 1), sameDay = null),
            )
        }
        viewModel.runTest(events = listOf(start)) { change?.amount shouldBe 11.0 }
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
            change?.amount shouldBe 12.0
        }
        states.filter { it.contentPeriod != null }.forEach { state ->
            state.change?.amount shouldBe state.totalAmount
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
    fun `opened for income after expenses, the page isn't whole until it's loaded`() {
        // given: the income comes once this completes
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
    fun `income opened after expenses starts with nothing of theirs, and expenses again with it all`() {
        // given: the expenses, loaded and left
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } returns
            byAccount.copy(leftOut = 40.0, change = ChangeFromBefore(5.0, YearMonth.of(2026, 10), sameDay = null))
        viewModel.runTest(events = listOf(start)) {}
        val income = PieChartStatisticScreen(type = TransactionType.INCOME)
        val expensesAgain = PieChartStatisticScreen(type = TransactionType.EXPENSE)

        // when: before either's own load, which the page starts once it's drawn
        runComposeTest(present = { viewModel.uiState() }, actions = {}) {
            // then
            on(expensesAgain) shouldBe this
            on(income).run {
                transactionType shouldBe TransactionType.INCOME
                period shouldBe November
                contentPeriod shouldBe null
                totalAmount shouldBe 0.0
                leftOut shouldBe 0.0
                categoryAmounts shouldBe emptyList()
                accountAmounts shouldBe emptyList()
                showBreakdownToggle shouldBe false
                change shouldBe null
            }
        }

        // when: the income is loaded
        viewModel.runTest(events = listOf(PieChartStatisticEvent.OnStart(income))) {
            // then
            on(income) shouldBe this
            contentPeriod shouldBe November
        }
    }

    @Test
    fun `a month picked before the page is loaded is the page's all the same`() {
        // given: November's income doesn't come before December is picked
        val november = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            if (secondArg<FromToTimeRange>().month() == 11) november.await()
            byCategory
        }
        val income = PieChartStatisticScreen(type = TransactionType.INCOME)

        // when
        val events = listOf(PieChartStatisticEvent.OnStart(income), PieChartStatisticEvent.OnSetPeriod(December))
        viewModel.runTest(events = events) {
            // then
            contentPeriod shouldBe December
            on(income) shouldBe this
        }
    }

    @Test
    fun `a month picked changes label and content together`() {
        // given: each month's total is its number, December's coming once this completes
        val december = CompletableDeferred<Unit>()
        coEvery { pieChartUseCase.pieChart(any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val month = secondArg<FromToTimeRange>().month()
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
    fun `a report's chart no longer counts what Undo took back, then or once opened again`() {
        // given: a report's lunch and dinner, the dinner planned
        val lunch = previewTransaction(TransactionType.EXPENSE, previewAccount("Bank", Color.Blue), 25.0) as Expense
        val dinner = lunch.copy(id = TransactionId(UUID.randomUUID()))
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
        monthBefore = null,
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

    // The month the range starts in.
    private fun FromToTimeRange.month() = checkNotNull(from).atZone(ZoneId.of("UTC")).monthValue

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
        val NothingSpent = PieChartData(totalAmount = 0.0, categoryAmounts = persistentListOf())

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
