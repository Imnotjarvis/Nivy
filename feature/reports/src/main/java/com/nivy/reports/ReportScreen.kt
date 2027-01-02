package com.nivy.reports

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.base.model.TransactionType
import com.nivy.data.model.countedInStats
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.ui.component.IncomeExpensesCards
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.flowKind
import com.nivy.wallet.utils.plusSign
import com.nivy.wallet.utils.showsAsZero
import com.nivy.wallet.ui.edit.core.SwitchChip
import com.nivy.wallet.ui.component.transaction.SkipAllModal
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.domain.pure.transaction.netKind
import com.nivy.design.system.colors.Gray
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.design.system.colors.pureBlur
import androidx.compose.material3.MaterialTheme

@Composable
fun BoxWithConstraintsScope.ReportScreen() {
    val viewModel: ReportViewModel = viewModel()
    val state = viewModel.uiState()

    UI(
        state = state,
        onEventHandler = viewModel::onEvent
    )
}

// The report screen's list, filter sheet and dialogs share its state. Under the title, the list
// says what the report covers, then shows the report, or the way to one when there's none to show.
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: ReportScreenState = ReportScreenState(),
    onEventHandler: (ReportScreenEvent) -> Unit = {}
) {
    val context = LocalContext.current

    var skipAllModalVisible by remember { mutableStateOf(false) }

    if (state.loading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1000f)
                .background(pureBlur())
                .clickableNoIndication(rememberInteractionSource()) {
                    // consume clicks
                },
            contentAlignment = Alignment.Center
        ) {
            // In the text's color: orange means what's upcoming.
            Text(
                text = stringResource(R.string.generating_report),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }
    }

    // Nothing matched. The list takes these too, for an empty state it never reaches: it's shown
    // only with results.
    val emptyStateTitle = stringResource(R.string.report_no_matches_title)
    val emptyStateText = stringResource(R.string.report_no_matches_text)

    val openFilter = {
        onEventHandler.invoke(ReportScreenEvent.OnFilterOverlayVisible(filterOverlayVisible = true))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        stickyHeader {
            ReportHeader(
                // Nothing to export before there are results.
                showExport = state.hasResults,
                onExport = {
                    onEventHandler.invoke(ReportScreenEvent.OnExport(context = context))
                },
                onFilter = openFilter
            )
        }

        item {
            // What the report covers, right under the header; a tap opens the filter.
            state.filter?.let { filter ->
                ScopeLine(
                    parts = reportScope(
                        filter = filter,
                        accounts = state.accounts,
                        categories = state.categories,
                        tags = state.allTags,
                        currency = state.baseCurrency,
                    ),
                    onEdit = openFilter,
                )
            }
        }

        when {
            state.hasResults -> {
                item {
                    ReportFigures(
                        state = state,
                        onEventHandler = onEventHandler
                    )
                }

                item { ReportChartsPanel(state) }

                reportTransactions(
                    state = state,
                    onEventHandler = onEventHandler,
                    onSkipAll = { skipAllModalVisible = true },
                    emptyStateTitle = emptyStateTitle,
                    emptyStateText = emptyStateText
                )
            }

            // A filter that matched nothing: its scope stays above, and the way on is to change it.
            state.filter != null -> item {
                ReportEmptyState(
                    icon = R.drawable.ic_notransactions_l,
                    title = emptyStateTitle,
                    text = emptyStateText,
                    button = stringResource(R.string.report_edit_filter),
                    onClick = openFilter
                )
            }

            // No filter yet: nothing was calculated, so there are no figures.
            else -> item {
                ReportEmptyState(
                    icon = R.drawable.ic_filter_l,
                    title = stringResource(R.string.report_create_title),
                    text = stringResource(R.string.report_create_text),
                    button = stringResource(R.string.set_filter),
                    onClick = openFilter
                )
            }
        }
    }

    FilterSheet(
        visible = state.filterOverlayVisible,
        baseCurrency = state.baseCurrency,
        accounts = state.accounts,
        categories = state.categories,
        filter = state.filter,
        allTags = state.allTags,
        onClose = {
            onEventHandler.invoke(
                ReportScreenEvent.OnFilterOverlayVisible(
                    filterOverlayVisible = false
                )
            )
        },
        onSetFilter = {
            onEventHandler.invoke(ReportScreenEvent.OnFilter(filter = it))
        },
        onTagSearch = {
            onEventHandler.invoke(ReportScreenEvent.OnTagSearch(data = it))
        }
    )

    SkipAllModal(
        visible = skipAllModalVisible,
        overdue = state.overdueTransactions,
        dismiss = { skipAllModalVisible = false },
        onSkip = { onEventHandler.invoke(ReportScreenEvent.SkipTransactions(transactions = it)) },
    )
}

