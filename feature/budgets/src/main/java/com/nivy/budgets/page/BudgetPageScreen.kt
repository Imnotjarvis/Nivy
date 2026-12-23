package com.nivy.budgets.page

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.BudgetModal
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.BudgetPageScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.component.BreakdownToggle
import com.nivy.wallet.ui.component.PickedPart
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.TotalPageHeader
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.utils.springBounce

/**
 * A budget's page, on the period the Budget tab shows: what it spent of its limit, a month at a time,
 * by category or by account, and its expenses. Its pencil opens the budget's dialog.
 */
@Composable
fun BoxWithConstraintsScope.BudgetPageScreen(screen: BudgetPageScreen) {
    val viewModel: BudgetPageViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    LaunchedEffect(LocalOutsideChanges.current) {
        viewModel.onEvent(BudgetPageEvent.OnStart(screen))
    }

    UI(
        state = uiState.on(screen),
        listState = rememberScrollPositionListState(key = "budget_page_lazy_column", screen = screen),
        onEvent = viewModel::onEvent,
    )
}

@Composable
internal fun BoxWithConstraintsScope.UI(
    state: BudgetPageState,
    listState: LazyListState = rememberLazyListState(),
    onEvent: (BudgetPageEvent) -> Unit = {},
) {
    val nav = navigation()
    var choosePeriodModal by remember { mutableStateOf<ChoosePeriodModalData?>(null) }
    // Recomposes when this flips, not on every scrolled item: once the total's item reaches the header,
    // the total takes the name's place in it.
    val expanded by remember { derivedStateOf { listState.firstVisibleItemIndex < TotalItem } }
    val percentExpanded by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = springBounce(),
        label = "percent expanded",
    )
    // Another month's content, and the other split's rows, take the place of those shown by a fade
    // through, a month's sliding the way time goes. Both follow the last state whose content was there, so
    // on a month change they run in step; the same month loading again changes where it is. The first
    // content takes its place at once.
    val whole = rememberLastWhole(state) { state.content != null }
    val month = rememberFadeThrough(
        target = whole,
        contentKey = { it.content?.period },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )
    val split = rememberFadeThrough(
        target = whole,
        contentKey = { it.content?.run { period to splitBy(it.breakdown) } },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )
    // The part picked on the chart: another month or split starts with none.
    var picked by remember(split.shown.content?.period, split.shown.breakdown) { mutableStateOf<PickedPart?>(null) }
    // The toggle stays where it is as the month changes, and comes or goes with the rows it splits.
    val toggle = rememberFadeThrough(
        target = whole,
        contentKey = { it.content?.splitsByAccount },
    )
    val shown = month.shown.content
    val noTransactions = stringResource(R.string.no_transactions)
    val nothingSpent = shown?.let { stringResource(R.string.budget_no_expenses, periodName(it)) }.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        state = listState,
    ) {
        stickyHeader(key = "header") {
            TotalPageHeader(
                title = state.budget?.name?.value.orEmpty(),
                folded = !expanded,
                label = stringResource(R.string.month_spent),
                currency = shown?.baseData?.baseCurrency.orEmpty(),
                amount = shown?.spent ?: 0.0,
                onBack = { nav.back() },
                end = {
                    CircleButtonFilled(
                        icon = R.drawable.ic_edit,
                        contentDescription = stringResource(R.string.edit_budget),
                        onClick = { onEvent(BudgetPageEvent.OnEdit) },
                    )
                },
            )
        }

        // The month's bar, 16 dp under the header's row, as the header leaves: it stays as the month
        // changes, while what's under it changes.
        item(key = "period") {
            PeriodSelector(
                period = state.period,
                onPreviousMonth = { onEvent(BudgetPageEvent.OnPreviousMonth) },
                onNextMonth = { onEvent(BudgetPageEvent.OnNextMonth) },
                onShowChoosePeriodModal = { choosePeriodModal = ChoosePeriodModalData(period = state.period) },
                onThisMonth = backToThisMonth(state.period) { onEvent(BudgetPageEvent.OnSetPeriod(it)) },
            )
        }

        // Nothing under the bar until the first content is there.
        if (shown == null) return@LazyColumn

        item(key = "spent") {
            // A new block for each period: one the fade through brings comes with its bar at its length.
            key(shown.period) {
                BudgetSpent(shown, month.modifier, figureAlpha = percentExpanded)
            }
        }

        // With one month alone there's nothing to compare.
        val showsParts = shown.parts.parts.size > 1
        if (showsParts) {
            item(key = "parts") {
                MonthByMonthPanel(
                    parts = shown.parts,
                    ofMonth = shown.period.month != null,
                    currency = shown.baseData.baseCurrency,
                    modifier = month.modifier.padding(top = 24.dp),
                )
            }
        }

        val splits = toggle.shown.content?.splitsByAccount == true
        if (splits) {
            item(key = "breakdown") {
                BreakdownToggle(state.breakdown, toggle.modifier.padding(top = 24.dp)) {
                    onEvent(BudgetPageEvent.OnBreakdown(it))
                }
            }
        }

        // Nothing spent, nothing to split.
        if (split.shown.content?.categories?.isNotEmpty() == true) {
            item(key = "shares") {
                // 16 dp from the panel over it, 24 from the toggle or the budget's own bar.
                val room = if (showsParts && !splits) 16.dp else 24.dp
                Shares(
                    state = split.shown,
                    picked = picked,
                    onPick = { picked = it },
                    open = nav::navigateTo,
                    modifier = split.modifier.padding(top = room),
                )
            }
        }

        // A day's date keeps 24 dp from what's over it by itself.
        transactions(
            baseData = shown.baseData,
            upcoming = null,
            overdue = null,
            history = shown.history,
            emptyStateTitle = noTransactions,
            emptyStateText = nothingSpent,
            // The list already keeps clear of the navigation bar.
            lastItemSpacer = 24.dp,
            shouldShowAccountSpecificColorInTransactions = state.showAccountColors,
            onPayOrGet = {},
            setUpcomingExpanded = {},
            setOverdueExpanded = {},
            compact = state.compactTransactions,
            // Another month's rows come with the fade through, holding still from when it's picked.
            animated = state.content != null && !month.changing,
            itemModifier = month.modifier,
        )
    }

    BudgetModal(
        modal = state.budgetModalData,
        // The page has its budget: its dialog only changes or deletes it.
        onCreate = { _, _, _, _ -> },
        onEdit = { onEvent(BudgetPageEvent.OnSave(it)) },
        onDelete = { onEvent(BudgetPageEvent.OnDelete(it)) },
        dismiss = { onEvent(BudgetPageEvent.OnDismissDialog) },
    )

    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = { choosePeriodModal = null },
    ) {
        onEvent(BudgetPageEvent.OnSetPeriod(it))
    }
}

// Where the total's item is in the list: after the header and the month's bar.
private const val TotalItem = 2
