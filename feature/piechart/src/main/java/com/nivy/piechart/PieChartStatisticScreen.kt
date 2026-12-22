package com.nivy.piechart

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import com.nivy.wallet.ui.component.transaction.transactions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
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
    // The month's bar comes first under the header, where the month can change; the total's item
    // after it. Recomposes when this flips, not on every scrolled item: once the total's item reaches
    // the header, the total takes the title's place in it.
    val showsBar = !state.showCloseButtonOnly
    val totalIndex = if (showsBar) 2 else 1
    val expanded by remember(totalIndex) { derivedStateOf { lazyState.firstVisibleItemIndex < totalIndex } }
    val percentExpanded by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = com.nivy.wallet.utils.springBounce(),
        label = "percent expanded"
    )
    val budgetPage = state.budgetPage
    val noTransactions = stringResource(R.string.no_transactions)
    val budgetNoExpenses = budgetPage?.let { stringResource(R.string.budget_no_expenses, it.month) }.orEmpty()
    // Another month's total, and another month's or split's donut and rows, take the place of those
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        state = lazyState
    ) {
        stickyHeader {
            Header(
                title = when {
                    budgetPage != null -> budgetPage.budget.name.value
                    state.transactionType == TransactionType.EXPENSE -> stringResource(R.string.expenses)
                    else -> stringResource(R.string.income)
                },
                folded = !expanded,
                label = when {
                    budgetPage != null -> stringResource(R.string.month_spent)
                    state.transactionType == TransactionType.EXPENSE -> stringResource(R.string.expenses)
                    else -> stringResource(R.string.income)
                },
                currency = state.baseCurrency,
                amount = month.shown.totalAmount,
                onBack = { nav.back() },
            )
        }

        // The month's bar, 16 dp under the header's row, as the header leaves: it stays as the month
        // changes, while what's under it changes.
        if (showsBar) {
            item(key = "period") {
                PeriodSelector(
                    period = state.period,
                    onPreviousMonth = { onEvent(PieChartStatisticEvent.OnSelectPreviousMonth) },
                    onNextMonth = { onEvent(PieChartStatisticEvent.OnSelectNextMonth) },
                    onShowChoosePeriodModal = { onEvent(PieChartStatisticEvent.OnShowMonthModal(state.period)) },
                    onThisMonth = backToThisMonth(state.period) { onEvent(PieChartStatisticEvent.OnSetPeriod(it)) },
                )
            }
        }

        item {
            if (showsBar) Spacer(Modifier.height(24.dp))

            if (budgetPage != null) {
                // The budget's name is the page's title; this is what the page is of it.
                Text(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    text = budgetPage.month,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Gray,
                        fontWeight = FontWeight.SemiBold
                    )
                )

                BudgetSpent(
                    budgetPage = budgetPage,
                    spent = month.shown.totalAmount,
                    currency = state.baseCurrency,
                    modifier = month.modifier
                        .testTag("piechart_total_amount")
                        .alpha(percentExpanded),
                )
            } else {
                Text(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .alpha(percentExpanded),
                    text = when (state.transactionType) {
                        TransactionType.EXPENSE -> stringResource(R.string.month_spent)
                        else -> stringResource(R.string.piechart_received)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal)
                )

                Spacer(Modifier.height(4.dp))

                BalanceRow(
                    modifier = month.modifier
                        .padding(horizontal = 24.dp)
                        .testTag("piechart_total_amount")
                        .alpha(percentExpanded),
                    currency = state.baseCurrency,
                    balance = month.shown.totalAmount,
                )
            }

            // What the total leaves out of the statistics, with the month it's of: its text at the
            // page's edges, as the note keeps 8 dp in.
            LeftOutNote(
                lines = LeftOut(spending = month.shown.leftOut).lines(spending = true),
                currency = state.baseCurrency,
                modifier = month.modifier
                    .padding(horizontal = 16.dp)
                    .alpha(percentExpanded),
            )
        }

        breakdownToggle(state = state, onEvent = onEvent)

        breakdownChart(state = split.shown, modifier = split.modifier, onEvent = onEvent)

        if (split.shown.breakdown == Breakdown.Accounts) {
            accountRows(state = split.shown, modifier = split.modifier, nav = nav)
        } else {
            categoryRows(state = split.shown, modifier = split.modifier, nav = nav)
        }

        if (budgetPage != null) {
            budgetTransactions(state = state, emptyTitle = noTransactions, emptyText = budgetNoExpenses)
        }

        // The list already keeps clear of the navigation bar.
        item {
            Spacer(Modifier.height(24.dp))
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

// The chart, split by category or by account, drawn with [modifier], 24 dp over the rows' panel.
// While a slice is picked, "Show all" opens between them, 16 dp from each, and clears the pick as a
// tap on the picked slice does.
private fun LazyListScope.breakdownChart(
    state: PieChartStatisticState,
    modifier: Modifier,
    onEvent: (PieChartStatisticEvent) -> Unit,
) {
    item {
        Column(modifier) {
            Spacer(Modifier.height(if (state.showBreakdownToggle) 24.dp else 32.dp))

            when (state.breakdown) {
                Breakdown.Categories -> PieChart(
                    slices = remember(state.categoryAmounts) { categorySlices(state.categoryAmounts) },
                    selected = state.selectedCategory,
                    onSliceClick = { clicked ->
                        onEvent(PieChartStatisticEvent.OnCategoryClicked(clicked))
                    }
                )

                Breakdown.Accounts -> PieChart(
                    slices = remember(state.accountAmounts) { accountSlices(state.accountAmounts) },
                    selected = state.selectedAccount,
                    onSliceClick = { clickedAccount ->
                        onEvent(PieChartStatisticEvent.OnAccountClicked(clickedAccount))
                    }
                )
            }

            Spacer(Modifier.height(16.dp))
            val picked = when (state.breakdown) {
                Breakdown.Categories -> state.selectedCategory != null
                Breakdown.Accounts -> state.selectedAccount != null
            }
            // The picked slice tapped again: a tap while it closes does nothing, with no pick to clear.
            val showAll = when (state.breakdown) {
                Breakdown.Categories -> PieChartStatisticEvent.OnCategoryClicked(state.selectedCategory)
                Breakdown.Accounts -> PieChartStatisticEvent.OnAccountClicked(state.selectedAccount)
            }
            AnimatedVisibility(visible = picked, enter = openInPlace(), exit = closeInPlace()) {
                Column {
                    ShowAll { onEvent(showAll) }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// Lets go of the chart's pick: an outlined 40 dp pill centered in a row 48 dp high, so what's right above
// or under the row keeps 4 dp off it, and a tap reaches it across the row's height.
@Composable
private fun ShowAll(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        NivyOutlinedButton(
            text = stringResource(R.string.piechart_show_all),
            iconStart = null,
            minHeight = 40.dp,
            padding = 8.dp,
            onClick = onClick,
        )
    }
}

/**
 * The [amounts]' shares of [total] as their rows write them: tenths of a percent, rounded together
 * so they come to 100.0% where the amounts make the total. Nothing in total, nothing to share.
 */
internal fun shareTenths(amounts: List<Double>, total: Double): List<Int> =
    if (total != 0.0) tenthsOfWhole(amounts.map { it / total }) else amounts.map { 0 }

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