/**
 * The report's figures: its net, named by a grey "Cash flow" over it, the income and expense cards,
 * which open their pie charts, and, with transfers in the report, the switch of whether the cards
 * count them. The net always counts them, so while the cards don't, a grey line under it says what
 * they moved, and the figures add up.
 */
@Composable
private fun ReportFigures(
    state: ReportScreenState,
    onEventHandler: (ReportScreenEvent) -> Unit
) {
    val nav = navigation()
    val cashFlowKind = state.totalKind(state.cashFlowKind)

    Spacer(Modifier.height(12.dp))

    Text(
        modifier = Modifier.padding(start = 24.dp),
        text = stringResource(R.string.report_cash_flow),
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray)
    )

    Spacer(Modifier.height(4.dp))

    BalanceRow(
        modifier = Modifier
            .padding(start = 24.dp),
        textColor = MaterialTheme.colorScheme.onSurface,
        currency = state.baseCurrency,
        balance = state.balance,
        balanceAmountPrefix = plusSign(state.balance, cashFlowKind),
        kind = cashFlowKind,
    )

    val transfersLine = transfersLine(state)
    if (transfersLine != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = transfersLine,
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray)
        )
    }

    Spacer(Modifier.height(20.dp))

    IncomeExpensesCards(
        history = state.history,
        currency = state.baseCurrency,
        income = state.income,
        expenses = state.expenses,
        hasAddButtons = false,
        // On the page, as every panel.
        tileColor = MaterialTheme.colorScheme.surfaceVariant,
        // Counted, transfers count as the totals count them: into and out of the report's accounts.
        transfersCountedFor = if (state.treatTransfersAsIncExp) {
            state.filter?.accounts.orEmpty().map { it.id }.toSet()
        } else {
            emptySet()
        },
        incomeKind = state.totalKind(AmountKind.Income),
        expensesKind = state.totalKind(AmountKind.Spending),
        incomeHeaderCardClicked = {
            if (state.transactions.isNotEmpty()) {
                nav.navigateTo(
                    PieChartStatisticScreen(
                        type = TransactionType.INCOME,
                        transactions = state.transactions,
                        accountList = state.accountIdFilters,
                        treatTransfersAsIncomeExpense = state.treatTransfersAsIncExp
                    )
                )
            }
        },
        expenseHeaderCardClicked = {
            if (state.transactions.isNotEmpty()) {
                nav.navigateTo(
                    PieChartStatisticScreen(
                        type = TransactionType.EXPENSE,
                        transactions = state.transactions,
                        accountList = state.accountIdFilters,
                        treatTransfersAsIncomeExpense = state.treatTransfersAsIncExp
                    )
                )
            }
        }
    )

    if (state.showTransfersAsIncExpCheckbox) {
        Spacer(Modifier.height(16.dp))

        // At the cards' edge, under them.
        SwitchChip(
            modifier = Modifier.padding(start = 16.dp),
            on = state.treatTransfersAsIncExp,
            offText = stringResource(R.string.report_count_transfers),
            onText = stringResource(R.string.report_transfers_counted),
            icon = R.drawable.ic_transfer,
            onChange = {
                onEventHandler.invoke(
                    ReportScreenEvent.OnTreatTransfersAsIncomeExpense(
                        transfersAsIncomeExpense = it
                    )
                )
            },
        )
    }
}

// What the report's net is, to hide it by: with nothing on one side, the other's alone, as a day's total is.
// With transfers in it, which can be on either side, it's of both.
internal val ReportScreenState.cashFlowKind: AmountKind
    get() = transactions.countedInStats().netKind(
        if (moved(transfersIn) || moved(transfersOut)) AmountKind.Flow else flowKind(income, expenses)
    )

/**
 * What the transfers moved into the report's accounts and out of them, while the cards leave them
 * out and the net counts them: "Including 300.00 EUR transferred out". With the cards counting
 * them, or nothing moved, there's no line.
 */
