package com.nivy.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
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
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.investment.ValueRange
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.chartDays
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.CategoryCreator
import com.nivy.wallet.domain.logic.pay
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val transactionRepository: TransactionRepository,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val features: Features,
    private val userWrites: UserWrites,
    private val dispatchers: DispatchersProvider,
    private val nav: Navigation,
) : ComposeViewModel<TransactionsState, TransactionsEvent>() {

    // One view model serves every account's and category's page. It keeps those Back still leads to, for it
    // to show each as it was left, and the one that's open, last.
    private val pages = mutableStateOf<List<OpenPage>>(emptyList())

    // What the person opens, folds and answers on the page.
    private val upcomingExpanded = mutableStateOf(false)
    private val overdueExpanded = mutableStateOf(true)
    private val valuesExpanded = mutableStateOf(true)
    private val periodChartExpanded = mutableStateOf(true)
    private val enableDeletionButton = mutableStateOf(false)
    private val skipAllModalVisible = mutableStateOf(false)
    private val deleteModalVisible = mutableStateOf(false)
    private val budgetsDeletedToo = mutableStateOf<ImmutableList<String>>(persistentListOf())
    private val choosePeriodModal = mutableStateOf<ChoosePeriodModalData?>(null)

    /** The state of [screen]'s page, which isn't whole before all of it is read for the first time. */
    @Composable
    fun uiState(screen: TransactionsScreen): TransactionsState {
        val page = pageOf(screen)
        // What's typed in the account's dialog goes with the page, as while the app is locked, or as the phone is
        // turned: the dialog goes too, rather than come back as it opened.
        DisposableEffect(page) {
            onDispose { page?.accountModalData = null }
        }
        return stateOf(page)
    }

    @Composable
    override fun uiState(): TransactionsState = stateOf(pages.value.lastOrNull())

    @Composable
    private fun stateOf(page: OpenPage?): TransactionsState {
        val period = page?.period ?: periodState.selected
        val content = page?.content ?: PageContent()
        return TransactionsState(
            period = period,
            // The content is another month's while the one picked is on its way.
            contentPeriod = content.period?.takeIf { it == period },
            baseCurrency = content.baseCurrency,
            currency = content.currency,
            categories = content.categories,
            accounts = content.accounts,
            account = content.account,
            category = content.category,
            balance = content.balance,
            balanceBaseCurrency = content.balanceBaseCurrency,
            income = content.income,
            expenses = content.expenses,
            initWithTransactions = content.initWithTransactions,
            treatTransfersAsIncomeExpense = content.treatTransfersAsIncomeExpense,
            history = content.history,
            upcoming = content.upcoming.transactions,
            upcomingExpanded = upcomingExpanded.value,
            upcomingIncome = content.upcoming.income,
            upcomingExpenses = content.upcoming.expenses,
            overdue = content.overdue.transactions,
            overdueExpanded = overdueExpanded.value,
            overdueIncome = content.overdue.income,
            overdueExpenses = content.overdue.expenses,
            enableDeletionButton = enableDeletionButton.value,
            skipAllModalVisible = skipAllModalVisible.value,
            deleteModalVisible = deleteModalVisible.value,
            accountModalData = page?.accountModalData,
            savingAccount = page?.savingAccount == true,
            budgetsDeletedToo = budgetsDeletedToo.value,
            choosePeriodModal = choosePeriodModal.value,
            showAccountColorsInTransactions =
                features.showAccountColorsInTransactions.asEnabledState(),
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
            investment = content.investment,
            valueRange = page?.valueRange ?: ValueRange.All,
            valuePeriod = page?.valuePeriod,
            valuesExpanded = valuesExpanded.value,
            allValuesShown = page?.allValuesShown == true,
            periodChart = content.chart,
            periodChartExpanded = periodChartExpanded.value,
            nextDays = content.nextDays,
        )
    }

    // The page opened as [screen], the very one the back stack holds: opened again, it's another.
    private fun pageOf(screen: TransactionsScreen): OpenPage? = pages.value.find { it.screen === screen }

    override fun onEvent(event: TransactionsEvent) {
        when (event) {
            is TransactionsEvent.Delete -> delete(event.screen)
            is TransactionsEvent.EditAccount -> editAccount(event.account, event.newBalance, event.creditCards)
            is TransactionsEvent.EditCategory -> editCategory(event.updatedCategory)
            is TransactionsEvent.OnEditAccountClick -> openAccountDialog(event.adjustBalance)
            is TransactionsEvent.OnDismissAccountModal -> pages.value.lastOrNull()?.accountModalData = null
            is TransactionsEvent.NextMonth -> changeMonth(months = 1L)
            is TransactionsEvent.PayOrGet -> payOrGet(event.transaction)
            is TransactionsEvent.PreviousMonth -> changeMonth(months = -1L)
            is TransactionsEvent.SetPeriod -> setPeriod(event.period)
            is TransactionsEvent.SkipTransaction -> skipTransactions(listOf(event.transaction))
            is TransactionsEvent.SkipTransactions -> skipTransactions(event.transactions)
            is TransactionsEvent.UpdateAccountDeletionState -> updateAccountDeletionState(event.confirmationText)
            is TransactionsEvent.SetOverdueExpanded -> setOverdueExpanded(event.expanded)
            is TransactionsEvent.SetUpcomingExpanded -> setUpcomingExpanded(event.expanded)
            is TransactionsEvent.SetValueRange -> setValueRange(event.range)
            is TransactionsEvent.SetValuesExpanded -> valuesExpanded.value = event.expanded
            is TransactionsEvent.ShowAllValues -> pages.value.lastOrNull()?.allValuesShown = true
            is TransactionsEvent.SetPeriodChartExpanded -> setPeriodChartExpanded(event.expanded)
            is TransactionsEvent.SaveValue -> saveValue(event.value)
            is TransactionsEvent.DeleteValue -> deleteValue(event.value)
            is TransactionsEvent.SetSkipAllModalVisible -> setSkipAllModalVisible(event.visible)
            is TransactionsEvent.OnDeleteModalVisible -> setDeleteModalVisible(event.delete)
            is TransactionsEvent.OnChoosePeriodModalData -> setChoosePeriodModalData(event.data)
        }
    }

    // All that [screen]'s page shows of [period]; null when its account or category is gone: deleted on a
    // page opened from this one, which went back here.
    private suspend fun read(screen: TransactionsScreen, period: TimePeriod): PageContent? {
        val baseCurrency = currencyRepository.getBaseCurrency().code
        val page = PageContent(
            period = period,
            baseCurrency = baseCurrency,
            currency = baseCurrency,
            categories = categoryRepository.findAll().toImmutableList(),
            accounts = accountRepository.findAll().toImmutableList(),
            // A budget's page's period controls do nothing, as on a page given its transactions.
            initWithTransactions = screen.budgetPage != null,
            treatTransfersAsIncomeExpense = appPreferences.transfersAsIncomeExpense(),
        )
        val accountId = screen.accountId
        val categoryId = screen.categoryId
        return when {
            accountId != null -> accountRepository.findById(AccountId(accountId))
                ?.let { readAccount(page, it, period, screen.budgetPage?.budget) }

            // The pie chart's account transfers slice also has a category id: it's "unspecified".
            screen.unspecifiedCategory && categoryId != null && screen.transactions.isNotEmpty() ->
                categoryPeriodLoader.forAccountTransfers(page, screen.accountIdFilterList, screen.transactions)

            categoryId != null -> categoryRepository.findById(CategoryId(categoryId))
                ?.let { readCategory(page, it, screen) }

            screen.unspecifiedCategory -> readCategory(page, null, screen)

            else -> error("no id provided")
        }
    }

    // The [page] of [category], or of what has none, with what [screen] was opened with.
    private suspend fun readCategory(page: PageContent, category: Category?, screen: TransactionsScreen): PageContent =
        categoryPeriodLoader.forCategory(
            page = page,
            pageCategory = category,
            accountFilterList = screen.accountIdFilterList,
            given = screen.transactions,
            withoutPeriod = screen.withoutPeriod,
        )

    // The [page] of [account] in [period]; opened from a budget's page, with only what [budget] spent from it.
    private suspend fun readAccount(
        page: PageContent,
        account: Account,
        period: TimePeriod,
        budget: Budget?,
    ): PageContent {
        val range = period.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)
        val balance = accountBalanceUseCase.balance(account = account)
        val balanceValue = balance.balance.toDouble()
        val transfersCounted = page.treatTransfersAsIncomeExpense

        // The account's transactions in the period, read once: its totals, history and chart all come from them.
        val transactions = accountTransactionsUseCase.transactions(
            accountId = account.id.value,
            range = range.toCloseTimeRange()
        ).let { budget?.expensesIn(it) ?: it }
        val incomeExpense = accountIncomeExpenseUseCase.incomeExpenseOf(
            account = account,
            transactions = transactions,
            includeTransfersInCalc = transfersCounted
        )

        return page.copy(
            currency = account.asset.code,
            account = account,
            creditCards = creditCardRepository.findByAccount(account.id).toImmutableList(),
            balance = balanceValue,
            balanceBaseCurrency = if (account.asset.code == page.baseCurrency) {
                null
            } else {
                BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(page.baseCurrency))
                    .inBaseOrNull(balanceValue, account.asset)
            },
            investment = if (account.type == AccountType.INVESTMENT) {
                accountInvestmentData.investmentData(
                    account,
                    balanceValue,
                    balance.gain?.toDouble(),
                    balance.cash?.toDouble(),
                )
            } else {
                null
            },
            income = incomeExpense.income.toDouble(),
            expenses = incomeExpense.expense.toDouble(),
            history = transactionsWithDateDividersUseCase.withDateDividers(
                baseCurrency = page.baseCurrency,
                transactions = transactions.filter { it.settled }
            ).toImmutableList(),
            chart = accountChartOf(account, range, transactions, transfersCounted)?.copy(
                incomeKind = incomeExpense.incomeKind,
                expensesKind = incomeExpense.expenseKind,
            ),
            // A budget's page lists only what the budget spent, so nothing due, and doesn't look ahead.
            upcoming = if (budget == null) dueOf(accountLogic.upcoming(account, range), accountLogic::total) else Due(),
            overdue = if (budget == null) dueOf(accountLogic.overdue(account, range), accountLogic::total) else Due(),
            // From the balance the page shows, whatever its period.
            nextDays = if (budget == null) nextDaysLoader.load(account, balanceValue) else null,
        )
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

    private fun setUpcomingExpanded(expanded: Boolean) {
        upcomingExpanded.value = expanded
    }

    private fun setOverdueExpanded(expanded: Boolean) {
        overdueExpanded.value = expanded
    }

    // The graph's own, on this page alone. A period picked for it stays, for the next time one is.
    private fun setValueRange(range: ValueRange) {
        val page = pages.value.lastOrNull() ?: return
        page.valueRange = range
        if (range is ValueRange.Own) page.valuePeriod = range.period
    }

    // Kept for every account's and category's page from then on.
    private fun setPeriodChartExpanded(expanded: Boolean) {
        periodChartExpanded.value = expanded
        viewModelScope.launch {
            val saved = userWrites.run(R.string.msg_change_not_saved) {
                appPreferences.setPeriodChartExpanded(expanded)
            }
            if (!saved) periodChartExpanded.value = appPreferences.periodChartExpanded()
        }
    }

    // A period chosen in the dialog is the one the app's screens show from then on.
    private fun setPeriod(period: TimePeriod) {
        periodState.select(period)
        reload()
    }

    private fun setSkipAllModalVisible(visible: Boolean) {
        skipAllModalVisible.value = visible
    }

    // Goes [months] on from the month the page is on, or back.
    private fun changeMonth(months: Long) {
        val period = pages.value.lastOrNull()?.period ?: return
        if (periodState.selectMonth(period, months) != null) reload()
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

    private fun setDeleteModalVisible(visible: Boolean) {
        val content = pages.value.lastOrNull()?.content ?: return
        viewModelScope.launch {
            if (visible) {
                budgetsDeletedToo.value = accountCategoryDeletion
                    .budgetsDeletedWith(account = content.account?.id, category = content.category?.id)
                    .map { it.name.value }
                    .toImmutableList()
            }
            deleteModalVisible.value = visible
        }
    }

    private fun setChoosePeriodModalData(data: ChoosePeriodModalData?) {
        choosePeriodModal.value = data
    }

    private fun editCategory(updatedCategory: Category) {
        viewModelScope.launch {
            categoryCreator.editCategory(updatedCategory) { reload() }
        }
    }

    private fun openAccountDialog(adjustBalance: Boolean) {
        val page = pages.value.lastOrNull() ?: return
        val content = page.content
        val account = content.account ?: return
        viewModelScope.launch {
            page.accountModalData = AccountModalData(
                account = account,
                creditCards = content.creditCards,
                baseCurrency = content.currency,
                balance = content.balance,
                adjustBalanceMode = adjustBalance,
                autoFocusKeyboard = false,
                asksCurrencyChange = content.balance != 0.0 || transactionRepository.hasTransactions(account.id),
                loanCurrencies = loanTransactionsUseCase.loanCurrencies(account.id).map { it.code }.toSet(),
            )
        }
    }

    // The dialog closes once its account is saved: refused or not written, it stays open as typed. A second tap
    // on Save, while the first one's save runs or as it closes the dialog, does nothing.
    private fun editAccount(
        account: Account,
        newBalance: Double?,
        creditCards: List<CreditCard>?,
    ) {
        val page = pages.value.lastOrNull() ?: return
        val dialog = page.accountModalData?.id
        if (dialog == null || page.savingAccount) return
        page.savingAccount = true
        viewModelScope.launch {
            try {
                accountCreator.editAccount(account, newBalance, creditCards) {
                    // Closed meanwhile, with another open since, it's not that one that closes.
                    if (page.accountModalData?.id == dialog) page.accountModalData = null
                    reload()
                }
            } finally {
                page.savingAccount = false
            }
        }
    }

    private fun saveValue(value: AccountValue) {
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved) { accountValueRepository.save(value) }) {
                reload()
            }
        }
    }

    private fun deleteValue(value: AccountValue) {
        val currency = pages.value.lastOrNull()?.content?.account?.asset ?: return
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.accountValue(value, currency) }) {
                reload()
            }
        }
    }

    private fun payOrGet(transaction: Transaction) {
        viewModelScope.launch {
            if (userWrites.pay(transaction, dueTransactionsUseCase)) reload()
        }
    }

    private fun skipTransactions(transactions: List<Transaction>) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { dueTransactionsUseCase.skip(transactions) }) {
                reload()
            }
        }
    }

    private fun updateAccountDeletionState(confirmationText: String) {
        val content = pages.value.lastOrNull()?.content ?: return
        enableDeletionButton.value = content.account?.name?.value == confirmationText ||
                content.category?.name?.value == confirmationText
    }

    /**
     * Reads [screen]'s page as it opens, and as Back comes to it, over [timePeriod], and shows it once all of
     * it is there. Until then it stays as it was left, and one just opened shows nothing.
     */
    fun start(
        screen: TransactionsScreen,
        timePeriod: TimePeriod = periodState.selected,
    ) {
        val page = pageOf(screen) ?: OpenPage(screen, timePeriod)
        val (behind, left) = (pages.value - page).partition { nav.isOpen(it.screen) }
        left.forEach { it.reading?.cancel() }
        pages.value = behind + page
        load(page, timePeriod)
    }

    // Reads the page that's open again after a change. It may be another than the one the change was made on,
    // when that's saved late: what changed may show on it too, and Back reads the other.
    private fun reload() {
        load(pages.value.lastOrNull() ?: return, periodState.selected)
    }

    private fun load(page: OpenPage, timePeriod: TimePeriod) {
        // A newer load replaces one still running, which would otherwise put back what it read:
        // a month chosen after another would show the other one's figures.
        page.reading?.cancel()
        page.reading = viewModelScope.launch {
            // A budget's page keeps to the budget's period, whichever the app's is.
            val period = page.screen.budgetPage?.period() ?: timePeriod
            page.period = period
            periodChartExpanded.value = appPreferences.periodChartExpanded()
            // Off the main thread from the first to the last: back on it between two of them, each would
            // wait for the page's opening to draw its next frame.
            page.content = withContext(dispatchers.io) { read(page.screen, period) }
                ?: return@launch nav.backFrom(page.screen)
        }
    }
}
