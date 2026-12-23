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
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.BudgetModal
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.BudgetPageScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.component.BreakdownToggle
import com.nivy.wallet.ui.component.PickedPart
import com.nivy.wallet.ui.component.transaction.RowsMotion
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
    // Another month's content, and the other split's rows, take the place of those shown where they are.
    // Both follow the last state whose content was there, so on a month change they run in step; the same
    // month loading again changes at once. The first content takes its place at once.
    val whole = rememberLastWhole(state) { state.content != null }
    val month = rememberChangeInPlace(target = whole, contentKey = { it.content?.period })
    val split = rememberChangeInPlace(
        target = whole,
        contentKey = { it.content?.run { period to splitBy(it.breakdown) } },
    )
    // The part picked on the chart: another month or split starts with none.
    var picked by remember(split.shown.content?.period, split.shown.breakdown) { mutableStateOf<PickedPart?>(null) }
    val shown = month.shown.content
    val noTransactions = stringResource(R.string.no_transactions)
    val nothingSpent = shown?.let { stringResource(R.string.budget_no_expenses, periodName(it)) }.orEmpty()
    // The expenses hold still until the first content has been drawn, as it takes its place at once. From
    // then on they move, whatever is on its way: a lazy list fades a row out by how it moved the last time
    // it was drawn.
    val rowsMove = isDrawn(shown != null)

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
                change = month,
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
            InPlace(month) {
                BudgetSpent(shown, figureAlpha = percentExpanded)
            }
        }

        // With one month alone there's nothing to compare.
        val showsParts = shown.parts.parts.size > 1
        item(key = "parts") {
            InPlace(month) {
                if (showsParts) {
                    MonthByMonthPanel(
                        parts = shown.parts,
                        ofMonth = shown.period.month != null,
                        currency = shown.baseData.baseCurrency,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
        }

        // It comes or goes with the rows it splits, and what's over it can be taller in one month than in
        // another: so it changes in place too, there or not.
        item(key = "breakdown") {
            // The same toggle in each month: its fill glides on, and TalkBack stays on it.
            val toggle = remember {
                movableContentOf<Breakdown, (Breakdown) -> Unit> { breakdown, onSelect ->
                    BreakdownToggle(breakdown, Modifier.padding(top = 24.dp), onSelect)
                }
            }
            InPlace(month) {
                if (shown.splitsByAccount) toggle(state.breakdown) { onEvent(BudgetPageEvent.OnBreakdown(it)) }
            }
        }

        item(key = "shares") {
            InPlace(split) {
                // Nothing spent, nothing to split.
                if (shown.categories.isNotEmpty()) {
                    // 16 dp from the panel over it, 24 from the toggle or the budget's own bar.
                    val room = if (showsParts && !shown.splitsByAccount) 16.dp else 24.dp
                    Shares(
                        state = split.shown,
                        picked = picked,
                        onPick = { picked = it },
                        open = nav::navigateTo,
                        modifier = Modifier.padding(top = room),
                    )
                }
            }
        }

        // In step with the shares over them, which another split can make taller too. A day's date keeps 24 dp
        // from what's over it by itself.
        inPlace(split, rowsMove).transactions(
            baseData = shown.baseData,
            upcoming = null,
            overdue = null,
            history = shown.history,
            emptyStateTitle = noTransactions,
            emptyStateText = nothingSpent,
            shouldShowAccountSpecificColorInTransactions = state.showAccountColors,
            onPayOrGet = {},
            setUpcomingExpanded = {},
            setOverdueExpanded = {},
            compact = state.compactTransactions,
            motion = RowsMotion.Still,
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

// Whether the page has been drawn with its [content] there.
@Composable
private fun isDrawn(content: Boolean): Boolean {
    var drawn by remember { mutableStateOf(false) }
    LaunchedEffect(content) {
        withFrameNanos {}
        drawn = content
    }
    return drawn
}

// Where the total's item is in the list: after the header and the month's bar.
private const val TotalItem = 2
