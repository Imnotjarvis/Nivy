package com.nivy.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.ui.ComposeViewModel
import com.nivy.data.model.Category
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.SearchScreen
import com.nivy.search.usecase.SearchTransactionsUseCase
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.logic.pay
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.utils.getDefaultFIATCurrency
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Stable
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchTransactionsUseCase: SearchTransactionsUseCase,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val dueTransactionsUseCase: DueTransactionsUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionRepository: TransactionRepository,
    private val userWrites: UserWrites,
    private val nav: Navigation,
    private val features: Features,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<SearchState, SearchEvent>() {

    private val found = mutableStateOf(Found())
    private val upcomingExpanded = mutableStateOf(false)
    private val overdueExpanded = mutableStateOf(false)
    private val baseCurrency = mutableStateOf<String>(getDefaultFIATCurrency().currencyCode)
    private val accounts = mutableStateOf<ImmutableList<Account>>(persistentListOf())
    private val categories = mutableStateOf<ImmutableList<Category>>(persistentListOf())
    private val searchQuery = mutableStateOf("")

    // What's typed: [searchQuery] is that once what it found is here.
    private var typedQuery = ""

    // What there is to search: read as the page opens and after a change, not at each letter typed.
    private var everything: Deferred<List<Transaction>>? = null

    @Composable
    override fun uiState(): SearchState {
        LaunchedEffect(LocalOutsideChanges.current) {
            searchAnew()
        }
        DisposableEffect(Unit) {
            onDispose {
                everything = null
                // The view model stays as the page is left: its next opening starts without the last
                // search. Only covered, by a result opened from it, the page comes back to it.
                if (!nav.isOpen(SearchScreen)) forgetSearch()
            }
        }

        val found = found.value
        return SearchState(
            searchQuery = searchQuery.value,
            transactions = found.history,
            upcoming = DueSection(
                trns = found.upcoming,
                expanded = upcomingExpanded.value,
                stats = found.upcomingStats,
            ),
            overdue = DueSection(
                trns = found.overdue,
                expanded = overdueExpanded.value,
                stats = found.overdueStats,
            ),
            income = found.income,
            expenses = found.expenses,
            baseCurrency = baseCurrency.value,
            accounts = accounts.value,
            categories = categories.value,
            shouldShowAccountSpecificColorInTransactions =
                features.showAccountColorsInTransactions.asEnabledState(),
            compactTransactions = features.compactTransactionsMode.asEnabledState(),
        )
    }

    override fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.Search -> search(event.query)
            is SearchEvent.SetUpcomingExpanded -> upcomingExpanded.value = event.expanded
            is SearchEvent.SetOverdueExpanded -> overdueExpanded.value = event.expanded
            is SearchEvent.PayOrGet -> payOrGet(event.transaction)
            is SearchEvent.Skip -> skip(event.transactions)
        }
    }

    // Changes to what was found, as the account's page makes them; then the search runs again.
    private fun payOrGet(transaction: Transaction) {
        viewModelScope.launch {
            if (userWrites.pay(transaction, dueTransactionsUseCase)) searchAnew()
        }
    }

    private fun skip(transactions: List<Transaction>) {
        viewModelScope.launch {
            val skipped = userWrites.run(R.string.msg_change_not_saved) { dueTransactionsUseCase.skip(transactions) }
            if (skipped) searchAnew()
        }
    }

    private var searchJob: Job? = null

    private fun searchAnew() {
        everything = null
        search(typedQuery)
    }

    private fun forgetSearch() {
        searchJob?.cancel()
        typedQuery = ""
        searchQuery.value = ""
        found.value = Found()
        upcomingExpanded.value = false
        overdueExpanded.value = false
    }

    private fun search(query: String) {
        typedQuery = query
        // Each keystroke searches again: stop the previous search, so that its results, which
        // may arrive later, can't replace the newer ones.
        searchJob?.cancel()
        // The next letter stops the search, not the read it waits for. One that failed is made again.
        val read = everything?.takeUnless { it.isCancelled }
            ?: viewModelScope.async { transactionRepository.findAll() }.also { everything = it }
        searchJob = viewModelScope.launch {
            val base = currencyRepository.getBaseCurrency().code
            val allAccounts = accountRepository.findAll()
            val allCategories = categoryRepository.findAll()
            // Nothing is listed until something is typed.
            val queryResult = if (query.isBlank()) {
                Found()
            } else {
                val transactions = read.await()
                withContext(dispatchers.io) {
                    val matches = searchTransactionsUseCase.matching(query, transactions, allCategories, allAccounts)
                    found(matches, base, allAccounts)
                }
            }

            found.value = queryResult
            // Together with its results, so the screen tells what they were found for.
            searchQuery.value = query
            baseCurrency.value = base
            accounts.value = allAccounts.toImmutableList()
            categories.value = allCategories.toImmutableList()
        }
    }

    // What was paid, by day and with its totals, and apart, as an account's page lists them, the
    // planned payments still to pay: due from today on, the soonest first, and missed.
    private suspend fun found(matches: List<Transaction>, base: String, accounts: List<Account>): Found {
        suspend fun totals(transactions: List<Transaction>) =
            transactionsIncomeExpenseUseCase.incomeExpense(transactions, base, accounts)

        val paid = matches.filter { it.settled }
        val upcoming = matches.filterUpcoming(timeProvider).sortedBy { it.time }
        val overdue = matches.filterOverdue(timeProvider).sortedByDescending { it.time }
        val paidTotals = totals(paid)
        return Found(
            history = transactionsWithDateDividersUseCase.withDateDividers(base, paid).toImmutableList(),
            upcoming = upcoming.toImmutableList(),
            upcomingStats = totals(upcoming).let { IncomeExpensePair(it.income, it.expense) },
            overdue = overdue.toImmutableList(),
            overdueStats = totals(overdue).let { IncomeExpensePair(it.income, it.expense) },
            income = paidTotals.income.toDouble(),
            expenses = paidTotals.expense.toDouble(),
        )
    }
}

// What a search found: what was paid, by day and with its totals, and what's still to pay.
private data class Found(
    val history: ImmutableList<TransactionHistoryItem> = persistentListOf(),
    val upcoming: ImmutableList<Transaction> = persistentListOf(),
    val upcomingStats: IncomeExpensePair = IncomeExpensePair.zero(),
    val overdue: ImmutableList<Transaction> = persistentListOf(),
    val overdueStats: IncomeExpensePair = IncomeExpensePair.zero(),
    val income: Double = 0.0,
    val expenses: Double = 0.0,
)
