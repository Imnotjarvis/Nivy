package com.nivy.piechart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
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
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.BreakdownToggle
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.TotalPageHeader
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.utils.springBounce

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
        state = uiState.on(screen),
        lazyState = rememberScrollPositionListState(key = "item_pie_chart_lazy_column", screen = screen),
        onEvent = viewModel::onEvent
    )
}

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
    // While it waits for what it shows, the page is too short for where it was left: [lazyState] keeps
    // that until then.
    val atTop = rememberLazyListState()
    val list = if (state.waiting) atTop else lazyState
    val expanded by remember(totalIndex, list) { derivedStateOf { list.firstVisibleItemIndex < totalIndex } }
    val percentExpanded by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = springBounce(),
        label = "percent expanded"
    )
    // Another month's total, and another month's or split's panel, take the place of those shown by a
    // fade through, a month's sliding the way time goes. Both follow the last state that was whole, so
    // on a month change they run in step; what changes within a month and split changes where it is.
    // Before any was whole, it's what there is, and the first whole one takes its place at once.
    val whole = rememberLastWhole(state) { state.contentPeriod != null }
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
    // The part picked on the chart, by its place among them: another month, split or list of parts starts
    // with none.
    var picked by remember(
        split.shown.contentPeriod,
        split.shown.breakdown,
        split.shown.categoryAmounts,
        split.shown.accountAmounts,
    ) { mutableStateOf<Int?>(null) }
    // The toggle stays where it is as the month changes, and comes or goes with the panel only next to a
    // month with nothing to split.
    val toggle = rememberFadeThrough(
        target = whole,
        contentKey = { shown -> shown.contentPeriod?.let { shown.showBreakdownToggle } },
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        state = list,
    ) {
        stickyHeader {
            val type = when (state.transactionType) {
                TransactionType.EXPENSE -> stringResource(R.string.expenses)
                else -> stringResource(R.string.income)
            }
            TotalPageHeader(
                title = type,
                folded = !expanded,
                label = type,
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
                    // Nothing until it's known, rather than 0.00.
                    .alpha(if (state.waiting) 0f else percentExpanded),
                currency = state.baseCurrency,
                balance = month.shown.totalAmount,
            )

            // What the total leaves out of the statistics, with the month it's of: its text at the
            // page's edges, as the note keeps 8 dp in. It scrolls under the header, still in view as
            // the total goes.
            LeftOutNote(
                lines = LeftOut(spending = month.shown.leftOut).lines(spending = true),
                currency = state.baseCurrency,
                modifier = month.modifier.padding(horizontal = 16.dp),
            )
        }

        if (toggle.shown.showBreakdownToggle) {
            item(key = "breakdown") {
                Spacer(Modifier.height(24.dp))

                // The split chosen, at once; as the toggle leaves, next to a month with nothing to
                // split, the one it had.
                val breakdown = if (state.showBreakdownToggle) state.breakdown else toggle.shown.breakdown
                BreakdownToggle(breakdown = breakdown, modifier = toggle.modifier) {
                    onEvent(PieChartStatisticEvent.OnBreakdownSelected(it))
                }
            }
        }

        item(key = "shares") {
            Shares(
                state = split.shown,
                picked = picked,
                onPick = { picked = it },
                nav = nav,
                modifier = split.modifier,
            )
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
