package com.nivy.reports

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.DeviceTimeProvider
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.component.IncomeExpensesCards
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.ui.edit.core.SwitchChip
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.GreenDark
import com.nivy.design.system.colors.Orange
import com.nivy.wallet.ui.theme.components.BackButtonType
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.NivyToolbar
import com.nivy.design.system.colors.pureBlur
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.material3.MaterialTheme

@ExperimentalFoundationApi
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
@ExperimentalFoundationApi
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: ReportScreenState = ReportScreenState(),
    onEventHandler: (ReportScreenEvent) -> Unit = {}
) {
    val context = LocalContext.current

    val listState = rememberScrollPositionListState(key = "reports")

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
        state = listState
    ) {
        stickyHeader {
            Toolbar(
                // Nothing to export before there are results.
                showExport = state.hasResults,
                onExport = {
                    onEventHandler.invoke(ReportScreenEvent.OnExport(context = context))
                },
                onFilter = openFilter
            )
        }

        item {
            Text(
                modifier = Modifier.padding(
                    start = 24.dp
                ),
                text = stringResource(R.string.reports),
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            // What the report covers, right under its title; a tap opens the filter.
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

                reportTransactions(
                    state = state,
                    onEventHandler = onEventHandler,
                    emptyStateTitle = emptyStateTitle,
                    emptyStateText = emptyStateText
                )
            }

            // A filter that matched nothing: its scope stays above, and the way on is to change it.
            state.filter != null -> item {
                ReportEmptyState(
                    icon = R.drawable.ic_notransactions,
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
}

/**
 * The report's figures: its net, named by a grey "Cash flow" over it, the income and expense cards,
 * which open their pie charts, and, with transfers in the report, the switch of whether the cards
 * count them. The net always counts them, so while the cards don't, a grey line under it says what
 * they moved, and the figures add up. The first day follows, with no line between.
 */
@Composable
private fun ReportFigures(
    state: ReportScreenState,
    onEventHandler: (ReportScreenEvent) -> Unit
) {
    val nav = navigation()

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
        balanceAmountPrefix = when {
            state.balance > 0 -> "+"
            else -> null
        }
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

    Spacer(Modifier.height(FiguresToDays))
}

// Between the figures and the first day, with no line: the day keeps room of its own above it.
private val FiguresToDays = 32.dp

/**
 * What the transfers moved into the report's accounts and out of them, while the cards leave them
 * out and the net counts them: "Including 300.00 EUR transferred out". With the cards counting
 * them, or nothing moved, there's no line.
 */
@Composable
@ReadOnlyComposable
private fun transfersLine(state: ReportScreenState): String? {
    if (state.treatTransfersAsIncExp) return null
    val transferredIn = amountAndCode(state.transfersIn, state.baseCurrency)
    val transferredOut = amountAndCode(state.transfersOut, state.baseCurrency)
    val moved = { amount: Double -> amount >= HalfCent }
    return when {
        moved(state.transfersIn) && moved(state.transfersOut) ->
            stringResource(R.string.report_including_transferred_in_and_out, transferredIn, transferredOut)

        moved(state.transfersIn) -> stringResource(R.string.report_including_transferred_in, transferredIn)
        moved(state.transfersOut) -> stringResource(R.string.report_including_transferred_out, transferredOut)
        else -> null
    }
}

// Less than this rounds to 0.00, which moved nothing worth a line.
private const val HalfCent = 0.005

// What the report found: upcoming and overdue payments, then what was paid.
private fun LazyListScope.reportTransactions(
    state: ReportScreenState,
    onEventHandler: (ReportScreenEvent) -> Unit,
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
        lastItemSpacer = 48.dp,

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
        onSkipAllTransactions = {
            onEventHandler.invoke(ReportScreenEvent.SkipTransactions(transactions = it))
        }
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))

        NivyIcon(
            icon = icon,
            tint = Gray
        )

        Spacer(Modifier.height(24.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.height(8.dp))

        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Gray,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        )

        Spacer(Modifier.height(32.dp))

        NivyButton(
            iconStart = R.drawable.ic_filter_xs,
            text = button,
            onClick = onClick
        )

        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun Toolbar(
    showExport: Boolean,
    onExport: () -> Unit,
    onFilter: () -> Unit
) {
    val nav = navigation()
    NivyToolbar(
        modifier = Modifier.statusBarsPadding(),
        backButtonType = BackButtonType.CLOSE,
        onBack = {
            nav.back()
        }
    ) {
        Spacer(Modifier.weight(1f))

        // Export CSV
        if (showExport) {
            NivyOutlinedButton(
                text = stringResource(R.string.export),
                solidBackground = true,
                minHeight = 40.dp,
                padding = 8.dp,
                iconStart = R.drawable.ic_export_csv
            ) {
                onExport()
            }

            Spacer(Modifier.width(16.dp))
        }

        // Filter, 48 dp as the headers' other round buttons
        CircleButtonFilled(
            icon = R.drawable.ic_filter_xs,
            contentDescription = stringResource(R.string.filter),
            clickAreaPadding = 12.dp
        ) {
            onFilter()
        }

        Spacer(Modifier.width(24.dp))
    }
}

@ExperimentalFoundationApi
@Preview
@Composable
private fun Preview() {
    NivyPreview {
        UI(state = previewReport())
    }
}

@ExperimentalFoundationApi
@Preview
@Composable
private fun Preview_NO_FILTER() {
    NivyPreview {
        UI(state = previewReport().copy(filter = null))
    }
}

// This month on two accounts, adding up: 2,500.00 in, 1,286.40 out, +1,213.60 BGN.
private fun previewReport(): ReportScreenState {
    val cash = previewAccount("Cash", color = Green)
    val dsk = previewAccount("DSK", color = GreenDark)
    val home = previewCategory("Home", color = Green, icon = "house")
    val groceries = previewCategory("Groceries", color = Orange, icon = "groceries")
    val paid = persistentListOf(
        previewTransaction(TransactionType.INCOME, dsk, amount = 2_500.0, title = "Salary"),
        previewTransaction(TransactionType.EXPENSE, dsk, amount = 1_200.0, title = "Rent", category = home.id),
        previewTransaction(TransactionType.EXPENSE, cash, amount = 86.4, title = "Lidl", category = groceries.id),
    )
    val accounts = persistentListOf(cash, dsk)
    val categories = persistentListOf(home, groceries)
    return ReportScreenState(
        baseCurrency = "BGN",
        balance = 1_213.6,
        income = 2_500.0,
        expenses = 1_286.4,
        history = paid.map { TransactionHistoryEntry(it) }.toImmutableList(),
        categories = categories,
        accounts = accounts,
        filter = ReportFilter.everything(
            accounts = accounts,
            categories = categories,
            period = TimePeriod.currentMonth(startDayOfMonth = 1, timeProvider = DeviceTimeProvider()),
        ),
        accountIdFilters = accounts.map { it.id.value }.toImmutableList(),
        transactions = paid,
    )
}
