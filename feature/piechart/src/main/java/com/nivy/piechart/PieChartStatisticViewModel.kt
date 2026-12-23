package com.nivy.piechart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.data.model.expensesIn
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.utils.ioThread
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.BudgetPage
import com.nivy.data.repository.CategoryRepository
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class PieChartStatisticViewModel @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val periodState: PeriodState,
    private val pieChartUseCase: PieChartUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val features: Features,
    private val transactionRepository: TransactionRepository,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<PieChartStatisticState, PieChartStatisticEvent>() {

    private var treatTransfersAsIncomeExpense by mutableStateOf(false)
    private var transactionType by mutableStateOf(TransactionType.INCOME)
    private var period by mutableStateOf(TimePeriod())
    private var contentPeriod by mutableStateOf<TimePeriod?>(null)

    // The page whose chart the state holds: one view model serves expenses, income and budgets' pages.
    private var contentScreen: PieChartStatisticScreen? = null
    private var baseCurrency by mutableStateOf("")
    private var totalAmount by mutableDoubleStateOf(0.0)
    private var leftOut by mutableDoubleStateOf(0.0)
    private var categoryAmounts by mutableStateOf<ImmutableList<CategoryAmount>>(persistentListOf())
    private var selectedCategory by mutableStateOf<SelectedCategory?>(null)
    private var accountIdFilterList by mutableStateOf<ImmutableList<UUID>>(persistentListOf())
    private var showCloseButtonOnly by mutableStateOf(false)
    private var choosePeriodModal by mutableStateOf<ChoosePeriodModalData?>(null)
    private var budgetPage by mutableStateOf<BudgetPage?>(null)
    private var history by mutableStateOf<ImmutableList<TransactionHistoryItem>>(persistentListOf())
    private var baseData by mutableStateOf(AppBaseData("", persistentListOf(), persistentListOf()))
    private var breakdown by mutableStateOf(Breakdown.Categories)
    private var showBreakdownToggle by mutableStateOf(false)
    private var accountAmounts by mutableStateOf<ImmutableList<AccountAmount>>(persistentListOf())
    private var selectedAccount by mutableStateOf<Account?>(null)

    // What the chart is given to draw, rather than a period's transactions: a budget's expenses, or a
    // report's or a search's transactions. Null without. No screen reads it; one load sets it and the
    // next ones read it, each on a thread of its own.
    @Volatile
    private var given: List<Transaction>? = null

    @Composable
    override fun uiState(): PieChartStatisticState {
        return PieChartStatisticState(
            transactionType = transactionType,
            period = period,
            baseCurrency = baseCurrency,
            totalAmount = totalAmount,
            categoryAmounts = categoryAmounts,
            selectedCategory = selectedCategory,
            accountIdFilterList = accountIdFilterList,
            showCloseButtonOnly = showCloseButtonOnly,
            choosePeriodModal = choosePeriodModal,
            budgetPage = budgetPage,
            history = history,
            baseData = baseData,
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
            showAccountColors = features.showAccountColorsInTransactions.asEnabledState(),
            // By account only where there's more than one to split by.
            breakdown = if (showBreakdownToggle) breakdown else Breakdown.Categories,
            showBreakdownToggle = showBreakdownToggle,
            accountAmounts = accountAmounts,
            selectedAccount = selectedAccount,
            // What the view model holds is left from the last time the screen showed: since the month
            // changed elsewhere, it's another month's until this one loads. Read once per composition
            // is enough: the screen's is new each time it appears, and a month picked on it writes the
            // content period here once its chart is loaded.
            contentPeriod = contentPeriod?.takeIf { it == periodState.selected },
            leftOut = leftOut,
        )
    }

    override fun onEvent(event: PieChartStatisticEvent) {
        viewModelScope.launch(dispatchers.default) {
            when (event) {
                is PieChartStatisticEvent.OnSelectNextMonth -> nextMonth()
                is PieChartStatisticEvent.OnSelectPreviousMonth -> previousMonth()
                is PieChartStatisticEvent.OnSetPeriod -> onSetPeriod(event.timePeriod)
                is PieChartStatisticEvent.OnShowMonthModal -> configureMonthModal(event.timePeriod)
                is PieChartStatisticEvent.OnCategoryClicked -> onCategoryClicked(event.selection)
                is PieChartStatisticEvent.OnBreakdownSelected -> onBreakdownSelected(event.breakdown)
                is PieChartStatisticEvent.OnAccountClicked -> onAccountClicked(event.account)
                is PieChartStatisticEvent.OnStart -> start(event.screen, event.opening)
            }
        }
    }

    private var loadJob: Job? = null

    // A newer load replaces one still running, which would otherwise put back what it read: a month
    // chosen after another would turn back into the other one when its load ended last.
    private fun loadLatest(load: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch(dispatchers.default) { load() }
    }

    private fun start(screen: PieChartStatisticScreen, opening: Boolean) {
        loadLatest {
            // Another month's or another page's chart is held: until this one's is loaded, it isn't whole.
            if (periodState.selected != contentPeriod || screen != contentScreen) contentPeriod = null
            budgetPage = screen.budgetPage
            // The split last chosen, by category or by account.
            breakdown = if (appPreferences.pieChartByAccount()) Breakdown.Accounts else Breakdown.Categories
            // Read each time the page shows, so one edited or deleted from it shows as it is now.
            val budgetExpenses = screen.budgetPage?.let { page ->
                page.budget.expensesIn(transactionRepository.findAllBetween(page.range.from, page.range.to))
            }
            val listed = screen.transactions.takeIf { it.isNotEmpty() }?.let {
                // As the report or the search has just read them, unless the page showed them before.
                if (opening && screen != contentScreen) it else it.asTheyAreNow()
            }
            startInternally(
                period = periodState.selected,
                type = screen.type,
                // The budget's own accounts: the chart then counts all its expenses, as the budget does.
                accountIdFilterList = budgetExpenses?.map { it.account.value }?.distinct()?.toImmutableList()
                    ?: screen.accountList,
                given = budgetExpenses ?: listed,
                transfersAsIncomeExpenseValue = screen.treatTransfersAsIncomeExpense,
                keepsSelection = !opening,
            )
            contentScreen = screen
        }
    }

    // Without those deleted since, and those no longer paid, as Undo leaves them.
    private suspend fun List<Transaction>.asTheyAreNow(): List<Transaction> =
        transactionRepository.findByIds(map { it.id }).filter { it.settled }.sortedByDescending { it.time }

    private suspend fun startInternally(
        period: TimePeriod,
        type: TransactionType,
        accountIdFilterList: ImmutableList<UUID>,
        given: List<Transaction>?,
        transfersAsIncomeExpenseValue: Boolean,
        keepsSelection: Boolean,
    ) {
        initialise(period, type, accountIdFilterList, given)
        treatTransfersAsIncomeExpense = transfersAsIncomeExpenseValue
        load(periodValue = period, keepsSelection)
    }

    private suspend fun initialise(
        periodValue: TimePeriod,
        type: TransactionType,
        accountIdFilterListValue: ImmutableList<UUID>,
        givenValue: List<Transaction>?
    ) {
        val baseCurrencyValue = currencyRepository.getBaseCurrency().code

        period = periodValue
        transactionType = type
        accountIdFilterList = accountIdFilterListValue
        given = givenValue
        showCloseButtonOnly = givenValue != null
        baseCurrency = baseCurrencyValue
    }

    private suspend fun load(periodValue: TimePeriod, keepsSelection: Boolean = false) {
        val type = transactionType
        val accountIdFilterList = accountIdFilterList
        val given = given
        val baseCurrency = baseCurrency
        val range = periodValue.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        val treatTransferAsIncExp = appPreferences.transfersAsIncomeExpense() &&
            accountIdFilterList.isNotEmpty() && treatTransfersAsIncomeExpense

        val pieChartData = ioThread {
            pieChartUseCase.pieChart(
                baseCurrency = baseCurrency,
                range = range,
                type = type,
                accountIdFilterList = accountIdFilterList,
                treatTransferAsIncExp = treatTransferAsIncExp,
                existingTransactions = given.orEmpty(),
                onlyExisting = given != null,
            )
        }
        if (budgetPage != null) loadBudgetTransactions(baseCurrency, given.orEmpty())

        val totalAmountValue = pieChartData.totalAmount
        val categoryAmountsValue = pieChartData.categoryAmounts

        period = periodValue
        totalAmount = totalAmountValue
        leftOut = pieChartData.leftOut
        showCategories(
            categoryAmountsValue,
            selected = selectedCategory.takeIf { selected ->
                keepsSelection && categoryAmountsValue.any { it.category == selected?.category }
            },
        )
        showBreakdownToggle = pieChartData.accountsCovered > 1
        showAccounts(
            pieChartData.accountAmounts,
            selected = selectedAccount.takeIf { selected ->
                keepsSelection && pieChartData.accountAmounts.any { it.account == selected }
            },
        )
        // Written last: the screen shows the period's chart once all of it is there.
        contentPeriod = periodValue
    }

    // A budget's page lists its transactions under the chart, as Home lists its own.
    private suspend fun loadBudgetTransactions(baseCurrency: String, transactions: List<Transaction>) {
        baseData = AppBaseData(
            baseCurrency = baseCurrency,
            accounts = accountRepository.findAll().toImmutableList(),
            categories = categoryRepository.findAll().toImmutableList(),
        )
        history = transactionsWithDateDividersUseCase.withDateDividers(
            baseCurrency = baseCurrency,
            transactions = transactions
        ).toImmutableList()
    }

    private fun onSetPeriod(periodValue: TimePeriod) {
        periodState.select(periodValue)
        loadLatest { load(periodValue = periodValue) }
    }

    private fun nextMonth() {
        val month = period.month
        val year = period.year ?: timeProvider.localDateNow().year
        if (month != null) {
            val next = periodState.selectMonth(month, 1L, year)
            loadLatest { load(periodValue = next) }
        }
    }

    private fun previousMonth() {
        val month = period.month
        val year = period.year ?: timeProvider.localDateNow().year
        if (month != null) {
            val previous = periodState.selectMonth(month, -1L, year)
            loadLatest { load(periodValue = previous) }
        }
    }

    private suspend fun configureMonthModal(timePeriod: TimePeriod?) {
        val choosePeriodModalData = if (timePeriod != null) {
            ChoosePeriodModalData(period = timePeriod)
        } else {
            null
        }

        choosePeriodModal = choosePeriodModalData
    }

    // As an account's: a tap selects a category, Unspecified too; a second tap, or one off the slices,
    // clears it.
    private fun onCategoryClicked(clicked: SelectedCategory?) =
        showCategories(categoryAmounts, selected = clicked.takeIf { it != selectedCategory })

    // The largest first, after the selected category's row.
    private fun showCategories(amounts: List<CategoryAmount>, selected: SelectedCategory?) {
        categoryAmounts = amounts
            .sortedByDescending { it.amount }
            .sortedByDescending { selected != null && it.category == selected.category }
            .toImmutableList()
        selectedCategory = selected
    }

    // The other split starts with nothing selected, and is the one the chart opens with next time.
    private suspend fun onBreakdownSelected(value: Breakdown) {
        breakdown = value
        selectedCategory = null
        selectedAccount = null
        appPreferences.setPieChartByAccount(value == Breakdown.Accounts)
    }

    // As a category: a tap selects an account, again or off the slices clears it.
    private fun onAccountClicked(clickedAccount: Account?) =
        showAccounts(accountAmounts, selected = clickedAccount.takeIf { it != selectedAccount })

    // The largest first, after the selected account's row.
    private fun showAccounts(amounts: List<AccountAmount>, selected: Account?) {
        accountAmounts = amounts
            .sortedByDescending { it.amount }
            .sortedByDescending { selected != null && it.account == selected }
            .toImmutableList()
        selectedAccount = selected
    }
}
