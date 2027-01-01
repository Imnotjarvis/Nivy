package com.nivy.transactions

import androidx.compose.foundation.lazy.rememberLazyListState
import com.nivy.design.system.colors.headerTintOver
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.design.utils.roundedTop
import com.nivy.design.utils.thenIf
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.transaction.RowsMotion
import com.nivy.wallet.ui.component.transaction.SectionDivider
import com.nivy.wallet.ui.component.transaction.SkipAllModal
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.utils.horizontalSwipeListener
import com.nivy.wallet.utils.rememberSwipeListenerState
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.design.system.colors.Gray
import com.nivy.transactions.investment.ValueGraphPanel
import com.nivy.transactions.investment.ValueRange
import com.nivy.transactions.investment.YearReturnsPanel
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.CategoryModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import com.nivy.wallet.ui.theme.modal.retainState
import com.nivy.design.system.colors.categoryColor
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.colors.accountColor

@Composable
fun BoxWithConstraintsScope.TransactionsScreen(screen: TransactionsScreen) {
    val viewModel: TransactionsViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState(screen)

    PageLoadEffect(screen) { viewModel.start(screen) }

    UI(screen = screen, state = uiState, onEvent = viewModel::onEvent)
}

@Suppress("LongMethod")
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: TransactionsScreen,
    state: TransactionsState,
    onEvent: (TransactionsEvent) -> Unit,
) {
    // What's open, kept from before the page is whole: the phone can be turned while another month is on its way.
    var periodModalData: ChoosePeriodModalData? by retainState { null }
    var skipAllAsked by retainState { false }
    var categoryModalData: CategoryModalData? by retainState { null }

    // What the page shows is the last content that was whole: while another month's is on its way, the
    // one before stays, then turns into it where it is. The same month read again changes at once.
    val whole = rememberLastWhole(state) { state.contentPeriod != null }
    // Before any was whole, nothing: a part that came later would push down those already under it.
    if (whole.contentPeriod == null) return
    val listState = rememberLazyListState()
    val month = rememberChangeInPlace(target = whole, contentKey = { it.contentPeriod })
    // The latest state says the rest: the month picked, what's open or folded, and the dialogs.
    val shown = month.shown
    // Taken out of the state, so that the actions below change only when what they use does.
    val content = shown.content
    val account = content.account
    val category = content.category
    val currency = content.currency
    val investment = content.investment
    val pickedColor = account?.let { accountColor(it.color.value) }
        ?: category?.let { categoryColor(it.color.value) } ?: Gray
    // The top in a tint of the account's or category's color, stronger on dark themes.
    val itemColor = pickedColor.headerTintOver(MaterialTheme.colorScheme.surface)

    var valueModalData: AccountValueModalData? by remember { mutableStateOf(null) }
    // An investment account's value is entered, rather than adjusted by a transaction.
    val updateValue: (() -> Unit)? = account?.takeIf { investment != null }?.let { investmentAccount ->
        {
            valueModalData = AccountValueModalData(value = null, account = investmentAccount.id, currency = currency)
        }
    }
    // The graph's own dates, picked as the page's period is, and apart from it: those picked last, or none yet.
    var valueDatesModal: ChoosePeriodModalData? by remember { mutableStateOf(null) }
    val pickValueDates = { valueDatesModal = ChoosePeriodModalData(period = state.valuePeriod ?: TimePeriod()) }
    val editAccount = { adjustBalance: Boolean -> onEvent(TransactionsEvent.OnEditAccountClick(adjustBalance)) }

    var chartFolding by remember { mutableStateOf(false) }
    val valueRange = rememberChangeInPlace(state.valueRange)
    val rowsMotion = rowsMotion(month, panelChanging = chartFolding || valueRange.changing)
    // The rows' actions are made here, as the list's content isn't composable and can't remember
    // them: given new ones each time, every row would be composed again.
    val onPayOrGet = { transaction: Transaction -> onEvent(TransactionsEvent.PayOrGet(transaction)) }
    val onSkip = { transaction: Transaction -> onEvent(TransactionsEvent.SkipTransaction(transaction)) }
    val setUpcomingExpanded = { expanded: Boolean -> onEvent(TransactionsEvent.SetUpcomingExpanded(expanded)) }
    val setOverdueExpanded = { expanded: Boolean -> onEvent(TransactionsEvent.SetOverdueExpanded(expanded)) }

    val swipeListenerState = rememberSwipeListenerState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(itemColor)
            .thenIf(!content.initWithTransactions) {
                horizontalSwipeListener(
                    sensitivity = 150,
                    state = swipeListenerState,
                    onSwipeLeft = { onEvent(TransactionsEvent.NextMonth) },
                    onSwipeRight = { onEvent(TransactionsEvent.PreviousMonth) },
                )
            }
    ) {
        val valuesShown = investment?.values?.isNotEmpty() == true
        val surface = MaterialTheme.colorScheme.surface

        val emptyStateTitle = stringResource(R.string.no_transactions)
        val emptyStateText = emptyText(screen, shown.period)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(ShapeTop)
                .surfaceBelowHeader(listState, MaterialTheme.colorScheme.surface)
                .testTag("item_stats_lazy_column"),
            state = listState,
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        ) {
            item {
                Spacer(Modifier.statusBarsPadding())
                Header(
                    screen = screen,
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
                    onDelete = { onEvent(TransactionsEvent.OnDeleteModalVisible(true)) },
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
                            ValuePanels(
                                investment = investment,
                                currency = currency,
                                picked = state.valueRange,
                                onPick = { onEvent(TransactionsEvent.SetValueRange(it)) },
                                onPickDates = pickValueDates,
                            )

                            SectionDivider(
                                expanded = state.valuesExpanded,
                                title = stringResource(R.string.value_updates),
                                titleColor = Nivy,
                                setExpanded = { onEvent(TransactionsEvent.SetValuesExpanded(it)) },
                            )
                        }
                    }
                }
                if (state.valuesExpanded) {
                    valueEntries(
                        entries = investment.values,
                        currency = currency,
                        whole = state.allValuesShown,
                        onShowAll = { onEvent(TransactionsEvent.ShowAllValues) },
                    ) { value ->
                        valueModalData = AccountValueModalData(value, account = account.id, currency = currency)
                    }
                }
            }

            nextDaysItem(content.nextDays, screen.accountId, itemColor) { chartFolding = it }

            if (screen.withoutPeriod) {
                item { RoundedTopJoin(itemColor) }
            } else {
                choosePeriodModal(
                    period = state.period,
                    initWithTransactions = content.initWithTransactions,
                    // After the values or the next days the surface has started: no header color behind its corners.
                    itemColor = if (valuesShown || content.nextDays != null) surface else itemColor,
                    onChoose = { periodModalData = ChoosePeriodModalData(period = state.period) },
                    onEvent = onEvent,
                )
            }

            if (content.chart != null) {
                item(key = "period_chart") {
                    // Next to a month without one, it comes as any part does, and goes with the rows: its
                    // item only fades it out, as fading it in too would keep it behind the rest.
                    InPlace(
                        change = month,
                        modifier = Modifier.animateItem(
                            fadeInSpec = null,
                            placementSpec = null,
                            fadeOutSpec = appearTween(),
                        ),
                    ) {
                        PeriodChartPanel(
                            modifier = Modifier.padding(top = 16.dp),
                            chart = content.chart,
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
                baseData = AppBaseData(content.baseCurrency, content.accounts, content.categories),
                upcoming = content.upcoming.section(state.upcomingExpanded),
                setUpcomingExpanded = setUpcomingExpanded,

                overdue = content.overdue.section(state.overdueExpanded),
                setOverdueExpanded = setOverdueExpanded,

                history = content.history,

                onPayOrGet = onPayOrGet,
                onSkipTransaction = onSkip,
                onSkipAllTransactions = { skipAllAsked = true },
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

    SkipAllModal(
        visible = skipAllAsked,
        overdue = state.content.overdue.transactions,
        dismiss = { skipAllAsked = false },
        onSkip = { onEvent(TransactionsEvent.SkipTransactions(it)) },
    )

    CategoryModal(
        modal = categoryModalData,
        onCreateCategory = { },
        onEditCategory = { onEvent(TransactionsEvent.EditCategory(it)) },
        dismiss = {
            categoryModalData = null
        }
    )

    AccountModal(
        modal = state.accountModalData,
        onCreateAccount = { },
        onEditAccount = { edited, newBalance, cards ->
            val balanceToSave = state.accountModalData?.balanceToSave(edited, newBalance)
            onEvent(TransactionsEvent.EditAccount(edited, balanceToSave, cards))
        },
        saving = state.savingAccount,
        dismiss = { onEvent(TransactionsEvent.OnDismissAccountModal) },
    )

    ChoosePeriodModal(
        modal = periodModalData,
        dismiss = { periodModalData = null },
    ) {
        onEvent(TransactionsEvent.SetPeriod(it))
    }

    ChoosePeriodModal(
        modal = valueDatesModal,
        dismiss = { valueDatesModal = null },
    ) {
        onEvent(TransactionsEvent.SetValueRange(ValueRange.Own(it)))
    }

    AccountValueModal(
        modal = valueModalData,
        onSave = { onEvent(TransactionsEvent.SaveValue(it)) },
        onDelete = { onEvent(TransactionsEvent.DeleteValue(it)) },
        dismiss = {
            valueModalData = null
        }
    )
}

/**
 * The [balance] to give the [edited] account as the dialog is saved; null when it's the one it opened with,
 * for it to stay what it is: the page may not have been read again when it opened. An account of another type
 * keeps the balance that was shown: only an investment account's is its last value.
 */
internal fun AccountModalData.balanceToSave(edited: Account, balance: Double): Double? =
    balance.takeIf { it != this.balance || edited.type != account?.type }

// The [investment]'s graph, over the [picked] range, and under it what it returned in each year.
@Composable
private fun ValuePanels(
    investment: InvestmentData,
    currency: String,
    picked: ValueRange,
    onPick: (ValueRange) -> Unit,
    onPickDates: () -> Unit,
) {
    // With two values or more there's a line to draw.
    val history = investment.history?.takeIf { it.updates.size > 1 } ?: return
    Column {
        Spacer(Modifier.height(24.dp))
        ValueGraphPanel(
            history = history,
            yearly = investment.yearly,
            currency = currency,
            picked = picked,
            onPick = onPick,
            onPickDates = onPickDates,
        )
        // How much each year gained would tell hidden amounts from those that show.
        if (investment.years.size > 1 && !hidesInvested()) {
            Spacer(Modifier.height(16.dp))
            YearReturnsPanel(years = investment.years, currency = currency)
        }
    }
}

// These due transactions as the list has them, [expanded] or folded.
private fun Due.section(expanded: Boolean) = DueSection(
    trns = transactions,
    stats = IncomeExpensePair(income = income.toBigDecimal(), expense = expenses.toBigDecimal()),
    expanded = expanded,
)

// How the rows move: as another month's take their place, each comes and goes where it is; in the same
// month, those around one that comes or goes slide to their new places. While the chart folds or opens, or the
// value's graph turns into another range's, they follow the panel's edge: sliding on their own, they'd trail behind
// it. They still fade, as another month can come before it's done.
private fun rowsMotion(month: ChangingContent<TransactionsState>, panelChanging: Boolean): RowsMotion =
    if (month.changing || panelChanging) RowsMotion.InPlace else RowsMotion.Each

// Under "No transactions": the [period] that has none and how to add one. A page without a period was given
// some, so without any it had them until a moment ago.
@Composable
@ReadOnlyComposable
private fun emptyText(screen: TransactionsScreen, period: TimePeriod): String = if (screen.withoutPeriod) {
    stringResource(R.string.figure_none_left)
} else {
    stringResource(
        R.string.no_transactions_for_period,
        period.toDisplayLong(
            startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
            timeProvider = LocalTimeProvider.current,
            timeConverter = LocalTimeConverter.current,
            timeFormatter = LocalTimeFormatter.current,
        )
    )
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
