package com.nivy.piechart

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import com.nivy.wallet.ui.component.transaction.transactions
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.navigation.Navigation
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import androidx.compose.material3.MaterialTheme

@ExperimentalFoundationApi
@Composable
fun BoxWithConstraintsScope.PieChartStatisticScreen(
    screen: PieChartStatisticScreen
) {
    val viewModel: PieChartStatisticViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    LaunchedEffect(Unit) {
        viewModel.onEvent(PieChartStatisticEvent.OnStart(screen))
    }

    UI(
        state = uiState,
        lazyState = rememberScrollPositionListState(key = "item_pie_chart_lazy_column", screen = screen),
        onEvent = viewModel::onEvent
    )
}

@ExperimentalFoundationApi
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: PieChartStatisticState,
    lazyState: LazyListState = rememberLazyListState(),
    onEvent: (PieChartStatisticEvent) -> Unit = {}
) {
    val nav = navigation()
    // Recomposes when this flips, not on every scrolled item.
    val expanded by remember { derivedStateOf { lazyState.firstVisibleItemIndex < 1 } }
    val percentExpanded by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = com.nivy.wallet.utils.springBounce(),
        label = "percent expanded"
    )
    val budgetPage = state.budgetPage
    val noTransactions = stringResource(R.string.no_transactions)
    val budgetNoExpenses = budgetPage?.let { stringResource(R.string.budget_no_expenses, it.month) }.orEmpty()
    // Another month's total, and another month's or split's ring and cards, take the place of those
    // shown by a fade through, a month's sliding the way time goes. Both follow the last state whose
    // chart was whole, so on a month change they run in step; what changes within a month and split
    // changes where it is. Before any was whole, it's what there is, and the first whole chart takes
    // its place at once.
    var whole by remember { mutableStateOf(state) }
    if (state.contentPeriod != null) whole = state
    val month = rememberFadeThrough(
        target = whole,
        contentKey = { it.contentPeriod },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )
    val split = rememberFadeThrough(
        target = whole,
        contentKey = { it.contentPeriod?.to(it.breakdown) },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        state = lazyState
    ) {
        stickyHeader {
            Header(
                period = state.period,
                percentExpanded = percentExpanded,
                currency = state.baseCurrency,
                amount = month.shown.totalAmount,
                onShowMonthModal = {
                    onEvent(PieChartStatisticEvent.OnShowMonthModal(state.period))
                },
                onSelectNextMonth = {
                    onEvent(PieChartStatisticEvent.OnSelectNextMonth)
                },
                onSelectPreviousMonth = {
                    onEvent(PieChartStatisticEvent.OnSelectPreviousMonth)
                },
                onSelectPeriod = { onEvent(PieChartStatisticEvent.OnSetPeriod(it)) },
                showCloseButtonOnly = state.showCloseButtonOnly,
                onClose = {
                    nav.back()
                },
            )
        }

        item {
            Spacer(Modifier.height(20.dp))

            Text(
                modifier = Modifier
                    .padding(start = 32.dp)
                    .testTag("piechart_title"),
                text = when {
                    budgetPage != null -> budgetPage.budget.name.value
                    state.transactionType == TransactionType.EXPENSE -> stringResource(R.string.expenses)
                    else -> stringResource(R.string.income)
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            if (budgetPage != null) {
                Text(
                    modifier = Modifier.padding(start = 32.dp),
                    text = budgetPage.month,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Gray,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            BalanceRow(
                modifier = month.modifier
                    .padding(start = 32.dp, end = 16.dp)
                    .testTag("piechart_total_amount")
                    .alpha(percentExpanded),
                currency = state.baseCurrency,
                balance = month.shown.totalAmount,
            )

            // What the total leaves out of the statistics, with the month it's of.
            LeftOutNote(
                lines = LeftOut(spending = month.shown.leftOut).lines(spending = true),
                currency = state.baseCurrency,
                modifier = month.modifier
                    .padding(start = 24.dp, end = 8.dp)
                    .alpha(percentExpanded),
            )
        }

        breakdownToggle(state = state, onEvent = onEvent)

        breakdownChart(state = split.shown, modifier = split.modifier, onEvent = onEvent)

        if (split.shown.breakdown == Breakdown.Accounts) {
            accountCards(state = split.shown, modifier = split.modifier, nav = nav)
        } else {
            categoryCards(state = split.shown, modifier = split.modifier, nav = nav)
        }

        if (budgetPage != null) {
            budgetTransactions(state = state, emptyTitle = noTransactions, emptyText = budgetNoExpenses)
        }

        item {
            Spacer(Modifier.height(160.dp)) // scroll hack
        }
    }

    ChoosePeriodModal(
        modal = state.choosePeriodModal,
        dismiss = {
            onEvent(PieChartStatisticEvent.OnShowMonthModal(null))
        }
    ) {
        onEvent(PieChartStatisticEvent.OnSetPeriod(it))
    }
}

// The toggle between the two splits, where there's more than one account to split by.
private fun LazyListScope.breakdownToggle(
    state: PieChartStatisticState,
    onEvent: (PieChartStatisticEvent) -> Unit,
) {
    if (!state.showBreakdownToggle) return
    item {
        Spacer(Modifier.height(24.dp))

        BreakdownToggle(breakdown = state.breakdown) {
            onEvent(PieChartStatisticEvent.OnBreakdownSelected(it))
        }
    }
}

// The chart, split by category or by account, drawn with [modifier].
private fun LazyListScope.breakdownChart(
    state: PieChartStatisticState,
    modifier: Modifier,
    onEvent: (PieChartStatisticEvent) -> Unit,
) {
    item {
        Column(modifier) {
            Spacer(Modifier.height(if (state.showBreakdownToggle) 32.dp else 40.dp))

            when (state.breakdown) {
                Breakdown.Categories -> PieChart(
                    type = state.transactionType,
                    slices = remember(state.categoryAmounts) { categorySlices(state.categoryAmounts) },
                    selected = state.selectedCategory,
                    onSliceClick = { clicked ->
                        onEvent(PieChartStatisticEvent.OnCategoryClicked(clicked))
                    }
                )

                Breakdown.Accounts -> PieChart(
                    type = state.transactionType,
                    slices = remember(state.accountAmounts) { accountSlices(state.accountAmounts) },
                    selected = state.selectedAccount,
                    onSliceClick = { clickedAccount ->
                        onEvent(PieChartStatisticEvent.OnAccountClicked(clickedAccount))
                    }
                )
            }

            Spacer(Modifier.height(48.dp))
        }
    }
}

/**
 * The [amounts]' shares of [total] as their cards write them: tenths of a percent, rounded together
 * so they come to 100.0% where the amounts make the total. Nothing in total, nothing to share.
 */
internal fun shareTenths(amounts: List<Double>, total: Double): List<Int> =
    if (total != 0.0) tenthsOfWhole(amounts.map { it / total }) else amounts.map { 0 }

// Each account's card, with its share of what the accounts paid, or took in, together, drawn with
// [modifier]. A tap opens the account.
private fun LazyListScope.accountCards(
    state: PieChartStatisticState,
    modifier: Modifier,
    nav: Navigation,
) {
    val amounts = state.accountAmounts.map { it.amount }
    val tenths = shareTenths(amounts, total = amounts.sum())
    itemsIndexed(
        items = state.accountAmounts,
        key = { _, item -> "account ${item.account.id.value}" },
    ) { index, item ->
        Column(modifier) {
            if (index != 0) {
                Spacer(Modifier.height(16.dp))
            }

            AccountAmountCard(
                accountAmount = item,
                currency = state.baseCurrency,
                tenths = tenths[index],
                selected = state.selectedAccount == item.account,
            ) {
                nav.navigateTo(TransactionsScreen(accountId = item.account.id.value, budgetPage = state.budgetPage))
            }
        }
    }
}

// Each category's card, drawn with [modifier]. A tap opens the category's transactions of the chart.
private fun LazyListScope.categoryCards(
    state: PieChartStatisticState,
    modifier: Modifier,
    nav: Navigation,
) {
    val tenths = shareTenths(state.categoryAmounts.map { it.amount }, total = state.totalAmount)
    itemsIndexed(
        items = state.categoryAmounts,
        key = { _, item -> item.category?.id?.value ?: "unspecified" },
    ) { index, item ->
        if (item.amount != 0.0) {
            Column(modifier) {
                if (index != 0) {
                    Spacer(Modifier.height(16.dp))
                }

                CategoryAmountCard(
                    categoryAmount = item,
                    currency = state.baseCurrency,
                    tenths = tenths[index],
                    selectedCategory = state.selectedCategory
                ) {
                    nav.navigateTo(
                        TransactionsScreen(
                            categoryId = item.category?.id?.value,
                            unspecifiedCategory = item.isCategoryUnspecified,
                            accountIdFilterList = state.accountIdFilterList,
                            transactions = item.associatedTransactions,
                            budgetPage = state.budgetPage,
                        )
                    )
                }
            }
        }
    }
}

// A budget's page lists its transactions under the chart, as Home does.
private fun LazyListScope.budgetTransactions(
    state: PieChartStatisticState,
    emptyTitle: String,
    emptyText: String,
) {
    item {
        Spacer(Modifier.height(32.dp))
    }

    transactions(
        baseData = state.baseData,
        upcoming = null,
        overdue = null,
        history = state.history,
        emptyStateTitle = emptyTitle,
        emptyStateText = emptyText,
        shouldShowAccountSpecificColorInTransactions = state.showAccountColors,
        onPayOrGet = {},
        setUpcomingExpanded = {},
        setOverdueExpanded = {},
        compact = state.compactTransactions,
    )
}
