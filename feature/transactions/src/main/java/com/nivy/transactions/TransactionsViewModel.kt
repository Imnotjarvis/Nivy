package com.nivy.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.AccountType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Transaction
import com.nivy.data.model.expensesIn
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.chartDays
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

// The transactions screen serves accounts and categories with their own stats and actions.
@Stable
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val periodState: PeriodState,
    private val accountLogic: AccountTransactionsLogic,
    private val nextDaysLoader: NextDaysLoader,
    private val categoryPeriodLoader: CategoryPeriodLoader,
    private val accountInvestmentData: AccountInvestmentData,
    private val accountCategoryDeletion: AccountCategoryDeletion,
    private val categoryCreator: CategoryCreator,
    private val accountCreator: AccountCreator,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val appPreferences: AppPreferences,
    private val accountTransactionsUseCase: AccountTransactionsUseCase,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val currencyRepository: CurrencyRepository,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val accountIncomeExpenseUseCase: AccountIncomeExpenseUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val creditCardRepository: CreditCardRepository,
    private val accountValueRepository: AccountValueRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val features: Features,
    private val userWrites: UserWrites,
    private val dispatchers: DispatchersProvider,
    private val nav: Navigation,
) : ComposeViewModel<TransactionsState, TransactionsEvent>() {

    private val period = mutableStateOf(periodState.selected)
    private val contentPeriod = mutableStateOf<TimePeriod?>(periodState.selected)

    // The page whose content the state holds: one view model serves every account's and category's.
    // None before the first load, whose content is the period's as it comes in.
    private var contentScreen: TransactionsScreen? = null
    private val categories = mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private val accounts = mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private val baseCurrency = mutableStateOf("")
    private val currency = mutableStateOf("")
    private val balance = mutableDoubleStateOf(0.0)
    private val balanceBaseCurrency = mutableStateOf<Double?>(null)
    private val income = mutableDoubleStateOf(0.0)
    private val expenses = mutableDoubleStateOf(0.0)

    // Upcoming
    private val upcoming = mutableStateOf<ImmutableList<Transaction>>(persistentListOf())
    private val upcomingIncome = mutableDoubleStateOf(0.0)
    private val upcomingExpenses = mutableDoubleStateOf(0.0)
    private val upcomingExpanded = mutableStateOf(false)

    // Overdue
    private val overdue = mutableStateOf<ImmutableList<Transaction>>(persistentListOf())
    private val overdueIncome = mutableDoubleStateOf(0.0)
    private val overdueExpenses = mutableDoubleStateOf(0.0)
    private val overdueExpanded = mutableStateOf(true)

    // History
    private val history =
        mutableStateOf<ImmutableList<TransactionHistoryItem>>(persistentListOf())

    private val account = mutableStateOf<Account?>(null)
    private val creditCards = mutableStateOf<ImmutableList<CreditCard>>(persistentListOf())
    private val category = mutableStateOf<Category?>(null)
    private val initWithTransactions = mutableStateOf(false)
    private val treatTransfersAsIncomeExpense = mutableStateOf(false)
    private val enableDeletionButton = mutableStateOf(false)
    private val skipAllModalVisible = mutableStateOf(false)
    private val deleteModal1Visible = mutableStateOf(false)
    private val choosePeriodModal = mutableStateOf<ChoosePeriodModalData?>(null)
    private val investment = mutableStateOf<InvestmentData?>(null)
    private val valuesExpanded = mutableStateOf(true)
    private val periodChart = mutableStateOf<PeriodChart?>(null)
    private val periodChartExpanded = mutableStateOf(true)

    // An account's next 30 days; none on a category's or a budget's page.
    private val nextDays = mutableStateOf<NextDays?>(null)

    private val categoryLoadState = CategoryLoadState(
        period = period,
        baseCurrency = baseCurrency,
        accounts = accounts,
        category = category,
        initWithTransactions = initWithTransactions,
        balance = balance,
        income = income,
        expenses = expenses,
        history = history,
        upcoming = upcoming,
        upcomingIncome = upcomingIncome,
        upcomingExpenses = upcomingExpenses,
        overdue = overdue,
        overdueIncome = overdueIncome,
        overdueExpenses = overdueExpenses,
        chart = periodChart,
    )

    @Composable
    override fun uiState(): TransactionsState {
        return TransactionsState(
            period = period.value,
            // What the view model holds is left from the last time a page showed: since the month
            // changed elsewhere, it's another month's until this one loads. Read once per composition
            // is enough: the page's is new each time it appears, and a month picked on it also clears
            // the content period here. A budget's page keeps to the budget's period.
            contentPeriod = contentPeriod.value?.takeIf {
                it == periodState.selected || contentScreen?.budgetPage != null
            },
            baseCurrency = baseCurrency.value,
            currency = currency.value,
            categories = categories.value,
            accounts = accounts.value,
            account = account.value,
            creditCards = creditCards.value,
            category = category.value,
            balance = balance.doubleValue,
            balanceBaseCurrency = balanceBaseCurrency.value,
            income = income.doubleValue,
            expenses = expenses.doubleValue,
            initWithTransactions = initWithTransactions.value,
            treatTransfersAsIncomeExpense = treatTransfersAsIncomeExpense.value,
            history = history.value,
            upcoming = upcoming.value,
            upcomingExpanded = upcomingExpanded.value,
            upcomingIncome = upcomingIncome.doubleValue,
            upcomingExpenses = upcomingExpenses.doubleValue,
            overdue = overdue.value,
            overdueExpanded = overdueExpanded.value,
            overdueIncome = overdueIncome.doubleValue,
            overdueExpenses = overdueExpenses.doubleValue,
            enableDeletionButton = enableDeletionButton.value,
            skipAllModalVisible = skipAllModalVisible.value,
            deleteModal1Visible = deleteModal1Visible.value,
            choosePeriodModal = choosePeriodModal.value,
            showAccountColorsInTransactions = getShouldShowAccountSpecificColorInTransactions(),
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
            investment = investment.value?.copy(valuesExpanded = valuesExpanded.value),
            periodChart = periodChart.value,
            periodChartExpanded = periodChartExpanded.value,
            nextDays = nextDays.value,
        )
    }

    @Composable
    fun getShouldShowAccountSpecificColorInTransactions(): Boolean {
        return features.showAccountColorsInTransactions.asEnabledState()
    }

    override fun onEvent(event: TransactionsEvent) {
        when (event) {
            is TransactionsEvent.Delete -> delete(event.screen)
            is TransactionsEvent.EditAccount -> editAccount(
                event.screen,
                event.account,
                event.newBalance,
                event.creditCards,
            )

            is TransactionsEvent.EditCategory -> editCategory(event.updatedCategory)
            is TransactionsEvent.NextMonth -> nextMonth(event.screen)
            is TransactionsEvent.PayOrGet -> payOrGet(event.screen, event.transaction)
            is TransactionsEvent.PreviousMonth -> previousMonth(event.screen)
            is TransactionsEvent.SetPeriod -> setPeriod(event.screen, event.period)
            is TransactionsEvent.SkipTransaction -> skipTransaction(event.screen, event.transaction)
            is TransactionsEvent.SkipTransactions -> skipTransactions(
                event.screen,
                event.transactions
            )

            is TransactionsEvent.UpdateAccountDeletionState -> updateAccountDeletionState(
                event.confirmationText
            )

            is TransactionsEvent.SetOverdueExpanded -> setOverdueExpanded(event.expanded)
            is TransactionsEvent.SetUpcomingExpanded -> setUpcomingExpanded(event.expanded)
            is TransactionsEvent.SetValuesExpanded -> valuesExpanded.value = event.expanded
            is TransactionsEvent.SetPeriodChartExpanded -> setPeriodChartExpanded(event.expanded)
            is TransactionsEvent.SaveValue -> saveValue(event.screen, event.value)
            is TransactionsEvent.DeleteValue -> deleteValue(event.screen, event.value)
            is TransactionsEvent.SetSkipAllModalVisible -> setSkipAllModalVisible(event.visible)
            is TransactionsEvent.OnDeleteModal1Visible -> setDeleteModal1Visible(event.delete)
            is TransactionsEvent.OnChoosePeriodModalData -> setChoosePeriodModalData(event.data)
        }
    }

    private suspend fun initForAccount(initialAccount: Account, budget: Budget?) {
        account.value = initialAccount
        creditCards.value = creditCardRepository.findByAccount(initialAccount.id).toImmutableList()
        val range = period.value.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        currency.value = initialAccount.asset.code

        val balanceOutput = accountBalanceUseCase.balance(
            account = initialAccount
        )
        val balanceValue = balanceOutput.balance.toDouble()
        balance.doubleValue = balanceValue
        investment.value = if (initialAccount.type == AccountType.INVESTMENT) {
            accountInvestmentData.investmentData(
                initialAccount,
                balanceValue,
                balanceOutput.gain?.toDouble(),
                balanceOutput.cash?.toDouble(),
                valuesExpanded.value,
            )
        } else {
            null
        }
        if (baseCurrency.value != currency.value) {
            balanceBaseCurrency.value = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency.value))
                .inBaseOrNull(balanceValue, AssetCode.unsafe(currency.value))
        }

        val includeTransfersInCalc = appPreferences.transfersAsIncomeExpense()

        // The account's transactions in the period, read once: its totals, history and chart all come from them.
        val accountTransactions = accountTransactionsUseCase.transactions(
            accountId = initialAccount.id.value,
            range = range.toCloseTimeRange()
        ).let { budget?.expensesIn(it) ?: it } // On a budget's page, only what the budget spent from it.
        val incomeExpensePair = accountIncomeExpenseUseCase.incomeExpenseOf(
            account = initialAccount,
            transactions = accountTransactions,
            includeTransfersInCalc = includeTransfersInCalc
        )
        income.doubleValue = incomeExpensePair.income.toDouble()
        expenses.doubleValue = incomeExpensePair.expense.toDouble()

        history.value = transactionsWithDateDividersUseCase.withDateDividers(
            baseCurrency = baseCurrency.value,
            transactions = accountTransactions.filter { it.settled }
        ).toImmutableList()
        periodChart.value = accountChartOf(initialAccount, range, accountTransactions, includeTransfersInCalc)

        accountLogic.loadDue(categoryLoadState, initialAccount, range, budget != null, dispatchers.io)
        // From the balance the page shows, whatever its period; a budget's page doesn't look ahead.
        nextDays.value = if (budget == null) nextDaysLoader.load(initialAccount, balanceValue) else null
    }

    /**
     * The [account]'s chart of the period's [range]: what its [transactions] brought in and took
     * out, as its income and expenses count them, [transfers] too when they count.
     */
    private fun accountChartOf(
        account: Account,
        range: FromToTimeRange,
        transactions: List<Transaction>,
        transfers: Boolean,
    ): PeriodChart? {
        val id = account.id.value
        fun amount(
            transaction: Transaction,
            own: (Transaction, UUID) -> BigDecimal,
            transfer: (Transaction, UUID) -> BigDecimal,
        ): Double = (own(transaction, id) + if (transfers) transfer(transaction, id) else BigDecimal.ZERO).toDouble()

        val flows = transactions.map {
            Flow(
                day = with(timeConverter) { it.time.toLocalDate() },
                income = amount(it, AccountValueFunctions::income, AccountValueFunctions::transferIncome),
                expense = amount(it, AccountValueFunctions::expense, AccountValueFunctions::transferExpense),
            )
        }
        val today = timeProvider.localDateNow()
        val days = range.chartDays(flows.minOfOrNull { it.day }, today, timeConverter) ?: return null
        return accountChart(days, today, flows)
    }

    /**
     * The page's account or category is gone: deleted on a page opened from this one, which went
     * back here. There's nothing to show, so this page goes back too.
     */
    private fun backFromGonePage() {
        nav.back()
    }

    private fun reset() {
        account.value = null
        category.value = null
        investment.value = null
        periodChart.value = null
        nextDays.value = null
    }

    private fun setUpcomingExpanded(expanded: Boolean) {
        upcomingExpanded.value = expanded
    }

    private fun setOverdueExpanded(expanded: Boolean) {
        overdueExpanded.value = expanded
    }

    // Kept for every account's and category's page from then on.
    private fun setPeriodChartExpanded(expanded: Boolean) {
        periodChartExpanded.value = expanded
        viewModelScope.launch { appPreferences.setPeriodChartExpanded(expanded) }
    }

    // A period chosen in the dialog is the one the app's screens show from then on.
    private fun setPeriod(
        screen: TransactionsScreen,
        period: TimePeriod,
    ) {
        periodState.select(period)
        start(
            screen = screen,
            timePeriod = period,
            reset = false
        )
    }

    private fun setSkipAllModalVisible(visible: Boolean) {
        skipAllModalVisible.value = visible
    }

    private fun nextMonth(screen: TransactionsScreen) {
        val month = period.value.month
        val year = period.value.year ?: timeProvider.localDateNow().year
        if (month != null) {
            start(
                screen = screen,
                timePeriod = periodState.selectMonth(month, 1L, year),
                reset = false
            )
        }
    }

    private fun previousMonth(screen: TransactionsScreen) {
        val month = period.value.month
        val year = period.value.year ?: timeProvider.localDateNow().year
        if (month != null) {
            start(
                screen = screen,
                timePeriod = periodState.selectMonth(month, -1L, year),
                reset = false
            )
        }
    }

    private fun delete(screen: TransactionsScreen) {
        viewModelScope.launch {
            userWrites.run(R.string.msg_change_not_saved) {
                when {
                    screen.accountId != null -> {
                        accountCategoryDeletion.deleteAccount(screen.accountId!!)
                    }

                    screen.categoryId != null -> {
                        accountCategoryDeletion.deleteCategory(screen.categoryId!!)
                    }
                }
            }
        }
    }

    private fun setDeleteModal1Visible(delete: Boolean) {
        deleteModal1Visible.value = delete
    }

    private fun setChoosePeriodModalData(data: ChoosePeriodModalData?) {
        choosePeriodModal.value = data
    }

    private fun editCategory(updatedCategory: Category) {
        viewModelScope.launch {
            categoryCreator.editCategory(updatedCategory) {
                category.value = it
            }
        }
    }

    private fun editAccount(
        screen: TransactionsScreen,
        account: Account,
        newBalance: Double,
        creditCards: List<CreditCard>?,
    ) {
        viewModelScope.launch {
            accountCreator.editAccount(account, newBalance, creditCards) {
                start(
                    screen = screen,
                    timePeriod = period.value,
                    reset = false
                )
            }
        }
    }

    private fun saveValue(screen: TransactionsScreen, value: AccountValue) {
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved) { accountValueRepository.save(value) }) {
                start(screen = screen, timePeriod = period.value, reset = false)
            }
        }
    }

    private fun deleteValue(screen: TransactionsScreen, value: AccountValue) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { accountValueRepository.deleteById(value.id) }) {
                start(screen = screen, timePeriod = period.value, reset = false)
            }
        }
    }

    private fun payOrGet(screen: TransactionsScreen, transaction: Transaction) {
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved) { dueTransactionsUseCase.pay(transaction) }) {
                start(screen = screen, reset = false)
            }
        }
    }

    private fun skipTransaction(screen: TransactionsScreen, transaction: Transaction) {
        skipTransactions(screen, listOf(transaction))
    }

    private fun skipTransactions(screen: TransactionsScreen, transactions: List<Transaction>) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { dueTransactionsUseCase.skip(transactions) }) {
                start(screen = screen, reset = false)
            }
        }
    }

    private fun updateAccountDeletionState(confirmationText: String) {
        enableDeletionButton.value = account.value?.name?.value == confirmationText ||
                category.value?.name?.value == confirmationText
    }

    private var loadJob: Job? = null

    // Whether the state holds [timePeriod]'s content of [screen], or the content coming in before the
    // first load ends.
    private fun holdsContent(screen: TransactionsScreen, timePeriod: TimePeriod): Boolean =
        timePeriod == contentPeriod.value && (contentScreen == null || contentScreen == screen)

    fun start(
        screen: TransactionsScreen,
        timePeriod: TimePeriod = periodState.selected,
        reset: Boolean = true,
    ) {
        if (reset) {
            reset()
        }

        // A newer load replaces one still running, which would otherwise put back what it read:
        // a month chosen after another would show the other one's figures.
        loadJob?.cancel()
        // A budget's page keeps to the budget's period, whichever the app's is.
        val pagePeriod = screen.budgetPage?.period() ?: timePeriod
        loadJob = viewModelScope.launch {
            period.value = pagePeriod
            // Another period's or another page's content is on its way: until all of it is, what the
            // state holds isn't whole.
            if (!holdsContent(screen, pagePeriod)) contentPeriod.value = null

            val baseCurrencyValue = currencyRepository.getBaseCurrency().code
            baseCurrency.value = baseCurrencyValue
            currency.value = baseCurrency.value

            categories.value = categoryRepository.findAll().toImmutableList()
            accounts.value = accountRepository.findAll().toImmutableList()
            // A budget's page's period controls do nothing, as on a page given its transactions.
            initWithTransactions.value = screen.budgetPage != null
            treatTransfersAsIncomeExpense.value = appPreferences.transfersAsIncomeExpense()
            periodChartExpanded.value = appPreferences.periodChartExpanded()

            when {
                screen.accountId != null -> {
                    val pageAccount = accountRepository.findById(AccountId(screen.accountId!!))
                        ?: return@launch backFromGonePage()
                    initForAccount(pageAccount, screen.budgetPage?.budget)
                }

                screen.categoryId != null && screen.transactions.isEmpty() -> {
                    val pageCategory = categoryRepository.findById(CategoryId(screen.categoryId!!))
                        ?: return@launch backFromGonePage()
                    categoryPeriodLoader.initForCategory(
                        categoryLoadState,
                        pageCategory,
                        screen.accountIdFilterList
                    )
                }
                // The pie chart's account transfers slice also has a category id: it's "unspecified".
                screen.categoryId != null && screen.transactions.isNotEmpty() &&
                        !screen.unspecifiedCategory -> {
                    val pageCategory = categoryRepository.findById(CategoryId(screen.categoryId!!))
                        ?: return@launch backFromGonePage()
                    categoryPeriodLoader.initForCategoryWithTransactions(
                        categoryLoadState,
                        pageCategory,
                        screen.accountIdFilterList,
                        screen.transactions
                    )
                }

                screen.unspecifiedCategory && screen.categoryId != null &&
                        screen.transactions.isNotEmpty() -> {
                    categoryPeriodLoader.initForAccountTransfersCategory(
                        categoryLoadState,
                        screen.accountIdFilterList,
                        screen.transactions
                    )
                }

                screen.unspecifiedCategory && screen.transactions.isNotEmpty() -> {
                    categoryPeriodLoader.initForUnspecifiedWithTransactions(
                        categoryLoadState,
                        screen.accountIdFilterList,
                        screen.transactions
                    )
                }

                screen.unspecifiedCategory -> {
                    categoryPeriodLoader.initForUnspecifiedCategory(categoryLoadState)
                }

                else -> error("no id provided")
            }
            // Written last: the page shows the period's content once all of it is there.
            contentScreen = screen
            contentPeriod.value = pagePeriod
        }
    }
}
