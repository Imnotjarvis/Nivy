package com.nivy.budgets

import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.range.BudgetSpent
import com.nivy.budgets.range.EarlierSalary
import com.nivy.budgets.range.RangePart
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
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
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.split.Carried
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

class BudgetViewModelTest : ComposeViewModelTest() {

    private val bank = account("Bank")
    private val card = account("Card")
    private val dollars = account("Dollars", Usd)
    private val offBalance = account("Savings box", includeInBalance = false)

    private val groceries = CategoryId(UUID.randomUUID())
    private val rent = CategoryId(UUID.randomUUID())

    private val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    private val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)
    private val appPreferences = mockk<AppPreferences>(relaxUnitFun = true)
    private val transactionRepository = mockk<TransactionRepository>()
    private val monthSplitUseCase = mockk<MonthSplitUseCase>()
    private val budgetRangeUseCase = mockk<BudgetRangeUseCase>()
    private val carriedOverUseCase = mockk<CarriedOverUseCase>()
    private var budgets = listOf<Budget>()
    private var transactions = listOf<Transaction>()

    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private lateinit var viewModel: BudgetViewModel

    @Before
    fun setup() {
        coEvery { budgetRepository.findAll() } answers { budgets }
        coEvery { budgetRepository.findMaxOrderNum() } answers { budgets.maxOfOrNull { it.orderNum } ?: 0.0 }
        coEvery { transactionRepository.findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { appPreferences.startDayOfMonth() } returns 1
        coEvery { appPreferences.settings() } answers {
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
        }
        coEvery { appPreferences.setAsideShare() } returns 0.2
        coEvery { appPreferences.salary() } returns 2500.0
        coEvery { appPreferences.salaryFromIncome() } returns true
        coEvery { appPreferences.carrySince() } returns null
        coEvery { budgetRangeUseCase.firstMonth(any()) } returns FirstMonth
        // Each month's own split: its first day is the range's.
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any()) } answers {
            split(firstArg<ClosedTimeRange>().from)
        }
        // All time, from the first paid transaction's day, is September and October.
        coEvery { budgetRangeUseCase.bounded(AllTime, 1) } returns SeptemberToOctober
        coEvery { budgetRangeUseCase.range(any(), any(), any(), any(), any(), any()) } answers {
            sampleRange(budgets = arg(4))
        }
        viewModel = BudgetViewModel(
            appPreferences = appPreferences,
            budgetRepository = budgetRepository,
            deleteWithUndo = deleteWithUndo,
            periodState = PeriodState(FixedTime),
            categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
            accountRepository = mockk<AccountRepository> {
                coEvery { findAll() } returns listOf(bank, card, dollars, offBalance)
            },
            currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
            transactionRepository = transactionRepository,
            exchangeUseCase = mockk<ExchangeUseCase> {
                // 1 USD = 0.5 EUR
                coEvery { convert(any<PositiveValue>(), Eur) } answers {
                    val value = firstArg<PositiveValue>()
                    val rate = if (value.asset == Usd) 0.5 else 1.0
                    Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * rate), Eur))
                }
            },
            timeProvider = FixedTime,
            timeConverter = TestTimeConverter(),
            userWrites = UserWrites(mockk(relaxed = true), saveHaptics),
            monthSplitUseCase = monthSplitUseCase,
            budgetRangeUseCase = budgetRangeUseCase,
            carriedOverUseCase = carriedOverUseCase,
        )
    }

    @Test
    fun `a budget for some accounts counts only their expenses`() {
        budgets = listOf(budget("Card", accounts = listOf(card.id)), budget("All"))
        transactions = listOf(
            expense(card, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 20.0, "2026-11-04T10:00:00Z"),
        )

        openBudgets {
            spentOf("Card") shouldBe 30.0
            spentOf("All") shouldBe 50.0
        }
    }

    @Test
    fun `a category budget counts only its categories' expenses`() {
        budgets = listOf(budget("Groceries", categories = listOf(groceries)))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z", groceries),
            expense(bank, 500.0, "2026-11-01T10:00:00Z", rent),
            expense(bank, 5.0, "2026-11-05T10:00:00Z", category = null),
        )

        openBudgets {
            spentOf("Groceries") shouldBe 30.0
        }
    }

    @Test
    fun `only expenses count, not income or transfers`() {
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            income(bank, 1000.0, "2026-11-01T10:00:00Z"),
            transfer(bank, card, 200.0, "2026-11-02T10:00:00Z"),
        )

        openBudgets {
            spentOf("All") shouldBe 30.0
        }
    }

    @Test
    fun `an expense left out of the statistics counts in no budget`() {
        budgets = listOf(budget("All"))
        val refunded = expense(bank, 10_000.0, "2026-11-02T10:00:00Z")
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            refunded.copy(metadata = refunded.metadata.copy(leftOut = true)),
        )

        openBudgets {
            spentOf("All") shouldBe 30.0
        }
    }

    @Test
    fun `spending in another currency counts in the base currency`() {
        budgets = listOf(budget("Dollars", accounts = listOf(dollars.id)))
        transactions = listOf(expense(dollars, 10.0, "2026-11-03T10:00:00Z"))

        openBudgets {
            spentOf("Dollars") shouldBe 5.0
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `the split is loaded with the month, from what the tab read`() {
        transactions = listOf(
            expense(card, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
        )

        openBudgets {
            split shouldBe split(Instant.parse("2026-11-01T00:00:00Z"))
            setAsideShare shouldBe 0.2
            fixedSalary shouldBe 2500.0
            salaryFromIncome shouldBe true
        }

        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = NovemberDates,
                paid = transactions.take(1),
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `a past month asks for its own split`() {
        transactions = listOf(
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
        )

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            split shouldBe split(Instant.parse("2026-10-01T00:00:00Z"))
        }

        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = October.toRange(startDateOfMonth = 1, TestTimeConverter(), FixedTime).toCloseTimeRange(),
                paid = transactions.take(1),
                accounts = any(),
                categories = any(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `saving the buckets stores them and loads again`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null) }
        coVerify(exactly = 2) { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) }
    }

    @Test
    fun `saving the buckets with the salary taken from each month's income stores that too`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, fromIncome = true))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null, fromIncome = true) }
    }

    @Test
    fun `saving the buckets stores the month the spending money carries over from`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = June))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = June) }
    }

    @Test
    fun `the phone clicks for a budget added or edited, and for the buckets saved`() {
        openBudgets(
            BudgetScreenEvent.OnCreateBudget(
                name = NotBlankTrimmedString.unsafe("Food"),
                amount = PositiveDouble.unsafe(300.0),
                categories = emptyList(),
                accounts = emptyList(),
            ),
            BudgetScreenEvent.OnEditBudget(budget("Food")),
            BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null),
        )

        verify(exactly = 3) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a budget deleted, or the budgets put in another order, is silent`() {
        openBudgets(
            BudgetScreenEvent.OnDeleteBudget(budget("Food")),
            BudgetScreenEvent.OnReorder(emptyList()),
        )

        coVerify(exactly = 1) { deleteWithUndo.budget(any()) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `the running month gets what the months from the one picked didn't spend`() {
        coEvery { appPreferences.carrySince() } returns June
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } returns Carried(430.0, June)

        openBudgets {
            carrySince shouldBe June
            carried shouldBe Carried(430.0, June)
        }

        // From June up to November, the month running on the 15th.
        coVerify(exactly = 1) {
            carriedOverUseCase.carried(
                since = June,
                until = YearMonth.of(2026, 11),
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `another month doesn't ask what the months before it didn't spend`() {
        coEvery { appPreferences.carrySince() } returns June
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } returns Carried(430.0, June)

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period shouldBe October
            carrySince shouldBe June
            carried shouldBe null
        }

        // Only November, the month the tab opened on, asked.
        coVerify(exactly = 1) { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the first recorded month comes with the content, for the sheet to offer the months from it`() {
        openBudgets {
            firstMonth shouldBe FirstMonth
        }

        coVerify { budgetRangeUseCase.firstMonth(1) }
    }

    @Test
    fun `saved with another month to carry over from, the page loads again with it and what it carried`() {
        // given: carrying over from June, then August saved
        var since: YearMonth? = June
        coEvery { appPreferences.carrySince() } answers { since }
        coEvery {
            appPreferences.setBuckets(any(), any(), any(), any(), any())
        } answers { since = arg(4) }
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } answers {
            val from = firstArg<YearMonth>()
            Carried(if (from == June) 430.0 else 120.0, from)
        }

        val save = BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = August)
        openBudgets(save) {
            carrySince shouldBe August
            carried shouldBe Carried(120.0, August)
        }

        coVerify(exactly = 1) {
            carriedOverUseCase.carried(August, YearMonth.of(2026, 11), any(), any(), any(), any())
        }
    }

    @Test
    fun `carrying over from the running month, there's nothing before it to ask for`() {
        coEvery { appPreferences.carrySince() } returns YearMonth.of(2026, 11)

        openBudgets {
            carrySince shouldBe YearMonth.of(2026, 11)
            carried shouldBe null
        }

        coVerify(exactly = 0) { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a month waiting for its income comes with the salary before it, for its split to be planned from`() {
        // given: November's income not in yet, the salary taken from each month's income; October's came in
        coEvery { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) } answers {
            split(firstArg<ClosedTimeRange>().from).copy(salary = 0.0, fromIncome = true, current = true)
        }
        coEvery { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) } returns
            EarlierSalary(YearMonth.of(2026, 10), 2000.0)

        // when
        openBudgets {
            // then
            earlierSalary shouldBe EarlierSalary(YearMonth.of(2026, 10), 2000.0)
        }

        // Asked for the month before November's, as the tab reads them.
        coVerify(exactly = 1) {
            budgetRangeUseCase.earlierSalary(
                month = YearMonth.of(2026, 11),
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `before the first income came in, a month waiting for its own has no salary to plan from`() {
        coEvery { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) } answers {
            split(firstArg<ClosedTimeRange>().from).copy(salary = 0.0, fromIncome = true, current = true)
        }
        coEvery { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) } returns null

        openBudgets {
            earlierSalary shouldBe null
        }
    }

    @Test
    fun `a month with its salary, or one over that had none, doesn't ask for the salary before it`() {
        // given: November with its salary, October over with no income
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any()) } answers {
            val from = firstArg<ClosedTimeRange>().from
            if (from == NovemberDates.from) {
                split(from)
            } else {
                split(from).copy(salary = 0.0, fromIncome = true, spentByDay = persistentListOf(10.0))
            }
        }

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period shouldBe October
            earlierSalary shouldBe null
        }

        coVerify(exactly = 0) { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `set as a share, what's set aside is stored as its part of the salary`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 123.0, share = 0.25))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 500.0, share = 0.25) }
    }

    @Test
    fun `the previous month shows what was spent then`() {
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
        )

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period?.month shouldBe Month.fromMonthValue(10)
            spentOf("All") shouldBe 40.0
        }
    }

    @Test
    fun `shown again, back from a budget's page or from another tab, Budget shows the month it showed`() {
        openBudgets(BudgetScreenEvent.OnPreviousMonth, BudgetScreenEvent.OnOpen) {
            period?.month shouldBe Month.fromMonthValue(10)
        }
    }

    @Test
    fun `back to this month from another, it shows the current month`() {
        openBudgets(BudgetScreenEvent.OnPreviousMonth, BudgetScreenEvent.OnThisMonth) {
            period?.month shouldBe Month.fromMonthValue(11)
        }
    }

    @Test
    fun `the header's + opens the dialog of a new budget, every account and category to pick from`() {
        openBudgets(BudgetScreenEvent.OnNewBudget) {
            budgetModalData?.budget shouldBe null
            budgetModalData?.baseCurrency shouldBe "EUR"
            budgetModalData?.accounts shouldBe listOf(bank, card, dollars, offBalance)
        }
    }

    @Test
    fun `a new budget keeps its accounts and goes last`() {
        budgets = listOf(budget("First", orderNum = 0.0), budget("Second", orderNum = 1.0))

        openBudgets(
            BudgetScreenEvent.OnCreateBudget(
                name = NotBlankTrimmedString.unsafe("Card"),
                amount = PositiveDouble.unsafe(300.0),
                categories = listOf(groceries),
                accounts = listOf(card.id),
            )
        )

        coVerify {
            budgetRepository.save(
                match {
                    it.name.value == "Card" && it.amount.value == 300.0 &&
                        it.categories == listOf(groceries) && it.accounts == listOf(card.id) &&
                        it.orderNum == 2.0
                }
            )
        }
    }

    @Test
    fun `the content's period follows a month picked only once its content is loaded`() {
        // December's transactions come after the tab has shown it picked.
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-12-03T10:00:00Z"),
        )
        val december = holdTransactions(from = "2026-12-01T00:00:00Z")
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnNextMonth)
                december.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            contentPeriod shouldBe December
        }
        val picked = states.filter { it.period == December }
        val whole = picked.indexOfFirst { it.contentPeriod != null }
        picked.take(whole).forEach { it.contentPeriod shouldBe null }
        picked[whole].contentPeriod shouldBe December
        picked[whole].spentOf("All") shouldBe 40.0
        picked[whole].split shouldBe split(Instant.parse("2026-12-01T00:00:00Z"))
    }

    @Test
    fun `a month's budgets come with its buckets, not before them`() {
        // The split takes its time, as its reads do.
        budgets = listOf(budget("All"))
        val buckets = CompletableDeferred<Unit>()
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any()) } coAnswers {
            buckets.await()
            split(firstArg<ClosedTimeRange>().from)
        }
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                buckets.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            budgets.map { it.budget.name.value } shouldBe listOf("All")
            split shouldBe split(Instant.parse("2026-11-01T00:00:00Z"))
        }
        // The tab shows what's loaded so far: budgets alone would show, then drop under the buckets.
        states.filter { it.split == null }.forEach { it.budgets shouldBe emptyList() }
    }

    @Test
    fun `a month picked shows its label and dates at once`() {
        // December's transactions don't come: its load doesn't end.
        holdTransactions(from = "2026-12-01T00:00:00Z")
        val states = mutableListOf<BudgetScreenState>()
        val decemberDates = December.toRange(startDateOfMonth = 1, TestTimeConverter(), FixedTime)

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnNextMonth)
            },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe December
        }
        states.first { it.period == December }.timeRange shouldBe decemberDates
    }

    @Test
    fun `back to this month, the selector stays`() {
        // November's second load ends only after the tab has gone back to it.
        var loads = 0
        val again = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            if (loads++ == 2) again.await()
            emptyList()
        }
        val states = mutableListOf<BudgetScreenState>()

        // when
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = {
                viewModel.onEvent(BudgetScreenEvent.OnOpen)
                viewModel.onEvent(BudgetScreenEvent.OnPreviousMonth)
                viewModel.onEvent(BudgetScreenEvent.OnThisMonth)
                again.complete(Unit)
            },
            context = paparazzi.context,
        ) {
            // then
            period shouldBe November
        }
        loads shouldBe 3
        states.drop(states.indexOfFirst { it.period != null }).forEach { it.period shouldNotBe null }
    }

    @Test
    fun `a period that isn't a month loads its range, over its bounded dates, and no split`() {
        budgets = listOf(budget("All"), budget("Card", accounts = listOf(card.id)))

        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime)) {
            range shouldBe sampleRange(this@BudgetViewModelTest.budgets)
            split shouldBe null
            timeRange shouldBe SeptemberToOctober
            period shouldBe AllTime
            contentPeriod shouldBe AllTime
            // The reorder dialog lists the budgets: with what they spent over the range.
            budgets.map { it.budget.name.value to it.spentAmount } shouldBe listOf("All" to 30.0, "Card" to 30.0)
        }

        coVerify(exactly = 1) {
            budgetRangeUseCase.range(
                period = AllTime,
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                budgets = budgets,
                baseCurrency = "EUR",
            )
        }
        // Only the month the tab opened on was split.
        coVerify(exactly = 1) { monthSplitUseCase.split(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a month picked again after a range loads its split, and no range`() {
        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime), BudgetScreenEvent.OnSetPeriod(October)) {
            range shouldBe null
            split shouldBe split(Instant.parse("2026-10-01T00:00:00Z"))
            period shouldBe October
        }
    }

    @Test
    fun `off a month, the arrows do nothing`() {
        openBudgets(
            BudgetScreenEvent.OnSetPeriod(AllTime),
            BudgetScreenEvent.OnPreviousMonth,
            BudgetScreenEvent.OnNextMonth,
        ) {
            period shouldBe AllTime
            range shouldBe sampleRange(emptyList())
        }
    }

    // The transactions of the month that begins [from] come only once the returned deferred
    // completes; the other months' come at once.
    private fun holdTransactions(from: String): CompletableDeferred<Unit> {
        val held = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            val (start, end) = firstArg<Instant>() to secondArg<Instant>()
            if (start == Instant.parse(from)) held.await()
            transactions.filter { it.time in start..end }
        }
        return held
    }

    // The Budget tab loads as it shows.
    private fun openBudgets(vararg events: BudgetScreenEvent, verify: BudgetScreenState.() -> Unit = {}) =
        viewModel.runTest(
            events = listOf(BudgetScreenEvent.OnOpen) + events,
            context = paparazzi.context,
            verify = verify,
        )

    private fun BudgetScreenState.spentOf(name: String): Double =
        budgets.single { it.budget.name.value == name }.spentAmount

    private fun budget(
        name: String,
        amount: Double = 500.0,
        categories: List<CategoryId> = emptyList(),
        accounts: List<AccountId> = emptyList(),
        orderNum: Double = 0.0,
    ) = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(amount),
        categories = categories,
        accounts = accounts,
        orderNum = orderNum,
    )

    private fun expense(
        account: Account,
        amount: Double,
        time: String,
        category: CategoryId? = null,
        settled: Boolean = true,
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

    private fun transfer(from: Account, to: Account, amount: Double, time: String) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = Metadata,
        fromAccount = from.id,
        fromValue = PositiveValue(PositiveDouble.unsafe(amount), from.asset),
        toAccount = to.id,
        toValue = PositiveValue(PositiveDouble.unsafe(amount), to.asset),
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val June: YearMonth = YearMonth.of(2026, 6)
        val August: YearMonth = YearMonth.of(2026, 8)
        val FirstMonth: YearMonth = YearMonth.of(2026, 3)
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        val AllTime = TimePeriod(fromToRange = FromToTimeRange(from = null, to = null))
        val SeptemberToOctober = FromToTimeRange(
            from = Instant.parse("2026-09-01T00:00:00Z"),
            to = Instant.parse("2026-10-31T23:59:59.999Z"),
        )

        // A range of September and October, each budget with 10 and 20 spent of it.
        fun sampleRange(budgets: List<Budget>) = BudgetRange(
            step = ChartStep.Month,
            parts = persistentListOf(
                rangePart(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30)),
                rangePart(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
            ),
            whereItWent = persistentListOf(),
            budgets = budgets.map { BudgetSpent(it, persistentListOf(10.0, 20.0)) }.toImmutableList(),
        )

        fun rangePart(first: LocalDate, last: LocalDate) = RangePart(
            first = first,
            last = last,
            months = 1.0,
            elapsed = 1.0,
            whole = true,
            salary = 2000.0,
            bills = 0.0,
            investments = 0.0,
            setAside = 400.0,
            spent = 300.0,
        )

        val NovemberDates = November.toRange(startDateOfMonth = 1, TestTimeConverter(), FixedTime).toCloseTimeRange()

        // A month's split, told apart by its first day, the start of the month's dates.
        fun split(from: Instant) = MonthSplit(
            salary = 2000.0,
            bills = Bills(paid = 0.0, due = persistentListOf()),
            investments = Investments(moved = 0.0, planned = 0.0, accounts = persistentListOf()),
            setAside = 400.0,
            firstDay = from.atOffset(ZoneOffset.UTC).toLocalDate(),
            days = 30,
            current = false,
            spentByDay = persistentListOf(),
            chargedLaterByDay = persistentListOf(),
            whereItWent = persistentListOf(),
        )

        fun account(name: String, asset: AssetCode = Eur, includeInBalance: Boolean = true) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = includeInBalance,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}
