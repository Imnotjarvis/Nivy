package com.nivy.transactions

import com.nivy.design.system.colors.headerTintOver
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Transaction
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.design.utils.LocalScreenSize
import com.nivy.design.utils.roundedTop
import com.nivy.design.utils.thenIf
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import androidx.compose.foundation.lazy.items
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.transaction.RowsMotion
import com.nivy.wallet.ui.component.transaction.SectionDivider
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.utils.horizontalSwipeListener
import com.nivy.wallet.utils.rememberSwipeListenerState
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.design.system.colors.Gray
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.CategoryModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import com.nivy.design.system.colors.categoryColor
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.colors.accountColor

@Composable
fun BoxWithConstraintsScope.TransactionsScreen(screen: TransactionsScreen) {
    val viewModel: TransactionsViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    // Keyed on the screen: opening another account or category from here reuses this composable.
    PageLoadEffect(screen) { opening -> viewModel.start(screen, reset = opening) }

    UI(screen = screen, state = uiState, onEvent = viewModel::onEvent)
}

@Suppress("LongMethod")
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: TransactionsScreen,
    state: TransactionsState,
    onEvent: (TransactionsEvent) -> Unit,
) {
    // Taken out of the state, so that the actions below change only when what they use does.
    val account = state.account
    val category = state.category
    val creditCards = state.creditCards
    val currency = state.currency
    val balance = state.balance
    val investment = state.investment
    val periodState = LocalPeriodState.current
    val screenSize = LocalScreenSize.current
    val pickedColor = account?.let { accountColor(it.color.value) }
        ?: category?.let { categoryColor(it.color.value) } ?: Gray
    // The top in a tint of the account's or category's color, stronger on dark themes.
    val itemColor = pickedColor.headerTintOver(MaterialTheme.colorScheme.surface)

    var categoryModalData: CategoryModalData? by remember { mutableStateOf(null) }
    var accountModalData: AccountModalData? by remember { mutableStateOf(null) }
    var valueModalData: AccountValueModalData? by remember { mutableStateOf(null) }
    // An investment account's value is entered, rather than adjusted by a transaction.
    val updateValue: (() -> Unit)? = account?.takeIf { investment != null }?.let { investmentAccount ->
        {
            valueModalData = AccountValueModalData(value = null, account = investmentAccount.id, currency = currency)
        }
    }
    val editAccount = { adjustBalance: Boolean ->
        accountModalData = AccountModalData(
            account = account,
            creditCards = creditCards,
            baseCurrency = currency,
            balance = balance,
            adjustBalanceMode = adjustBalance,
            autoFocusKeyboard = false,
        )
    }

    // What the page shows of a month is the last of it that was whole: while another month's content
    // is on its way, the one before stays, then turns into it where it is. The same month loading again
    // changes at once. Before any was whole, it's what there is, and the first whole content takes its
    // place at once.
    val whole = rememberLastWhole(state) { state.contentPeriod != null }
    val month = rememberChangeInPlace(target = whole, contentKey = { it.contentPeriod })
    // For what changes with the month: the rest, as an account's balance, is the latest state's.
    val shown = month.shown
    var chartFolding by remember { mutableStateOf(false) }
    val rowsMotion = rowsMotion(state, month, folding = chartFolding)
    // The rows' actions are made here, as the list's content isn't composable and can't remember
    // them: given new ones each time, every row would be composed again.
    val onPayOrGet = { transaction: Transaction -> onEvent(TransactionsEvent.PayOrGet(screen, transaction)) }
    val onSkip = { transaction: Transaction -> onEvent(TransactionsEvent.SkipTransaction(screen, transaction)) }
    val setUpcomingExpanded = { expanded: Boolean -> onEvent(TransactionsEvent.SetUpcomingExpanded(expanded)) }
    val setOverdueExpanded = { expanded: Boolean -> onEvent(TransactionsEvent.SetOverdueExpanded(expanded)) }

    val swipeListenerState = rememberSwipeListenerState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(itemColor)
            .thenIf(!state.initWithTransactions) {
                horizontalSwipeListener(
                    sensitivity = 150,
                    state = swipeListenerState,
                    onSwipeLeft = { onEvent(TransactionsEvent.NextMonth(screen)) },
                    onSwipeRight = { onEvent(TransactionsEvent.PreviousMonth(screen)) },
                )
            }
    ) {
        val listState = rememberScrollPositionListState(
            key = "item_stats_lazy_column",
            screen = screen
        )
        val valuesShown = investment?.values?.isNotEmpty() == true
        val surface = MaterialTheme.colorScheme.surface
        val density = LocalDensity.current

        val timeProvider = LocalTimeProvider.current
        val timeConverter = LocalTimeConverter.current
        val timeFormatter = LocalTimeFormatter.current
        val emptyStateTitle = stringResource(R.string.no_transactions)
        val emptyStateText = stringResource(
            R.string.no_transactions_for_period,
            shown.period.toDisplayLong(
                startDateOfMonth = periodState.startDayOfMonth,
                timeProvider = timeProvider,
                timeConverter = timeConverter,
                timeFormatter = timeFormatter,
            )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(ShapeTop)
                .surfaceBelowHeader(listState, MaterialTheme.colorScheme.surface)
                .testTag("item_stats_lazy_column"),
            state = listState,
        ) {
            item {
                Spacer(Modifier.statusBarsPadding())
                Header(
                    screen = screen,
                    state = state,
                    month = month,
                    itemColor = itemColor,
                    pickedColor = pickedColor,
                    onEdit = {
                        when {
                            account != null -> editAccount(false)
                            category != null -> {
                                categoryModalData = CategoryModalData(category, autoFocusKeyboard = false)
                            }
                        }
                    },
                    onDelete = { onEvent(TransactionsEvent.OnDeleteModal1Visible(true)) },
                    onBalanceClick = {
                        when {
                            updateValue != null -> updateValue()
                            account != null -> editAccount(true)
                        }
                    },
                    onUpdateValue = updateValue,
                )
            }

            if (investment != null && account != null && valuesShown) {
                item(key = "values_section") {
                    Box {
                        RoundedTopJoin(itemColor)

                        Column {
                            // With two months or more there's a line to draw.
                            if (investment.chart.size > 1) {
                                Spacer(Modifier.height(24.dp))
                                ValueChart(points = investment.chart)
                            }

                            SectionDivider(
                                expanded = investment.valuesExpanded,
                                title = stringResource(R.string.value_updates),
                                titleColor = Nivy,
                                baseCurrency = state.baseCurrency,
                                income = 0.0,
                                expenses = 0.0,
                                showIncomeExpenseRow = false,
                                setExpanded = { onEvent(TransactionsEvent.SetValuesExpanded(it)) },
                            )
                        }
                    }
                }
                if (investment.valuesExpanded) {
                    items(investment.values, key = { it.value.id.value }) { entry ->
                        Spacer(Modifier.height(12.dp))
                        ValueEntryRow(entry = entry, currency = currency) {
                            valueModalData = AccountValueModalData(
                                value = entry.value,
                                account = account.id,
                                currency = currency,
                            )
                        }
                    }
                }
            }

            nextDaysItem(state.nextDays, screen.accountId, itemColor) { chartFolding = it }

            choosePeriodModal(
                screen = screen,
                period = state.period,
                initWithTransactions = state.initWithTransactions,
                // After the values or the next days the surface has started: no header color behind its corners.
                itemColor = if (valuesShown || state.nextDays != null) surface else itemColor,
                onEvent = onEvent,
            )

            if (shown.periodChart != null) {
                item(key = "period_chart") {
                    // Next to a month without one, it comes as any part does, and goes with the rows: its
                    // item only fades it out, as fading it in too would keep it behind the rest.
                    InPlace(
                        change = month,
                        modifier = Modifier.animateItem(
                            fadeInSpec = null,
                            placementSpec = null,
                            fadeOutSpec = if (rowsMotion == RowsMotion.Still) null else appearTween(),
                        ),
                    ) {
                        PeriodChartPanel(
                            modifier = Modifier.padding(top = 16.dp),
                            chart = shown.periodChart,
                            period = shown.period,
                            currency = currency,
                            expanded = state.periodChartExpanded,
                            onExpandedChange = { onEvent(TransactionsEvent.SetPeriodChartExpanded(it)) },
                            onFoldingChange = { chartFolding = it },
                        )
                    }
                }
            }

            transactions(
                baseData = AppBaseData(state.baseCurrency, state.accounts, state.categories),
                upcoming = DueSection(
                    trns = shown.upcoming,
                    stats = IncomeExpensePair(
                        income = shown.upcomingIncome.toBigDecimal(),
                        expense = shown.upcomingExpenses.toBigDecimal()
                    ),
                    expanded = state.upcomingExpanded
                ),
                setUpcomingExpanded = setUpcomingExpanded,

                overdue = DueSection(
                    trns = shown.overdue,
                    stats = IncomeExpensePair(
                        income = shown.overdueIncome.toBigDecimal(),
                        expense = shown.overdueExpenses.toBigDecimal()
                    ),
                    expanded = state.overdueExpanded
                ),
                setOverdueExpanded = setOverdueExpanded,

                history = shown.history,
                lastItemSpacer = with(density) {
                    (screenSize.height * 0.7f).toDp()
                },

                onPayOrGet = onPayOrGet,
                onSkipTransaction = onSkip,
                onSkipAllTransactions = { onEvent(TransactionsEvent.SetSkipAllModalVisible(true)) },
                emptyStateTitle = emptyStateTitle,
                emptyStateText = emptyStateText,
                shouldShowAccountSpecificColorInTransactions = state.showAccountColorsInTransactions,
                compact = state.compactTransactions,
                // The page's own account or category isn't repeated on each of its rows.
                pageAccountId = screen.accountId,
                pageCategoryId = screen.categoryId,
                motion = rowsMotion,
                change = month,
            )
        }
    }

    DeleteModals(screen = screen, state = state, onEvent = onEvent)

    CategoryModal(
        modal = categoryModalData,
        onCreateCategory = { },
        onEditCategory = { onEvent(TransactionsEvent.EditCategory(it)) },
        dismiss = {
            categoryModalData = null
        }
    )

    AccountModal(
        modal = accountModalData,
        onCreateAccount = { },
        onEditAccount = { edited, newBalance, cards ->
            onEvent(TransactionsEvent.EditAccount(screen, edited, newBalance, cards))
        },
        dismiss = {
            accountModalData = null
        }
    )

    ChoosePeriodModal(
        modal = state.choosePeriodModal,
        dismiss = { onEvent(TransactionsEvent.OnChoosePeriodModalData(null)) },
    ) {
        onEvent(TransactionsEvent.SetPeriod(screen, it))
    }

    AccountValueModal(
        modal = valueModalData,
        onSave = { onEvent(TransactionsEvent.SaveValue(screen, it)) },
        onDelete = { onEvent(TransactionsEvent.DeleteValue(screen, it)) },
        dismiss = {
            valueModalData = null
        }
    )
}

