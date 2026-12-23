package com.nivy.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import com.nivy.data.model.Transaction
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.home.customerjourney.CustomerJourney
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.ui.component.transaction.RowsMotion
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.DeleteModal

@Composable
fun BoxWithConstraintsScope.HomeTab(modifier: Modifier = Modifier) {
    val viewModel: HomeViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()
    // Logcat's "Fully drawn" time: from launch to the month's transactions on screen.
    ReportDrawnWhen { uiState.historyLoaded }

    HomeUi(uiState, viewModel::onEvent, modifier)
}

// Its modifier goes to its content and to its menu's button, which is drawn beside the content to
// stay over the menu's panel.
@Suppress("ComposeModifierReused")
@Composable
internal fun BoxWithConstraintsScope.HomeUi(
    uiState: HomeState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberScrollPositionListState(key = "home_lazy_column"),
) {
    val mainScreenState = LocalMainScreenState.current

    var choosePeriodModal: ChoosePeriodModalData? by remember {
        mutableStateOf(null)
    }
    var moreMenuExpanded by remember { mutableStateOf(mainScreenState.homeMenuExpanded) }
    var skipAllModalVisible by remember { mutableStateOf(false) }
    val setMoreMenuExpanded = { expanded: Boolean ->
        moreMenuExpanded = expanded
        mainScreenState.homeMenuExpanded = expanded
    }

    val pullToSearch = rememberPullToSearch()
    val nav = navigation()

    // What the list shows is the last state whose month was whole: while another month's content is
    // on its way, the one before stays, then turns into it where it is. The same month loading again
    // changes at once.
    val whole = rememberLastWhole(uiState) { uiState.contentPeriod != null }
    val month = rememberChangeInPlace(target = whole, contentKey = { it.contentPeriod })

    // One list whichever the month, so that its header, where the month is picked, stays through a change.
    // Only the first whole content has a new one: a list's first rows don't fade in one by one, so what
    // was left from another month is replaced at once.
    key(month.shown.contentPeriod != null) {
        HomeLazyColumn(
            month = month,
            onEvent = onEvent,
            onSkipAllTransactions = { skipAllModalVisible = true },
            listState = listState,
            pull = pullToSearch,
            modifier = modifier.nestedScroll(pullToSearch),
            header = {
                HomeHeader(
                    period = uiState.period,

                    onShowMonthModal = {
                        choosePeriodModal = ChoosePeriodModalData(
                            period = uiState.period
                        )
                    },
                    onSelectNextMonth = {
                        onEvent(HomeEvent.SelectNextMonth)
                    },
                    onSelectPreviousMonth = {
                        onEvent(HomeEvent.SelectPreviousMonth)
                    },
                    onSelectPeriod = { onEvent(HomeEvent.SetPeriod(it)) },
                )

                HomeSearchBar(pull = pullToSearch) {
                    nav.navigateTo(SearchScreen)
                }
            },
        )
    }

    // Quick access draws above the list, but its button and panel follow the first row.
    val headerVisible by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    if (headerVisible) {
        val followHeader = Modifier.offset { IntOffset(0, -listState.firstVisibleItemScrollOffset) }
        MoreMenu(
            expanded = moreMenuExpanded,
            setExpanded = setMoreMenuExpanded,
            modifier = followHeader,
            buttonModifier = modifier.then(followHeader),
            insights = uiState.insights,
        )
    }

    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = {
            choosePeriodModal = null
        },
        onPeriodSelected = { onEvent(HomeEvent.SetPeriod(it)) }
    )

    DeleteModal(
        visible = skipAllModalVisible,
        title = stringResource(R.string.confirm_skip_all),
        description = stringResource(R.string.confirm_skip_all_description),
        dismiss = {
            skipAllModalVisible = false
        }
    ) {
        onEvent(HomeEvent.SkipAllPlanned(uiState.overdue.trns))
        skipAllModalVisible = false
    }
}

@Composable
private fun HomeLazyColumn(
    month: ChangingContent<HomeState>,
    onEvent: (HomeEvent) -> Unit,
    onSkipAllTransactions: (List<Transaction>) -> Unit,
    listState: LazyListState,
    pull: PullToSearch,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = month.shown
    val emptyStateTitle = stringResource(R.string.no_transactions)
    // One step: the month is in the header already.
    val emptyStateText = stringResource(R.string.no_transactions_description)
    // The rows' actions are made here, as the list's content isn't composable and can't remember
    // them: given new ones each time, every row would be composed again.
    val onPayOrGet = { transaction: Transaction -> onEvent(HomeEvent.PayOrGetPlanned(transaction)) }
    val onSkip = { transaction: Transaction -> onEvent(HomeEvent.SkipPlanned(transaction)) }
    val setUpcomingExpanded = { expanded: Boolean -> onEvent(HomeEvent.SetUpcomingExpanded(expanded)) }
    val setOverdueExpanded = { expanded: Boolean -> onEvent(HomeEvent.SetOverdueExpanded(expanded)) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_lazy_column"),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        state = listState
    ) {
        item {
            Column(Modifier.statusBarsPadding()) { header() }
        }
        item {
            CashFlowInfo(
                month = month,
                currency = state.baseData.baseCurrency,
                balance = state.balance.toDouble(),

                monthlyIncome = state.stats.income.toDouble(),
                monthlyExpenses = state.stats.expense.toDouble(),
                leftADay = state.leftADay.takeIf { state.showsLeftADay },

                onBalanceClick = { onEvent(HomeEvent.BalanceClick) },
                onHideAmounts = { onEvent(HomeEvent.HideAmounts(it)) },
                balanceLoaded = state.balanceLoaded,
                statsLoaded = state.statsLoaded,
            )
        }
        item {
            // The same cards whichever the month, but its lines over them, more or fewer, move them.
            InPlace(month) {
                CustomerJourney(
                    customerJourneyCards = state.customerJourneyCards,
                    onDismiss = { onEvent(HomeEvent.DismissCustomerJourneyCard(it)) },
                )
            }
        }

        // Nothing until the month's transactions are loaded, rather than "No transactions" while
        // they are; then they fade in.
        if (state.historyLoaded) {
            transactions(
                baseData = state.baseData,
                upcoming = state.upcoming,
                setUpcomingExpanded = setUpcomingExpanded,
                overdue = state.overdue,
                setOverdueExpanded = setOverdueExpanded,
                history = state.history,
                lastItemSpacer = BarRoom,
                onPayOrGet = onPayOrGet,
                emptyStateTitle = emptyStateTitle,
                emptyStateText = emptyStateText,
                shouldShowAccountSpecificColorInTransactions = state.shouldShowAccountSpecificColorInTransactions,
                onSkipTransaction = onSkip,
                onSkipAllTransactions = onSkipAllTransactions,
                compact = state.compactTransactions,
                // The search bar moves the rows with the totals as it comes and goes: sliding on their
                // own, they'd trail behind. They still fade, as a month can come while it's part way.
                motion = if (month.changing || pull.moving) RowsMotion.InPlace else RowsMotion.Each,
                change = month,
            )
        }
    }
}
