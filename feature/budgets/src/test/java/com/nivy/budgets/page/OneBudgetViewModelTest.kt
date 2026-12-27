package com.nivy.budgets.page

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.time.TimeProvider
import com.nivy.budgets.BudgetsPeriod
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.BudgetPageScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A budget's page: what it loads and when, what its dialog saves, and the period it shares with the tab. */
class OneBudgetViewModelTest : ComposeViewModelTest() {
    private val food = foodBudget()
    private var budgets = listOf(food, Gifts)
    private var transactions = Food

    private val transactionRepository = repositoryOf { transactions }
    private val budgetRepository = mockk<BudgetRepository> {
        coEvery { findAll() } answers { budgets }
        coEvery { save(any()) } answers {
            val saved = firstArg<Budget>()
            budgets = budgets.map { if (it.id == saved.id) saved else it }
        }
    }
    private val deleteWithUndo = mockk<DeleteWithUndoUseCase> {
        coEvery { budget(any()) } answers { budgets = budgets.filter { it.id != firstArg<BudgetId>() } }
    }
    private val appPreferences = mockk<AppPreferences>(relaxUnitFun = true) {
        coEvery { startDayOfMonth() } returns 1
        coEvery { pieChartByAccount() } returns false
    }
    private val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val nav = Navigation()