// How the rows move: as another month's take their place, each comes and goes where it is; in the same
// month, those around one that comes or goes slide to their new places. While the chart folds or opens
// they follow its edge: sliding on their own, they'd trail behind it. They still fade, as another month can
// come before it's done. Until whole content has been drawn they don't move at all, for what's left from
// another month or another page to be replaced, not faded out row by row. A lazy list fades a row in by
// how it moves in the frame it's added, and out by how it did the last time it was drawn: the rows move
// from the frame after whole content is drawn, and still do while another month's content is on its way.
@Composable
private fun rowsMotion(
    state: TransactionsState,
    month: ChangingContent<TransactionsState>,
    folding: Boolean,
): RowsMotion {
    val shown = month.shown.contentPeriod
    // Without whole content for the month that shows, what's on its way is another page's.
    val whole = shown != null && (state.contentPeriod != null || state.period != shown)
    var wasWhole by remember { mutableStateOf(false) }
    LaunchedEffect(whole) {
        withFrameNanos {}
        wasWhole = whole
    }
    return when {
        month.changing -> RowsMotion.InPlace
        !whole || !wasWhole -> RowsMotion.Still
        folding -> RowsMotion.InPlace
        else -> RowsMotion.Each
    }
}

// Rounded corners top effect: the list's surface starts under the header, its corners over the
// header's color.
@Composable
internal fun RoundedTopJoin(itemColor: Color) {
    Spacer(
        Modifier
            .height(32.dp)
            .fillMaxWidth()
            .background(itemColor) // itemColor is displayed below the clip
            .roundedTop(MaterialTheme.colorScheme.surface)
    )
}

/**
 * The list's background, below its header (the first item) while it shows: under the header, the
 * rounded corners would cut the background's edge and the header's alike, and the background would
 * show through as a faint arc.
 */
private fun Modifier.surfaceBelowHeader(listState: LazyListState, color: Color) = drawBehind {
    val header = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
    val top = header?.let { (it.offset + it.size).toFloat() } ?: 0f
    drawRect(color, topLeft = Offset(0f, top))
}
