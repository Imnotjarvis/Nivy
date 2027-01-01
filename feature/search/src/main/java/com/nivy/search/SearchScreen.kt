package com.nivy.search

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.SearchInput
import com.nivy.wallet.ui.component.transaction.SkipAllModal
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.theme.components.PageHeaderTop
import com.nivy.wallet.utils.AmountKind
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.navigation.screenScopedViewModel
import com.nivy.search.usecase.hasInName
import com.nivy.ui.R
import androidx.compose.material3.MaterialTheme
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.component.IncomeExpensesCards
import kotlinx.collections.immutable.toImmutableList

@Composable
fun BoxWithConstraintsScope.SearchScreen() {
    val viewModel: SearchViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    SearchUi(
        uiState = uiState,
        onEvent = viewModel::onEvent
    )
}

@Composable
internal fun BoxWithConstraintsScope.SearchUi(
    uiState: SearchState,
    focusSearch: Boolean = true,
    onEvent: (SearchEvent) -> Unit
) {
    val view = LocalView.current
    var skipAllModalVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Spacer(Modifier.height(PageHeaderTop))

        val listState = rememberLazyListState()

        var searchQueryTextFieldValue by remember {
            mutableStateOf(selectEndTextFieldValue(uiState.searchQuery))
        }

        val nav = navigation()
        SearchInput(
            searchQueryTextFieldValue = searchQueryTextFieldValue,
            hint = stringResource(R.string.search_transactions),
            focus = focusSearch,
            showClearIcon = searchQueryTextFieldValue.text.isNotEmpty(),
            onBack = { nav.back() },
            onSetSearchQueryTextField = {
                searchQueryTextFieldValue = it
                onEvent(SearchEvent.Search(it.text))
            }
        )

        val searched by rememberUpdatedState(uiState.searchQuery)
        LaunchedEffect(Unit) {
            // Another search's results show from their top; the same one's, read again or come back to, where
            // they are.
            snapshotFlow { searched }.drop(1).collectLatest {
                listState.animateScrollToItem(index = 0, scrollOffset = 0)
            }
        }

        Spacer(Modifier.height(16.dp))
        val emptyStateTitle = stringResource(R.string.no_matches)
        val emptyStateText = stringResource(
            R.string.no_transactions_for_query,
            uiState.searchQuery
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues(),
            state = listState
        ) {
            // Nothing until something is typed and searched for: then its results, or that none
            // were found.
            if (uiState.searchQuery.isNotBlank()) {
                if (uiState.foundAny) {
                    item {
                        Totals(uiState)
                    }
                }
                // What's still to pay apart, as on an account's page: Upcoming and Overdue, closed
                // at first, then what was paid.
                transactions(
                    baseData = AppBaseData(
                        baseCurrency = uiState.baseCurrency,
                        accounts = uiState.accounts,
                        categories = uiState.categories
                    ),
                    upcoming = uiState.upcoming,
                    setUpcomingExpanded = { onEvent(SearchEvent.SetUpcomingExpanded(it)) },
                    overdue = uiState.overdue,
                    setOverdueExpanded = { onEvent(SearchEvent.SetOverdueExpanded(it)) },
                    history = uiState.transactions,
                    onPayOrGet = { onEvent(SearchEvent.PayOrGet(it)) },
                    onSkipTransaction = { onEvent(SearchEvent.Skip(listOf(it))) },
                    onSkipAllTransactions = {
                        // The keyboard would push the question up over the results it's about.
                        hideKeyboard(view)
                        skipAllModalVisible = true
                    },
                    emptyStateTitle = emptyStateTitle,
                    emptyStateText = emptyStateText,
                    shouldShowAccountSpecificColorInTransactions = uiState.shouldShowAccountSpecificColorInTransactions,
                    compact = uiState.compactTransactions,
                )
            }
        }
    }

    SkipAllModal(
        visible = skipAllModalVisible,
        overdue = uiState.overdue.trns,
        dismiss = { skipAllModalVisible = false },
        onSkip = { onEvent(SearchEvent.Skip(it)) },
    )
}

private val SearchState.foundAny: Boolean
    get() = transactions.isNotEmpty() || upcoming.trns.isNotEmpty() || overdue.trns.isNotEmpty()

// What the matches paid came to, in the account page's tiles, a side without any left out; tapped,
// one splits its side by category, as there. The first section or day keeps 24 dp above it. Found by its
// account's name, they're all that came into the account and went out of it, which tells its balance.
@Composable
private fun Totals(uiState: SearchState) {
    val nav = navigation()
    // Worked out again only when the matches change, not on each letter typed.
    val paid = remember(uiState.transactions) {
        uiState.transactions.filterIsInstance<TransactionHistoryEntry>().map { it.transaction }.toImmutableList()
    }
    val wholeAccount = uiState.accounts.any { it.hasInName(uiState.searchQuery.trim()) }
    IncomeExpensesCards(
        history = uiState.transactions,
        currency = uiState.baseCurrency,
        income = uiState.income,
        expenses = uiState.expenses,
        hasAddButtons = false,
        // On the page, as every panel.
        tileColor = MaterialTheme.colorScheme.surfaceVariant,
        incomeKind = if (wholeAccount) AmountKind.Mixed else AmountKind.Income,
        expensesKind = if (wholeAccount) AmountKind.Mixed else AmountKind.Spending,
        incomeHeaderCardClicked = {
            if (paid.any { it is Income }) {
                nav.navigateTo(PieChartStatisticScreen(type = TransactionType.INCOME, transactions = paid))
            }
        },
        expenseHeaderCardClicked = {
            if (paid.any { it is Expense }) {
                nav.navigateTo(PieChartStatisticScreen(type = TransactionType.EXPENSE, transactions = paid))
            }
        },
    )
}
