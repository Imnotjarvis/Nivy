package com.nivy.reports

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Gray
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpenseTransferPair
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.utils.getISOFormattedDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

@Stable
@HiltViewModel
class ReportViewModel @Inject constructor(
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val transactionRepository: TransactionRepository,
    private val periodState: PeriodState,
    private val exchangeUseCase: ExchangeUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val currencyRepository: CurrencyRepository,
    private val tagRepository: TagRepository,
    private val exportCsvUseCase: ExportCsvUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val features: Features,
    private val resourceProvider: ResourceProvider,
    private val dispatchers: DispatchersProvider,
    private val toaster: Toaster,
    private val userWrites: UserWrites,
) : ComposeViewModel<ReportScreenState, ReportScreenEvent>() {
    private val unSpecifiedCategory =
        Category(
            name = NotBlankTrimmedString.unsafe(resourceProvider.getString(R.string.unspecified)),
            color = ColorInt(Gray.toArgb()),
            icon = null,
            id = CategoryId(UUID.randomUUID()),
            orderNum = 0.0,
        )
    private var baseCurrency by mutableStateOf("")
    private var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private var historyIncomeExpense by mutableStateOf(IncomeExpenseTransferPair.zero())
    private var filter by mutableStateOf<ReportFilter?>(null)
    private var balance by mutableDoubleStateOf(0.0)
    private var income by mutableDoubleStateOf(0.0)
    private var expenses by mutableDoubleStateOf(0.0)
    private var upcomingIncome by mutableDoubleStateOf(0.0)
    private var upcomingExpenses by mutableDoubleStateOf(0.0)
    private var overdueIncome by mutableDoubleStateOf(0.0)
    private var overdueExpenses by mutableDoubleStateOf(0.0)
    private var history by mutableStateOf<ImmutableList<TransactionHistoryItem>>(persistentListOf())
    private var upcomingTransactions by
    mutableStateOf<ImmutableList<Transaction>>(persistentListOf())
    private var overdueTransactions by
    mutableStateOf<ImmutableList<Transaction>>(persistentListOf())
    private var accounts by mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private var upcomingExpanded by mutableStateOf(false)
    private var overdueExpanded by mutableStateOf(false)
    private var loading by mutableStateOf(false)
    private var accountIdFilters by mutableStateOf<ImmutableList<UUID>>(persistentListOf())
    private var transactions by mutableStateOf<ImmutableList<Transaction>>(persistentListOf())
    private var filterOverlayVisible by mutableStateOf(false)
    private var showTransfersAsIncExpCheckbox by mutableStateOf(false)
    private var treatTransfersAsIncExp by mutableStateOf(false)
    private var allTags by mutableStateOf<ImmutableList<Tag>>(persistentListOf())

    // The filter chosen last, shown once it's loaded, and its loading.
    private var chosenFilter: ReportFilter? = null
    private var filterJob: Job? = null

    // What's typed in the search of the tags, and its search.
    private var tagQuery = ""
    private var tagSearchJob: Job? = null
    private val tagSearchDebounceTimeInMills: Long = 500

    @Composable
    fun getShouldShowAccountSpecificColorInTransactions(): Boolean {
        return features.showAccountColorsInTransactions.asEnabledState()
    }

    @Composable
    override fun uiState(): ReportScreenState {
        PageLoadEffect { opening ->
            // The tags' search opens empty, so their list starts whole.
            if (opening) tagQuery = ""
            start()
        }

        return ReportScreenState(
            categories = categories,
            accounts = accounts,
            accountIdFilters = accountIdFilters,
            balance = balance,
            baseCurrency = baseCurrency,
            expenses = expenses,
            // Read whether or not the totals count them: the cash flow always does.
            transfersIn = historyIncomeExpense.transferIncome.toDouble(),
            transfersOut = historyIncomeExpense.transferExpense.toDouble(),
            filter = filter,
            filterOverlayVisible = filterOverlayVisible,
            history = history,
            income = income,
            loading = loading,
            overdueExpanded = overdueExpanded,
            overdueExpenses = overdueExpenses,
            overdueIncome = overdueIncome,
            overdueTransactions = overdueTransactions,
            showTransfersAsIncExpCheckbox = showTransfersAsIncExpCheckbox,
            transactions = transactions,
            treatTransfersAsIncExp = treatTransfersAsIncExp,
            upcomingExpanded = upcomingExpanded,
            upcomingExpenses = upcomingExpenses,
            upcomingIncome = upcomingIncome,
            upcomingTransactions = upcomingTransactions,
            allTags = allTags,
            showAccountColorsInTransactions = getShouldShowAccountSpecificColorInTransactions(),
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
        )
    }

    override fun onEvent(event: ReportScreenEvent) {
        viewModelScope.launch {
            when (event) {
                is ReportScreenEvent.OnFilter -> chooseFilter(event.filter)
                is ReportScreenEvent.OnExport -> export(event.context)
                is ReportScreenEvent.OnPayOrGet -> payOrGet(event.transaction)
                is ReportScreenEvent.SkipTransaction -> skipTransactions(listOf(event.transaction))
                is ReportScreenEvent.SkipTransactions -> skipTransactions(event.transactions)
                is ReportScreenEvent.OnOverdueExpanded -> setOverdueExpandedValue(event.overdueExpanded)
                is ReportScreenEvent.OnUpcomingExpanded -> setUpcomingExpandedValue(event.upcomingExpanded)
                is ReportScreenEvent.OnFilterOverlayVisible -> setFilterOverlayVisibleValue(event.filterOverlayVisible)
                is ReportScreenEvent.OnTreatTransfersAsIncomeExpense -> onTreatTransfersAsIncomeExpense(
                    event.transfersAsIncomeExpense
                )

                is ReportScreenEvent.OnTagSearch -> onTagSearch(event.data)
            }
        }
    }

    // Each keystroke replaces the search still waiting: only what was typed last is searched, once
    // typing pauses.
    private fun onTagSearch(query: String) {
        tagQuery = query
        tagSearchJob?.cancel()
        tagSearchJob = viewModelScope.launch(dispatchers.io) {
            delay(tagSearchDebounceTimeInMills)
            allTags = searchedTags()
        }
    }

    // The tags the search finds: all of them while nothing is typed in it.
    private suspend fun searchedTags(): ImmutableList<Tag> = NotBlankTrimmedString.from(tagQuery.lowercase())
        .fold(
            ifRight = { tagRepository.findByText(text = it.value) },
            ifLeft = { tagRepository.findAll() },
        )
        .toImmutableList()

    private fun start() {
        viewModelScope.launch {
            baseCurrency = currencyRepository.getBaseCurrency().code
            accounts = accountRepository.findAll().toImmutableList()
            categories =
                (listOf(unSpecifiedCategory) + categoryRepository.findAll()).toImmutableList()
            allTags = searchedTags()
            // Data may have changed since the report was last shown.
            chosenFilter?.let(::chooseFilter)
        }
    }

    // Of two filters in quick succession the last one is shown: the first stops loading.
    private fun chooseFilter(reportFilter: ReportFilter?) {
        if (reportFilter?.validate() == false) return
        chosenFilter = reportFilter
        filterJob?.cancel()
        filterJob = viewModelScope.launch(dispatchers.io) {
            loading = reportFilter != null
            if (reportFilter == null) {
                // The transfers checkbox recomputes the totals from it.
                historyIncomeExpense = IncomeExpenseTransferPair.zero()
                setReportValues(
                    income = 0.00,
                    expense = 0.00,
                    upcomingIncomeExpenseTransferPair = IncomeExpenseTransferPair.zero(),
                    overDueIncomeExpenseTransferPair = IncomeExpenseTransferPair.zero(),
                    history = persistentListOf(),
                    upcomingTransactions = persistentListOf(),
                    overdueTransactions = persistentListOf(),
                    accounts = accountRepository.findAll().toImmutableList(),
                    reportFilter = null,
                    accountIdFilters = persistentListOf(),
                    transactions = persistentListOf(),
                    balanceValue = 0.00
                )
                return@launch
            }

            val tempAccounts = reportFilter.accounts
            val baseCurrency = baseCurrency

            val transactionsList = filterTransactions(
                baseCurrency = baseCurrency,
                filter = reportFilter
            )

            // History, totals and the pie charts count what was paid, as Home does. Unpaid planned
            // payments are listed under Upcoming and Overdue below.
            val settledTransactions = transactionsList.filter { it.settled }.toImmutableList()
            val tempHistory = settledTransactions
                .sortedByDescending { it.time }

            val historyWithDateDividers = async {
                transactionsWithDateDividersUseCase.withDateDividers(
                    baseCurrency = baseCurrency,
                    transactions = tempHistory
                )
            }

            historyIncomeExpense = transactionsIncomeExpenseUseCase.incomeExpense(
                transactions = tempHistory,
                accounts = tempAccounts,
                baseCurrency = baseCurrency
            )

            val tempIncome = historyIncomeExpense.income.toDouble() +
                    if (treatTransfersAsIncExp) historyIncomeExpense.transferIncome.toDouble() else 0.0

            val tempExpenses = historyIncomeExpense.expense.toDouble() +
                    if (treatTransfersAsIncExp) historyIncomeExpense.transferExpense.toDouble() else 0.0

            val tempBalance = calculateBalance(historyIncomeExpense).toDouble()

            // Due today counts as upcoming, earlier days as overdue, as everywhere else.
            val upcomingTransactionsList = transactionsList.filterUpcoming(timeProvider)
                .sortedBy { it.time }
                .toImmutableList()

            // What's due reaches the balance, left out of the statistics or not: it all counts.
            val upcomingIncomeExpense = transactionsIncomeExpenseUseCase.incomeExpense(
                transactions = upcomingTransactionsList,
                accounts = tempAccounts,
                baseCurrency = baseCurrency,
                countLeftOut = true,
            )
            // Overdue
            val overdue = transactionsList.filterOverdue(timeProvider)
                .sortedByDescending { it.time }
                .toImmutableList()
            val overdueIncomeExpense = transactionsIncomeExpenseUseCase.incomeExpense(
                transactions = overdue,
                accounts = tempAccounts,
                baseCurrency = baseCurrency,
                countLeftOut = true,
            )

            setReportValues(
                income = tempIncome,
                expense = tempExpenses,
                upcomingIncomeExpenseTransferPair = upcomingIncomeExpense,
                overDueIncomeExpenseTransferPair = overdueIncomeExpense,
                history = historyWithDateDividers.await().toImmutableList(),
                upcomingTransactions = upcomingTransactionsList,
                overdueTransactions = overdue,
                // All of them: the filter lists every account to pick from.
                accounts = accountRepository.findAll().toImmutableList(),
                reportFilter = reportFilter,
                accountIdFilters = reportFilter.accounts.map { it.id.value }.toImmutableList(),
                transactions = settledTransactions,
                balanceValue = tempBalance
            )

            loading = false
        }
    }

    private fun setReportValues(
        income: Double,
        expense: Double,
        upcomingIncomeExpenseTransferPair: IncomeExpenseTransferPair,
        overDueIncomeExpenseTransferPair: IncomeExpenseTransferPair,
        history: ImmutableList<TransactionHistoryItem>,
        upcomingTransactions: ImmutableList<Transaction>,
        overdueTransactions: ImmutableList<Transaction>,
        accounts: ImmutableList<Account>,
        reportFilter: ReportFilter? = null,
        accountIdFilters: ImmutableList<UUID>,
        transactions: ImmutableList<Transaction>,
        balanceValue: Double
    ) {
        this.income = income
        this.expenses = expense
        this.upcomingExpenses = upcomingIncomeExpenseTransferPair.expense.toDouble()
        this.upcomingIncome = upcomingIncomeExpenseTransferPair.income.toDouble()
        this.overdueIncome = overDueIncomeExpenseTransferPair.income.toDouble()
        this.overdueExpenses = overDueIncomeExpenseTransferPair.expense.toDouble()
        this.history = history
        this.upcomingTransactions = upcomingTransactions
        this.overdueTransactions = overdueTransactions
        this.accounts = accounts
        this.filter = reportFilter
        this.accountIdFilters = accountIdFilters
        this.transactions = transactions
        this.balance = balanceValue
        this.showTransfersAsIncExpCheckbox =
            reportFilter?.trnTypes?.contains(TransactionType.TRANSFER) ?: false
    }

    // One pass that applies each of the report filter's criteria.
    @Suppress("CyclomaticComplexMethod")
    private suspend fun filterTransactions(
        baseCurrency: String,
        filter: ReportFilter,
    ): ImmutableList<Transaction> {
        val filterAccountIds = filter.accounts.map { it.id.value }
        val filterCategoryIds =
            filter.categories.map { if (it.id.value == unSpecifiedCategory.id.value) null else it.id }
        val filterRange =
            filter.period?.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)

        val transactions = if (filter.includedTags.isNotEmpty()) {
            tagRepository.findByAllAssociatedIdForTagId(filter.includedTags)
                .asSequence()
                .flatMap { it.value }
                .map { TransactionId(it.associatedId.value) }
                .distinct()
                .toList()
                .let {
                    transactionRepository.findByIds(it)
                }
        } else {
            transactionRepository.findAll()
        }

        val excludedByTag = if (filter.excludedTags.isNotEmpty()) {
            tagRepository.findByAllAssociatedIdForTagId(filter.excludedTags).values.flatten()
                .mapTo(HashSet()) { it.associatedId.value }
        } else {
            emptySet()
        }

        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        return transactions
            .filter { it.id.value !in excludedByTag }
            .filter { filter.trnTypes.contains(it.getTransactionType()) }
            .filter {
                // Filter by Time Period

                filterRange ?: return@filter false

                filterRange.includes(it.time)
            }
            .filter { trn ->
                // Filter by Accounts
                when (trn) {
                    is Transfer -> {
                        filterAccountIds.contains(trn.fromAccount.value) || // Transfers Out
                                (filterAccountIds.contains(trn.toAccount.value)) // Transfers In
                    }

                    is Expense -> {
                        filterAccountIds.contains(trn.account.value)
                    }

                    is Income -> {
                        filterAccountIds.contains(trn.account.value)
                    }
                }
            }
            .filter { trn ->
                // Filter by Categories

                filterCategoryIds.contains(trn.category) || trn is Transfer
            }
            .filter {
                // Filter by Amount
                // !NOTE: Amount must be converted to baseCurrency amount

                val trnAmountBaseCurrency = rates.inBase(it.getFromValue())

                (filter.minAmount == null || trnAmountBaseCurrency >= filter.minAmount) &&
                        (filter.maxAmount == null || trnAmountBaseCurrency <= filter.maxAmount)
            }
            .filter {
                // Filter by Included Keywords

                val includeKeywords = filter.includeKeywords
                if (includeKeywords.isEmpty()) return@filter true

                it.title?.let { title ->
                    includeKeywords.forEach { keyword ->
                        if (title.value.containsLowercase(keyword)) {
                            return@filter true
                        }
                    }
                }

                it.description?.let { description ->
                    includeKeywords.forEach { keyword ->
                        if (description.value.containsLowercase(keyword)) {
                            return@filter true
                        }
                    }
                }

                false
            }
            .filter {
                // Filter by Excluded Keywords

                val excludedKeywords = filter.excludeKeywords
                if (excludedKeywords.isEmpty()) return@filter true

                it.title?.let { title ->
                    excludedKeywords.forEach { keyword ->
                        if (title.value.containsLowercase(keyword)) {
                            return@filter false
                        }
                    }
                }
                it.description?.let { description ->
                    excludedKeywords.forEach { keyword ->
                        if (description.value.containsLowercase(keyword)) {
                            return@filter false
                        }
                    }
                }
                true
            }.toImmutableList()
    }

    private fun String.containsLowercase(anotherString: String): Boolean {
        return this.lowercase().contains(anotherString.lowercase())
    }

    private fun calculateBalance(incomeExpenseTransferPair: IncomeExpenseTransferPair): BigDecimal {
        return with(incomeExpenseTransferPair) { income + transferIncome - expense - transferExpense }
    }

    private suspend fun export(context: Context) {
        val filter = filter ?: return
        if (!filter.validate()) return

        val rootScreen = context as RootScreen
        rootScreen.createNewFile(
            "NivyReport-${
                timeProvider.localNow().getISOFormattedDateTime()
            }.csv"
        ) { fileUri ->
            viewModelScope.launch {
                loading = true

                exportCsvUseCase.exportToFile(
                    outputFile = fileUri,
                    exportScope = {
                        filterTransactions(
                            baseCurrency = baseCurrency,
                            filter = filter
                        )
                    }
                ).fold(
                    ifLeft = { toaster.show(R.string.msg_export_failed) },
                    ifRight = { rootScreen.shareFile(fileUri, "text/csv") },
                )

                loading = false
            }
        }
    }

    private fun setUpcomingExpandedValue(expanded: Boolean) {
        upcomingExpanded = expanded
    }

    private fun setOverdueExpandedValue(expanded: Boolean) {
        overdueExpanded = expanded
    }

    private suspend fun payOrGet(transaction: Transaction) {
        if (userWrites.save(R.string.msg_change_not_saved) { dueTransactionsUseCase.pay(transaction) }) reloadReport()
    }

    private fun setFilterOverlayVisibleValue(visible: Boolean) {
        filterOverlayVisible = visible
    }

    private fun onTreatTransfersAsIncomeExpense(transfersAsIncExp: Boolean) {
        income = historyIncomeExpense.income.toDouble() +
                if (transfersAsIncExp) historyIncomeExpense.transferIncome.toDouble() else 0.0
        expenses = historyIncomeExpense.expense.toDouble() +
                if (transfersAsIncExp) historyIncomeExpense.transferExpense.toDouble() else 0.0
        treatTransfersAsIncExp = transfersAsIncExp
    }

    private suspend fun skipTransactions(transactions: List<Transaction>) {
        if (userWrites.run(R.string.msg_change_not_saved) { dueTransactionsUseCase.skip(transactions) }) reloadReport()
    }

    // start() reads the data again and applies the filter to it.
    private fun reloadReport() = start()
}
