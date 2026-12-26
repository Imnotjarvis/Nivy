package com.nivy.budgets

import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.range.BudgetSpent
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
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.ui.testing.ComposeViewModelTest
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
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/** The Budget tab's view model over budgets and transactions a test sets, on November 15, 2026. */
abstract class BudgetTabTest : ComposeViewModelTest() {
    protected val bank = account("Bank")
    protected val card = account("Card")
    protected val dollars = account("Dollars", Usd)
    protected val offBalance = account("Savings box", includeInBalance = false)

    protected val groceries = CategoryId(UUID.randomUUID())
    protected val rent = CategoryId(UUID.randomUUID())

    protected val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    protected val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)
    protected val appPreferences = mockk<AppPreferences>(relaxUnitFun = true)
    protected val transactionRepository = mockk<TransactionRepository>()
    protected val monthSplitUseCase = mockk<MonthSplitUseCase>()
    protected val budgetRangeUseCase = mockk<BudgetRangeUseCase>()
    protected val carriedOverUseCase = mockk<CarriedOverUseCase>()
    protected var budgets = listOf<Budget>()
    protected var transactions = listOf<Transaction>()

    protected val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    // The day the current month is counted from: a test moves it on, as the app stays open.
    protected var today: LocalDate = FixedTime.localDateNow()
    private val calendar = mockk<TimeProvider> { every { localDateNow() } answers { today } }
    private val periodState = PeriodState(calendar)
    protected val budgetsPeriod = BudgetsPeriod(periodState, calendar)
    protected lateinit var viewModel: BudgetViewModel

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
        // All time is September and October.
        coEvery { budgetRangeUseCase.range(any(), any(), any(), any(), any(), any()) } answers {
            sampleRange(budgets = arg(4))
        }
        viewModel = BudgetViewModel(
            appPreferences = appPreferences,
            budgetRepository = budgetRepository,
            deleteWithUndo = deleteWithUndo,
            periodState = periodState,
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
            budgetsPeriod = budgetsPeriod,
        )
    }

    // The Budget tab loads as it shows.
    protected fun openBudgets(vararg events: BudgetScreenEvent, verify: BudgetScreenState.() -> Unit = {}) =
        viewModel.runTest(
            events = listOf(BudgetScreenEvent.OnOpen) + events,
            context = paparazzi.context,
            verify = verify,
        )

    protected fun BudgetScreenState.spentOf(name: String): Double =
        budgets.single { it.budget.name.value == name }.spentAmount

    protected fun budget(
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

    protected fun expense(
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

    protected fun income(account: Account, amount: Double, time: String) = Income(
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

    protected fun transfer(from: Account, to: Account, amount: Double, time: String) = Transfer(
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

    protected companion object {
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