    // The day the current month is counted from.
    private var today = November12.localDateNow()
    private val calendar = mockk<TimeProvider> { every { localDateNow() } answers { today } }
    private val periodState = PeriodState(calendar)
    private val budgetsPeriod = BudgetsPeriod(periodState, calendar)
    private val viewModel = BudgetPageViewModel(
        budgetsPeriod = budgetsPeriod,
        budgetPageUseCase = budgetPageUseCase(transactionRepository),
        budgetRepository = budgetRepository,
        deleteWithUndo = deleteWithUndo,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Card, Cash) },
        categoryRepository = mockk<CategoryRepository> {
            coEvery { findAll() } returns listOf(Groceries, EatingOut, Rent)
        },
        currencyRepository = currencyRepository,
        appPreferences = appPreferences,
        periodState = periodState,
        userWrites = UserWrites(toaster, SaveHaptics()),
        features = mockk(relaxed = true),
        nav = nav,
    )

    // The page as the tab opens it, over the tab.
    private val screen = BudgetPageScreen(food)

    @Before
    fun setup() {
        budgetsPeriod.select(month(11))
        nav.navigateTo(MainScreen)
        nav.navigateTo(screen)
    }

    @Test
    fun `it opens on the month the tab shows`() {
        // given
        budgetsPeriod.select(month(8))

        // then
        open {
            period shouldBe month(8)
            content?.period shouldBe month(8)
            content?.spent shouldBe 431.2
        }
    }

    @Test
    fun `it shows the budget as it is now, not as the page was opened with it`() {
        // given: changed since
        budgets = listOf(renamed(food, "Meals", 500.0))

        // then
        open {
            budget?.name?.value shouldBe "Meals"
            content?.limit shouldBe 500.0
        }
    }

    @Test
    fun `shown again, it's of its expenses as they are now, without one deleted since`() {
        // given
        open { content?.spent shouldBe (318.4 plusOrMinus Cent) }

        // when: Pizza night, 38.00 EUR, deleted from a page opened over it
        val pizza = Food.last()
        transactions = Food - pizza

        // then
        open {
            content?.spent shouldBe (280.4 plusOrMinus Cent)
            content?.history.orEmpty().filterIsInstance<TransactionHistoryEntry>()
                .none { it.transaction == pizza } shouldBe true
        }
    }

    @Test
    fun `a budget that's gone closes its page`() {
        // given
        budgets = listOf(Gifts)

        // when
        open()

        // then
        nav.currentScreen shouldBe MainScreen
    }

    @Test
    fun `its arrows move the month the tab shows`() {
        open(BudgetPageEvent.OnPreviousMonth, BudgetPageEvent.OnPreviousMonth, BudgetPageEvent.OnNextMonth) {
            period shouldBe month(10)
            content?.spent shouldBe 355.6
        }
        budgetsPeriod.selected shouldBe month(10)
    }

    @Test
    fun `where no month was picked, it moves on to the month that began, and the tab with it`() {
        // given
        open { period shouldBe month(11) }

        // when
        today = LocalDate.of(2026, 12, 1)

        // then
        open {
            period shouldBe month(12)
            content?.period shouldBe month(12)
        }
        budgetsPeriod.selected shouldBe month(12)
    }

    @Test
    fun `a month picked stays as another begins`() {
        // given
        open(BudgetPageEvent.OnPreviousMonth) { period shouldBe month(10) }

        // when
        today = LocalDate.of(2026, 12, 1)

        // then
        open { period shouldBe month(10) }
    }

    @Test
    fun `a period picked on it is the tab's, and has no month before or after it`() {
        // given
        val range = dates("2026-09-01", "2026-10-31")

        // then
        open(BudgetPageEvent.OnSetPeriod(range), BudgetPageEvent.OnNextMonth) {
            period shouldBe range
            content?.spent shouldBe (729.6 plusOrMinus Cent)
        }
        budgetsPeriod.selected shouldBe range
    }

    @Test
    fun `another month shows its name at once, and nothing of the one before it until it's loaded`() {
        // given: October's expenses come after its name shows
        val october = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            if (to == endOf("2026-10-31")) october.await()
            transactions.filter { it.time in from..to }
        }

        // when
        val states = states {
            viewModel.onEvent(BudgetPageEvent.OnStart(screen))
            viewModel.onEvent(BudgetPageEvent.OnPreviousMonth)
            october.complete(Unit)
        }

        // then
        states.count { it.period == month(10) && it.content == null } shouldBeGreaterThan 0
        states.forEach { state -> state.content?.let { it.period shouldBe state.period } }
        states.last().content?.spent shouldBe 355.6
    }

    @Test
    fun `a slower load of a month left since doesn't land after the one picked last`() {
        // given: October's expenses come after September's
        val october = CompletableDeferred<Unit>()
        coEvery { transactionRepository.findAllBetween(any(), any()) } coAnswers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            if (to == endOf("2026-10-31")) october.await()
            transactions.filter { it.time in from..to }
        }

        // when
        val states = states {
            viewModel.onEvent(BudgetPageEvent.OnStart(screen))
            viewModel.onEvent(BudgetPageEvent.OnPreviousMonth)
            viewModel.onEvent(BudgetPageEvent.OnPreviousMonth)
            october.complete(Unit)
        }

        // then
        states.last().period shouldBe month(9)
        states.last().content?.spent shouldBe 374.0
    }

    @Test
    fun `another budget's page never has the one before's content, and the same one's comes at once`() {
        // given: food's page, loaded and left
        open()
        val gifts = BudgetPageScreen(Gifts)
        val foodAgain = BudgetPageScreen(food)
        val before = states {}.last()

        // then: before either's own load, which the page starts once it's drawn
        before.on(gifts).budget shouldBe Gifts
        before.on(gifts).content shouldBe null
        before.on(foodAgain).content?.spent shouldBe (318.4 plusOrMinus Cent)
        // The same page uncovered, its budget changed from it since.
        before.copy(budget = renamed(food, "Meals", 500.0)).on(screen).budget?.name?.value shouldBe "Meals"

        // when
        val states = states { viewModel.onEvent(BudgetPageEvent.OnStart(gifts)) }

        // then
        states.filter { it.budget == Gifts }.forEach { it.content?.spent?.let { spent -> spent shouldBe 0.0 } }
        states.filter { it.budget == Gifts && it.content == null }.size shouldBeGreaterThan 0
        states.last().content?.limit shouldBe 50.0
    }

    @Test
    fun `the pencil opens the budget's dialog, without the keyboard`() {
        open(BudgetPageEvent.OnEdit) {
            budgetModalData.shouldNotBeNull().run {
                budget shouldBe food
                baseCurrency shouldBe "EUR"
                categories shouldBe listOf(Groceries, EatingOut, Rent)
                accounts shouldBe listOf(Card, Cash)
                autoFocusKeyboard shouldBe false
            }
        }
        viewModel.runTest(listOf(BudgetPageEvent.OnDismissDialog), context = paparazzi.context) {
            budgetModalData shouldBe null
        }
    }

    @Test
    fun `an edit is saved, and the page shows it`() {
        // given: for groceries alone, and less
        val edited = renamed(food, "Groceries", 300.0).copy(categories = listOf(Groceries.id))

        // then
        open(BudgetPageEvent.OnSave(edited)) {
            budget shouldBe edited
            content?.limit shouldBe 300.0
            content?.spent shouldBe (214.4 plusOrMinus Cent)
        }
        coVerify(exactly = 1) { budgetRepository.save(edited) }
        nav.currentScreen shouldBe screen
    }

    @Test
    fun `an edit the database refuses is said, and the page stays as it was`() {
        // given
        coEvery { budgetRepository.save(any()) } throws SQLiteFullException()

        // then
        open(BudgetPageEvent.OnSave(renamed(food, "Meals", 500.0))) {
            budget shouldBe food
            content?.limit shouldBe 400.0
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        nav.currentScreen shouldBe screen
    }

    @Test
    fun `deleted, to be undone, the budget's page closes`() {
        // when
        open(BudgetPageEvent.OnDelete(food))

        // then
        coVerify(exactly = 1) { deleteWithUndo.budget(food.id) }
        nav.currentScreen shouldBe MainScreen
    }

    @Test
    fun `a budget gone under a page opened over its own closes once it's back, and not before`() {
        // given: the database takes its time
        val deleted = CompletableDeferred<Unit>()
        coEvery { deleteWithUndo.budget(any()) } coAnswers {
            deleted.await()
            budgets = emptyList()
        }
        open(BudgetPageEvent.OnDelete(food))

        // when
        val category = TransactionsScreen(categoryId = Groceries.id.value)
        nav.navigateTo(category)
        states { deleted.complete(Unit) }

        // then
        nav.currentScreen shouldBe category

        // when
        states { nav.back() }

        // then
        nav.currentScreen shouldBe MainScreen
    }

    @Test
    fun `a budget gone after its page was left closes no other page`() {
        // given: the page left as its budget is being deleted
        val deleted = CompletableDeferred<Unit>()
        coEvery { deleteWithUndo.budget(any()) } coAnswers {
            deleted.await()
            budgets = emptyList()
        }
        open(BudgetPageEvent.OnDelete(food))
        nav.back()
        nav.navigateTo(BalanceScreen)

        // when
        states { deleted.complete(Unit) }

        // then
        nav.currentScreen shouldBe BalanceScreen
    }

    @Test
    fun `the dialog asked for on a page left since doesn't open on another budget's`() {
        // given: the dialog of food's page comes once this completes
        val read = CompletableDeferred<Unit>()
        coEvery { currencyRepository.getBaseCurrency() } coAnswers {
            read.await()
            Eur
        }
        states { viewModel.onEvent(BudgetPageEvent.OnEdit) }
        coEvery { currencyRepository.getBaseCurrency() } returns Eur
        val gifts = BudgetPageScreen(Gifts)

        // when
        val states = states {
            viewModel.onEvent(BudgetPageEvent.OnStart(gifts))
            read.complete(Unit)
        }

        // then
        states.last().budget shouldBe Gifts
        states.last().budgetModalData shouldBe null
    }

    @Test
    fun `a budget the database can't delete is said, and its page stays`() {
        // given
        coEvery { deleteWithUndo.budget(any()) } throws SQLiteFullException()

        // when
        open(BudgetPageEvent.OnDelete(food)) {
            content?.limit shouldBe 400.0
        }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        nav.currentScreen shouldBe screen
    }

    @Test
    fun `it opens split as last chosen, and a choice is kept`() {
        // given
        coEvery { appPreferences.pieChartByAccount() } returns true

        // then
        open { breakdown shouldBe Breakdown.Accounts }
        open(BudgetPageEvent.OnBreakdown(Breakdown.Categories)) { breakdown shouldBe Breakdown.Categories }
        coVerify(exactly = 1) { appPreferences.setPieChartByAccount(false) }
    }

    @Test
    fun `a split the phone can't keep says so, and the page is split as it was`() {
        // given
        coEvery { appPreferences.setPieChartByAccount(any()) } throws IOException("No space left on device")

        // then
        open(BudgetPageEvent.OnBreakdown(Breakdown.Accounts)) { breakdown shouldBe Breakdown.Categories }
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
    }

    // The page loads as it shows, then takes the [events].
    private fun open(vararg events: BudgetPageEvent, verify: BudgetPageState.() -> Unit = {}) =
        viewModel.runTest(
            events = listOf(BudgetPageEvent.OnStart(screen)) + events,
            context = paparazzi.context,
            verify = verify,
        )

    // Every state the page goes through while [actions] happen.
    private fun states(actions: () -> Unit): List<BudgetPageState> {
        val states = mutableListOf<BudgetPageState>()
        runComposeTest(
            present = { viewModel.uiState().also { states += it } },
            actions = actions,
            context = paparazzi.context,
        ) {}
        return states
    }

    private fun renamed(budget: Budget, name: String, amount: Double) = budget.copy(
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(amount),
    )

    private companion object {
        const val Cent = 0.005

        // Another budget, for rent, of which nothing was spent.
        val Gifts = foodBudget(amount = 50.0, name = "Gifts").copy(
            id = BudgetId(UUID.randomUUID()),
            categories = listOf(Rent.id),
        )
    }
}
