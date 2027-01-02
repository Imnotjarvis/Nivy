package com.nivy.reports

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getToAccount
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.sync.Identifiable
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
import com.nivy.reports.usecase.ReportCharts
import com.nivy.reports.usecase.ReportChartsUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.logic.pay
import com.nivy.wallet.domain.pure.data.IncomeExpenseTransferPair
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.utils.getISOFormattedDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val reportChartsUseCase: ReportChartsUseCase,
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

    // What the page shows, written whole once all of it is read: none of it is ever another filter's.
    private var content by mutableStateOf(Content())
    private var loading by mutableStateOf(false)
    private var upcomingExpanded by mutableStateOf(false)
    private var overdueExpanded by mutableStateOf(false)
    private var filterOverlayVisible by mutableStateOf(false)
    private var treatTransfersAsIncExp by mutableStateOf(false)
    private var allTags by mutableStateOf<ImmutableList<Tag>>(persistentListOf())

    // The filter chosen last, on the page once what it finds is read, and that reading.
    private var chosenFilter: ReportFilter? = null
    private var reading: Job? = null

    // What's typed in the search of the tags, and its search.
    private var tagQuery = ""
    private var tagSearchJob: Job? = null
    private val tagSearchDebounceTimeInMills: Long = 500

    @Composable
    override fun uiState(): ReportScreenState {
        PageLoadEffect { opening ->
            // The tags' search opens empty, so their list starts whole.
            if (opening) tagQuery = ""
            read()
        }

        val content = content
        val sums = content.sums
        // Read whether or not the totals count them: the cash flow always does.
        val transfersIn = sums.transferIncome.toDouble()
        val transfersOut = sums.transferExpense.toDouble()
        return ReportScreenState(
            categories = content.categories,
            accounts = content.accounts,
            accountIdFilters = content.filter?.accounts.orEmpty().map { it.id.value }.toImmutableList(),
            balance = with(sums) { income + transferIncome - expense - transferExpense }.toDouble(),
            baseCurrency = content.baseCurrency,
            expenses = sums.expense.toDouble() + if (treatTransfersAsIncExp) transfersOut else 0.0,
            transfersIn = transfersIn,
            transfersOut = transfersOut,
            charts = content.charts,
            filter = content.filter,
            filterOverlayVisible = filterOverlayVisible,
            history = content.history,
            income = sums.income.toDouble() + if (treatTransfersAsIncExp) transfersIn else 0.0,
            loading = loading,
            overdueExpanded = overdueExpanded,
            overdueExpenses = content.overdueSums.expense.toDouble(),
            overdueIncome = content.overdueSums.income.toDouble(),
            overdueTransactions = content.overdue,
            showTransfersAsIncExpCheckbox = transfersIn > 0 || transfersOut > 0,
            transactions = content.paid,
            treatTransfersAsIncExp = treatTransfersAsIncExp,
            upcomingExpanded = upcomingExpanded,
            upcomingExpenses = content.upcomingSums.expense.toDouble(),
            upcomingIncome = content.upcomingSums.income.toDouble(),
            upcomingTransactions = content.upcoming,
            allTags = allTags,
            showAccountColorsInTransactions = features.showAccountColorsInTransactions.asEnabledState(),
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
                is ReportScreenEvent.OnOverdueExpanded -> overdueExpanded = event.overdueExpanded
                is ReportScreenEvent.OnUpcomingExpanded -> upcomingExpanded = event.upcomingExpanded
                is ReportScreenEvent.OnFilterOverlayVisible -> filterOverlayVisible = event.filterOverlayVisible
                is ReportScreenEvent.OnTreatTransfersAsIncomeExpense ->
                    treatTransfersAsIncExp = event.transfersAsIncomeExpense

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

    private fun chooseFilter(filter: ReportFilter?) {
        if (filter?.validate() == false) return
        chosenFilter = filter
        // Only a filter that isn't on the page covers it: read again, the same one changes it at once.
        loading = filter != null && filter != content.filter
        if (filter == null) content = Content(content.baseCurrency, content.accounts, content.categories)
        read()
    }

    // Reads all the page shows, which may have changed since it was last read. Of two filters in quick
    // succession the last one is shown: the first is read no further.
    private fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            allTags = searchedTags()
            val read = withContext(dispatchers.io) { contentFor(chosenFilter) }
            content = read
            chosenFilter = read.filter
            loading = false
        }
    }

    private suspend fun contentFor(chosen: ReportFilter?): Content {
        val baseCurrency = currencyRepository.getBaseCurrency().code
        val accounts = accountRepository.findAll().toImmutableList()
        val categories = (listOf(unSpecifiedCategory) + categoryRepository.findAll()).toImmutableList()
        val page = Content(baseCurrency, accounts, categories)
        if (chosen == null) return page

        val tags = tagRepository.findAll().mapTo(HashSet()) { it.id }
        val filter = chosen.copy(
            accounts = chosen.accounts.asTheyAreNow(before = content.accounts, now = accounts),
            categories = chosen.categories.asTheyAreNow(before = content.categories, now = categories),
            includedTags = chosen.includedTags.filter { it in tags },
            excludedTags = chosen.excludedTags.filter { it in tags },
        )
        val found = matching(filter, baseCurrency)
        // History, totals and the pie charts count what was paid, as Home does. Unpaid planned
        // payments are listed under Upcoming and Overdue below.
        val paid = found.filter { it.settled }.toImmutableList()
        // Due today counts as upcoming, earlier days as overdue, as everywhere else.
        val upcoming = found.filterUpcoming(timeProvider).toImmutableList()
        val overdue = found.filterOverdue(timeProvider).sortedByDescending { it.time }.toImmutableList()

        suspend fun sums(transactions: List<Transaction>, countLeftOut: Boolean) =
            transactionsIncomeExpenseUseCase.incomeExpense(transactions, baseCurrency, filter.accounts, countLeftOut)

        return page.copy(
            filter = filter,
            paid = paid,
            history = transactionsWithDateDividersUseCase.withDateDividers(baseCurrency, paid).toImmutableList(),
            sums = sums(paid, countLeftOut = false),
            charts = reportChartsUseCase.charts(filter, paid, baseCurrency, periodState.startDayOfMonth),
            // What's due reaches the balance, left out of the statistics or not: it all counts.
            upcoming = upcoming,
            upcomingSums = sums(upcoming, countLeftOut = true),
            overdue = overdue,
            overdueSums = sums(overdue, countLeftOut = true),
        )
    }

    // A filter's accounts, or its categories, as they are [now]: those still there and, where it had all
    // there were [before], those added since.
    private fun <T : Identifiable<*>> List<T>.asTheyAreNow(before: List<T>, now: List<T>): List<T> {
        val byId = now.associateBy { it.id }
        val chosen = mapTo(HashSet()) { it.id }
        val added = if (before.all { it.id in chosen }) now.filter { it.id !in chosen } else emptyList()
        return mapNotNull { byId[it.id] } + added
    }

    // What the [filter] keeps, as every export lists it: what was paid the newest first, then what's due the
    // soonest first.
    private suspend fun matching(filter: ReportFilter, baseCurrency: String): List<Transaction> {
        val range = filter.period?.toRange(periodState.startDayOfMonth, timeConverter, timeProvider)
            ?: return emptyList()
        val transactions = if (filter.includedTags.isEmpty()) {
            // One paid can have its due date still, as an old backup's. Of those due at the same moment, the
            // last added goes first.
            transactionRepository.findAllBetween(range.from(), range.to()) +
                transactionRepository.findAllDueToBetween(range.from(), range.to()).filter { !it.settled }.asReversed()
        } else {
            transactionRepository.findByIds(taggedWith(filter.includedTags).toList())
        }

        val excludedByTag = taggedWith(filter.excludedTags)
        val accounts = filter.accounts.mapTo(HashSet()) { it.id }
        // Unspecified stands for those without a category.
        val categories = filter.categories.mapTo(HashSet()) { it.id.takeIf { id -> id != unSpecifiedCategory.id } }
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        val (paid, due) = transactions.filter {
            it.id !in excludedByTag &&
                it.getTransactionType() in filter.trnTypes &&
                range.includes(it.time) &&
                (it.getFromAccount() in accounts || it.getToAccount() in accounts) &&
                (it is Transfer || it.category in categories) &&
                (filter.includeKeywords.isEmpty() || filter.includeKeywords.any { word -> it.says(word) }) &&
                filter.excludeKeywords.none { word -> it.says(word) } &&
                filter.takesAmountOf(it, rates)
        }.partition { it.settled }
        return paid.sortedByDescending { it.time } + due.sortedBy { it.time }
    }

    private suspend fun taggedWith(tags: List<TagId>): Set<TransactionId> =
        tagRepository.findByAllAssociatedIdForTagId(tags).values.flatten()
            .mapTo(HashSet()) { TransactionId(it.associatedId.value) }

    private fun Transaction.says(keyword: String): Boolean =
        listOfNotNull(title, description).any { keyword.lowercase() in it.value.lowercase() }

    // The amounts are in the base currency: what has no rate to it is within none.
    private suspend fun ReportFilter.takesAmountOf(transaction: Transaction, rates: BaseCurrencyRates): Boolean {
        if (minAmount == null && maxAmount == null) return true
        val amount = rates.inBaseOrNull(transaction.getFromValue()) ?: return false
        return (minAmount == null || amount >= minAmount) && (maxAmount == null || amount <= maxAmount)
    }

    private fun export(context: Context) {
        val filter = content.filter ?: return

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
                    exportScope = { matching(filter, content.baseCurrency) }
                ).fold(
                    ifLeft = { toaster.show(R.string.msg_export_failed) },
                    ifRight = { rootScreen.shareFile(fileUri, "text/csv") },
                )

                loading = false
            }
        }
    }

    private suspend fun payOrGet(transaction: Transaction) {
        if (userWrites.pay(transaction, dueTransactionsUseCase)) read()
    }

    private suspend fun skipTransactions(transactions: List<Transaction>) {
        if (userWrites.run(R.string.msg_change_not_saved) { dueTransactionsUseCase.skip(transactions) }) read()
    }

    // What the page shows: what its filter picks from, and the filter with what it finds, both empty until
    // one is chosen.
    private data class Content(
        val baseCurrency: String = "",
        val accounts: ImmutableList<Account> = persistentListOf(),
        val categories: ImmutableList<Category> = persistentListOf(),
        val filter: ReportFilter? = null,
        val paid: ImmutableList<Transaction> = persistentListOf(),
        val history: ImmutableList<TransactionHistoryItem> = persistentListOf(),
        val sums: IncomeExpenseTransferPair = IncomeExpenseTransferPair.zero(),
        val charts: ReportCharts = ReportCharts(),
        val upcoming: ImmutableList<Transaction> = persistentListOf(),
        val upcomingSums: IncomeExpenseTransferPair = IncomeExpenseTransferPair.zero(),
        val overdue: ImmutableList<Transaction> = persistentListOf(),
        val overdueSums: IncomeExpenseTransferPair = IncomeExpenseTransferPair.zero(),
    )
}
