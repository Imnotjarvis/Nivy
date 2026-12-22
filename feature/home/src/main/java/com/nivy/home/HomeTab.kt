package com.nivy.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import com.nivy.base.model.Theme
import com.nivy.data.model.Transaction
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.home.customerjourney.CustomerJourney
import com.nivy.home.customerjourney.CustomerJourneyCardModel
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.DeleteModal
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.math.BigDecimal

@ExperimentalAnimationApi
@ExperimentalFoundationApi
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
@Suppress("ModifierReused", "ComposeModifierReused")
@ExperimentalAnimationApi
@ExperimentalFoundationApi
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
    // on its way, the one before stays, then fades through to it, sliding the way time goes. The
    // same month loading again changes where it is. A whole state's period is its content's.
    var whole by remember { mutableStateOf(uiState) }
    if (uiState.contentPeriod != null) whole = uiState
    val month = rememberFadeThrough(
        target = whole,
        contentKey = { it.contentPeriod },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )
    val shown = month.shown

    // A new list for each month shown: a list's first rows don't fade in one by one, so a month
    // the fade through brings comes with its rows as visible as its totals, and rows added in it
    // later fade in.
    key(shown.contentPeriod) {
        HomeLazyColumn(
            modifier = modifier.nestedScroll(pullToSearch),
            itemModifier = month.modifier,
            hideBalance = shown.hideBalance,
            hideIncome = shown.hideIncome,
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
            balance = shown.balance,
            onBalanceClick = {
                onEvent(HomeEvent.BalanceClick)
            },
            onHiddenBalanceClick = {
                onEvent(HomeEvent.HiddenBalanceClick)
            },
            onHiddenIncomeClick = {
                onEvent(HomeEvent.HiddenIncomeClick)
            },

            listState = listState,
            pull = pullToSearch,

            baseData = shown.baseData,

            upcoming = shown.upcoming,
            overdue = shown.overdue,

            stats = shown.stats,
            statsLoaded = shown.statsLoaded,
            leftADay = shown.leftADay.takeIf { shown.showsLeftADay },
            balanceLoaded = shown.balanceLoaded,
            history = shown.history,
            historyLoaded = shown.historyLoaded,

            customerJourneyCards = shown.customerJourneyCards,
            shouldShowAccountSpecificColorInTransactions = shown.shouldShowAccountSpecificColorInTransactions,
            compactTransactions = shown.compactTransactions,

            onPayOrGet = { onEvent(HomeEvent.PayOrGetPlanned(it)) },
            onDismiss = { onEvent(HomeEvent.DismissCustomerJourneyCard(it)) },
            onSkipTransaction = { onEvent(HomeEvent.SkipPlanned(it)) },
            setUpcomingExpanded = { onEvent(HomeEvent.SetUpcomingExpanded(it)) },
            setOverdueExpanded = { onEvent(HomeEvent.SetOverdueExpanded(it)) },
            onSkipAllTransactions = {
                skipAllModalVisible = true
            }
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

@Suppress("LongParameterList")
@ExperimentalAnimationApi
@Composable
private fun HomeLazyColumn(
    hideBalance: Boolean,
    hideIncome: Boolean,
    header: @Composable () -> Unit,
    listState: LazyListState,
    pull: PullToSearch,

    baseData: AppBaseData,
    shouldShowAccountSpecificColorInTransactions: Boolean,

    upcoming: DueSection,
    overdue: DueSection,
    balance: BigDecimal,
    balanceLoaded: Boolean,
    stats: IncomeExpensePair,
    statsLoaded: Boolean,
    leftADay: LeftADay?,
    history: ImmutableList<TransactionHistoryItem>,
    historyLoaded: Boolean,

    customerJourneyCards: ImmutableList<CustomerJourneyCardModel>,

    setUpcomingExpanded: (Boolean) -> Unit,
    setOverdueExpanded: (Boolean) -> Unit,

    onBalanceClick: () -> Unit,

    onPayOrGet: (Transaction) -> Unit,
    onDismiss: (CustomerJourneyCardModel) -> Unit,
    onHiddenBalanceClick: () -> Unit,
    onHiddenIncomeClick: () -> Unit,
    onSkipTransaction: (Transaction) -> Unit,
    onSkipAllTransactions: (List<Transaction>) -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: Modifier = Modifier,
    compactTransactions: Boolean = false,
) {
    val emptyStateTitle = stringResource(R.string.no_transactions)
    // One step: the month is in the header already.
    val emptyStateText = stringResource(R.string.no_transactions_description)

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
                modifier = itemModifier,
                currency = baseData.baseCurrency,
                balance = balance.toDouble(),

                hideBalance = hideBalance,

                monthlyIncome = stats.income.toDouble(),
                monthlyExpenses = stats.expense.toDouble(),
                leftADay = leftADay,

                onBalanceClick = onBalanceClick,
                onHiddenBalanceClick = onHiddenBalanceClick,
                hideIncome = hideIncome,
                onHiddenIncomeClick = onHiddenIncomeClick,
                balanceLoaded = balanceLoaded,
                statsLoaded = statsLoaded,
            )
        }
        item {
            CustomerJourney(
                modifier = itemModifier,
                customerJourneyCards = customerJourneyCards,
                onDismiss = onDismiss
            )
        }

        // Nothing until the month's transactions are loaded, rather than "No transactions" while
        // they are; then they fade in.
        if (historyLoaded) {
            transactions(
                itemModifier = itemModifier,
                baseData = baseData,
                upcoming = upcoming,
                setUpcomingExpanded = setUpcomingExpanded,
                overdue = overdue,
                setOverdueExpanded = setOverdueExpanded,
                history = history,
                onPayOrGet = onPayOrGet,
                emptyStateTitle = emptyStateTitle,
                emptyStateText = emptyStateText,
                shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
                onSkipTransaction = onSkipTransaction,
                onSkipAllTransactions = onSkipAllTransactions,
                compact = compactTransactions,
                // The search bar moves the rows with the totals as it comes and goes: sliding on their
                // own, they'd trail behind.
                animated = !pull.moving,
            )
        }
    }
}

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Preview
@Composable
private fun BoxWithConstraintsScope.PreviewHomeTab(
    isDark: Boolean = false,
    stats: IncomeExpensePair = IncomeExpensePair.zero(),
) {
    NivyMaterial3Preview(isDark) {
        HomeUi(
            uiState = SampleHomeState.copy(stats = stats),
            onEvent = {}
        )
    }
}

/** For screenshot testing: Home with the month's [stats], nothing by default. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
fun HomeUiTest(isDark: Boolean, stats: IncomeExpensePair = IncomeExpensePair.zero()) {
    val theme = when (isDark) {
        true -> Theme.DARK
        false -> Theme.LIGHT
    }
    NivyPreview(theme) {
        PreviewHomeTab(isDark, stats)
    }
}

/** Home in January 2023 with nothing in it, as the previews and the screenshots show it. */
internal val SampleHomeState = HomeState(
    baseData = AppBaseData(
        baseCurrency = "",
        accounts = persistentListOf(),
        categories = persistentListOf()
    ),
    balance = BigDecimal.ZERO,
    balanceLoaded = true,
    customerJourneyCards = persistentListOf(),
    history = persistentListOf(),
    historyLoaded = true,
    stats = IncomeExpensePair.zero(),
    statsLoaded = true,
    upcoming = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    overdue = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    period = TimePeriod(month = Month.monthsList().first(), year = 2023),
    contentPeriod = TimePeriod(month = Month.monthsList().first(), year = 2023),
    hideBalance = false,
    hideIncome = false,
    shouldShowAccountSpecificColorInTransactions = false
)
