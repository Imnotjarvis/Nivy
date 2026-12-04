package com.nivy.budgets

import arrow.core.Some
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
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
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class BudgetViewModelTest : ComposeViewModelTest() {

    private val bank = account("Bank")
    private val card = account("Card")
    private val dollars = account("Dollars", Usd)
    private val offBalance = account("Savings box", includeInBalance = false)

    private val groceries = CategoryId(UUID.randomUUID())
    private val rent = CategoryId(UUID.randomUUID())

    private val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    private val appPreferences = mockk<AppPreferences>(relaxUnitFun = true)
    private val transactionRepository = mockk<TransactionRepository>()
    private var budgets = listOf<Budget>()
    private var transactions = listOf<Transaction>()
    private var savingsGoal = 0.0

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
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = savingsGoal, name = "")
        }
        viewModel = BudgetViewModel(
            appPreferences = appPreferences,
            budgetRepository = budgetRepository,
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
            userWrites = UserWrites(mockk(relaxed = true)),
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
    fun `spending in another currency counts in the base currency`() {
        budgets = listOf(budget("Dollars", accounts = listOf(dollars.id)))
        transactions = listOf(expense(dollars, 10.0, "2026-11-03T10:00:00Z"))

        openBudgets {
            spentOf("Dollars") shouldBe 5.0
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `the month saved its income less its expenses, transfers aside`() {
        savingsGoal = 500.0
        transactions = listOf(
            income(bank, 1000.0, "2026-11-01T10:00:00Z"),
            expense(card, 300.0, "2026-11-03T10:00:00Z"),
            expense(dollars, 100.0, "2026-11-04T10:00:00Z"),
            transfer(bank, card, 200.0, "2026-11-02T10:00:00Z"),
        )

        openBudgets {
            savings shouldBe SavingsGoal(goal = 500.0, saved = 650.0)
        }
    }

    @Test
    fun `savings leave out accounts outside the balance and unpaid transactions`() {
        transactions = listOf(
            income(offBalance, 1000.0, "2026-11-01T10:00:00Z"),
            expense(bank, 40.0, "2026-11-03T10:00:00Z"),
            expense(bank, 60.0, "2026-11-05T10:00:00Z", settled = false),
        )

        openBudgets {
            savings.saved shouldBe -40.0
        }
    }

    @Test
    fun `setting the savings goal stores it`() {
        openBudgets(BudgetScreenEvent.OnSetSavingsGoal(300.0))

        coVerify { appPreferences.setBufferAmount(300.0) }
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
    fun `the bar's + opens the dialog of a new budget, every account and category to pick from`() {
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

        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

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
