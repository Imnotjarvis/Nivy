package com.nivy.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.data.model.pickable
import com.nivy.design.system.colors.Gray
import com.nivy.navigation.TransactionsScreen
import com.nivy.wallet.NivyComponentPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.SearchInput
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import kotlinx.collections.immutable.persistentListOf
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
fun SearchScreen() {
    val viewModel: SearchViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    SearchUi(
        uiState = uiState,
        onEvent = viewModel::onEvent
    )
}

@Composable
internal fun SearchUi(
    uiState: SearchState,
    focusSearch: Boolean = true,
    onEvent: (SearchEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        Spacer(Modifier.height(24.dp))

        val listState = rememberLazyListState()

        var searchQueryTextFieldValue by remember {
            mutableStateOf(selectEndTextFieldValue(uiState.searchQuery))
        }

        val nav = navigation()
        SearchInput(
            searchQueryTextFieldValue = searchQueryTextFieldValue,
            hint = stringResource(R.string.search_titles_and_notes),
            focus = focusSearch,
            showClearIcon = searchQueryTextFieldValue.text.isNotEmpty(),
            onBack = { nav.back() },
            onSetSearchQueryTextField = {
                searchQueryTextFieldValue = it
                onEvent(SearchEvent.Search(it.text))
            }
        )

        LaunchedEffect(uiState.transactions) {
            // scroll to top when transactions are changed
            listState.animateScrollToItem(index = 0, scrollOffset = 0)
        }

        Spacer(Modifier.height(16.dp))
        val emptyStateTitle = stringResource(R.string.no_matches)
        val emptyStateText = stringResource(
            R.string.no_transactions_for_query,
            uiState.searchQuery
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState

        ) {
            // Before anything is typed, the categories and accounts to go to; then the results, or
            // that none were found.
            if (uiState.searchQuery.isBlank()) {
                item { StartingPoints(uiState) }
            } else {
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
                    onSkipAllTransactions = { onEvent(SearchEvent.Skip(it)) },
                    emptyStateTitle = emptyStateTitle,
                    emptyStateText = emptyStateText,
                    dateDividerMarginTop = 16.dp,
                    shouldShowAccountSpecificColorInTransactions = uiState.shouldShowAccountSpecificColorInTransactions,
                    compact = uiState.compactTransactions,
                )
            }

            item {
                // Follows the keyboard as it opens and closes.
                val keyboardShownInsetDp = keyboardHeight()

                Spacer(Modifier.height(keyboardShownInsetDp))
                // add keyboard height margin at bototm so the list can scroll to bottom
            }
        }
    }
}

// Where to start before anything is typed: the categories, then the accounts that aren't archived,
// as chips that open their pages, as Search finds neither by its name. Each wraps onto as many lines
// as it needs, under a grey label.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartingPoints(uiState: SearchState) {
    val nav = navigation()
    val accounts = uiState.accounts.pickable()
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (uiState.categories.isNotEmpty()) {
            StartingLabel(stringResource(R.string.search_go_to_category))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                uiState.categories.forEach { category ->
                    ListItem(
                        icon = category.icon?.id,
                        defaultIcon = R.drawable.ic_custom_category_s,
                        text = category.name.value,
                        selected = false,
                    ) { nav.navigateTo(TransactionsScreen(categoryId = category.id.value)) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        if (accounts.isNotEmpty()) {
            StartingLabel(stringResource(R.string.search_go_to_account))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                accounts.forEach { account ->
                    ListItem(
                        icon = account.icon?.id,
                        defaultIcon = R.drawable.ic_custom_account_s,
                        text = account.name.value,
                        selected = false,
                    ) { nav.navigateTo(TransactionsScreen(accountId = account.id.value)) }
                }
            }
        }
    }
}

// 8 dp further in than the chips, under their rounded ends.
@Composable
private fun StartingLabel(text: String) {
    Text(
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

private val SearchState.foundAny: Boolean
    get() = transactions.isNotEmpty() || upcoming.trns.isNotEmpty() || overdue.trns.isNotEmpty()

// What the matches paid came to, in the account page's cards; tapped, one splits its side by
// category, as there.
@Composable
private fun Totals(uiState: SearchState) {
    val nav = navigation()
    // Worked out again only when the matches change, not on each letter typed.
    val paid = remember(uiState.transactions) {
        uiState.transactions.filterIsInstance<TransactionHistoryEntry>().map { it.transaction }.toImmutableList()
    }
    Column {
        IncomeExpensesCards(
            history = uiState.transactions,
            currency = uiState.baseCurrency,
            income = uiState.income,
            expenses = uiState.expenses,
            hasAddButtons = false,
            itemColor = MaterialTheme.colorScheme.surface,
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

        Spacer(Modifier.height(8.dp))
    }
}

@Preview
@Composable
private fun Preview(isDark: Boolean = false) {
    NivyMaterial3Preview(isDark) {
        SearchUi(
            uiState = SearchState(
                searchQuery = "",
                transactions = persistentListOf(),
                upcoming = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
                overdue = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
                income = 0.0,
                expenses = 0.0,
                baseCurrency = "",
                accounts = persistentListOf(),
                categories = persistentListOf(),
                shouldShowAccountSpecificColorInTransactions = false
            ),
            // Focusing asks for the keyboard, and the screenshot tests' renderer can crash
            // starting it (the input method's latency tracker, on a thread it starts).
            focusSearch = false,
            onEvent = {}
        )
    }
}

/** For screenshot testing */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchUiTest(isDark: Boolean) {
    val theme = if (isDark) Theme.DARK else Theme.LIGHT
    NivyComponentPreview(theme = theme) {
        Preview(isDark)
    }
}