@Composable
@ReadOnlyComposable
private fun transfersLine(state: ReportScreenState): String? {
    if (state.treatTransfersAsIncExp) return null
    val kind = state.totalKind(AmountKind.Spending)
    val transferredIn = amountAndCode(state.transfersIn, state.baseCurrency, kind)
    val transferredOut = amountAndCode(state.transfersOut, state.baseCurrency, kind)
    return when {
        state.moved(state.transfersIn) && state.moved(state.transfersOut) ->
            stringResource(R.string.report_including_transferred_in_and_out, transferredIn, transferredOut)

        state.moved(state.transfersIn) -> stringResource(R.string.report_including_transferred_in, transferredIn)
        state.moved(state.transfersOut) -> stringResource(R.string.report_including_transferred_out, transferredOut)
        else -> null
    }
}

// A function, not a lambda inside transfersLine: Compose would remember the lambda, and a read-only
// composable remembers among its caller's values, which shift when it returns before the lambda.
internal fun ReportScreenState.moved(amount: Double): Boolean =
    amount > 0 && !amount.showsAsZero(NivyCurrency.fromCode(baseCurrency))

// What the report found: upcoming and overdue payments, then what was paid.
private fun LazyListScope.reportTransactions(
    state: ReportScreenState,
    onEventHandler: (ReportScreenEvent) -> Unit,
    onSkipAll: () -> Unit,
    emptyStateTitle: String,
    emptyStateText: String
) {
    transactions(
        baseData = AppBaseData(
            baseCurrency = state.baseCurrency,
            categories = state.categories,
            accounts = state.accounts,
        ),

        upcoming = DueSection(
            trns = state.upcomingTransactions,
            stats = IncomeExpensePair(
                income = state.upcomingIncome.toBigDecimal(),
                expense = state.upcomingExpenses.toBigDecimal()
            ),
            expanded = state.upcomingExpanded
        ),

        setUpcomingExpanded = {
            onEventHandler.invoke(ReportScreenEvent.OnUpcomingExpanded(upcomingExpanded = it))
        },

        overdue = DueSection(
            trns = state.overdueTransactions,
            stats = IncomeExpensePair(
                income = state.overdueIncome.toBigDecimal(),
                expense = state.overdueExpenses.toBigDecimal()
            ),
            expanded = state.overdueExpanded
        ),
        setOverdueExpanded = {
            onEventHandler.invoke(ReportScreenEvent.OnOverdueExpanded(overdueExpanded = it))
        },

        history = state.history,

        onPayOrGet = {
            onEventHandler.invoke(ReportScreenEvent.OnPayOrGet(transaction = it))
        },
        emptyStateTitle = emptyStateTitle,
        emptyStateText = emptyStateText,
        shouldShowAccountSpecificColorInTransactions = state.showAccountColorsInTransactions,
        compact = state.compactTransactions,
        onSkipTransaction = {
            onEventHandler.invoke(ReportScreenEvent.SkipTransaction(transaction = it))
        },
        onSkipAllTransactions = { onSkipAll() }
    )
}

/**
 * A Reports page with no report to show, as the app's empty lists are (a grey icon, the title in
 * the text's color, a grey line), with the way on as the page's main action.
 */
@Composable
private fun ReportEmptyState(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    button: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(icon = icon, title = title, text = text, spaceAbove = 48.dp, spaceBelow = 32.dp)

        NivyButton(
            iconStart = R.drawable.ic_filter,
            text = button,
            onClick = onClick
        )

        Spacer(Modifier.height(PageEnd))
    }
}

// The page's header, which stays as the report scrolls under it, solid.
@Composable
private fun ReportHeader(
    showExport: Boolean,
    onExport: () -> Unit,
    onFilter: () -> Unit
) {
    val nav = navigation()
    PageHeader(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(bottom = 8.dp),
        title = stringResource(R.string.reports),
        onBack = { nav.back() },
    ) {
        if (showExport) {
            CircleButtonFilled(
                icon = R.drawable.ic_export_csv,
                contentDescription = stringResource(R.string.export),
                onClick = onExport,
            )
        }

        CircleButtonFilled(
            icon = R.drawable.ic_filter,
            contentDescription = stringResource(R.string.filter),
            onClick = onFilter,
        )
    }
}
