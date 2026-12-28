package com.nivy.transactions.figure

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.TransactionId
import com.nivy.design.system.colors.Gray
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.TallRows
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.keptAmount

/** The transactions behind a figure tapped on Trends or on the Balance page, or that a link in Insights opens. */
@Composable
fun FigureScreen(screen: FigureScreen) {
    val viewModel: FigureViewModel = screenScopedViewModel()
    LaunchedEffect(screen, LocalOutsideChanges.current) {
        viewModel.onEvent(FigureEvent.Load(screen.figure))
    }
    FigureUi(screen = screen, state = viewModel.uiState())
}

/**
 * What the figure's transactions are and when, what they come to, as the page it was tapped on says,
 * the biggest and how many, then those still planned, and those paid by day. Until they're read, the
 * page says what it's of.
 */
@Composable
internal fun FigureUi(screen: FigureScreen, state: FigureState) {
    val nav = navigation()
    val page = Modifier
        .fillMaxSize()
        // A Material3 screen gets no Surface from the app, so it paints the theme's background itself.
        .background(MaterialTheme.colorScheme.background)
    val content = state.content
    if (content == null) {
        Column(page) { Heading(screen) }
        return
    }
    val openTransaction = { id: TransactionId ->
        nav.navigateTo(EditTransactionScreen(initialTransactionId = id.value, type = TransactionType.EXPENSE))
    }
    val emptyTitle = stringResource(R.string.no_transactions)
    // An amount that opens counts some, so a page without any had them until a moment ago.
    val emptyText = stringResource(R.string.figure_none_left)
    // The list is composed once it has its rows, so that back from one of them it's where it was.
    LazyColumn(
        modifier = page.testTag("figure_transactions"),
        state = rememberScrollPositionListState(key = "figure_lazy_column", screen = screen),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        item(key = "heading") {
            Heading(screen)
            Total(screen, content)
        }
        if (content.planned.isNotEmpty()) {
            item(key = "planned") {
                Spacer(Modifier.height(24.dp))
                PlannedPanel(content.planned, content.baseData.baseCurrency, openTransaction)
            }
        }
        // With some still planned the page isn't empty, though none is paid yet.
        if (content.history.isNotEmpty() || content.planned.isEmpty()) {
            transactions(
                baseData = content.baseData,
                upcoming = null,
                overdue = null,
                history = content.history,
                emptyStateTitle = emptyTitle,
                emptyStateText = emptyText,
                shouldShowAccountSpecificColorInTransactions = state.showAccountColors,
                onPayOrGet = {},
                setUpcomingExpanded = {},
                setOverdueExpanded = {},
                compact = state.compactTransactions,
                pageCategoryId = (screen.figure.categories as? FigureCategories.Only)?.category?.value,
            )
        } else {
            item(key = "end") {
                Spacer(Modifier.height(PageEnd))
            }
        }
    }
}

// The page's name, and the period under it in grey.
@Composable
private fun Heading(screen: FigureScreen) {
    val nav = navigation()
    Column(Modifier.statusBarsPadding()) {
        PageHeader(title = screen.title, onBack = { nav.back() })
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = screen.period,
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
        )
        Spacer(Modifier.height(24.dp))
    }
}

// The figure, as tapped, or, tapped as an average a month, what its months come to, the average under
// it; then the biggest of its transactions, where there are more, and how many they are.
@Composable
private fun Total(screen: FigureScreen, content: FigureContent) {
    val currency = content.baseData.baseCurrency
    val received = screen.figure.kind == FigureKind.Income
    val kind = if (received) AmountKind.Income else AmountKind.Spending
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(if (received) R.string.piechart_received else R.string.month_spent),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
        )
        Spacer(Modifier.height(4.dp))
        BalanceRow(
            modifier = Modifier.testTag("figure_total"),
            currency = currency,
            balance = content.total,
            kind = kind,
        )
        if (content.count == 0) return@Column
        val biggest = content.biggest?.takeIf { content.count > 1 }
        if (biggest != null) {
            Spacer(Modifier.height(4.dp))
            Fact(
                text = stringResource(
                    R.string.figure_biggest,
                    flowName(biggest),
                    keptAmount(biggest.amount, currency, content.biggestKind),
                ),
                finding = true,
            )
        }
        if (screen.months > 1) {
            Spacer(Modifier.height(4.dp))
            val average = content.total / screen.months
            Fact(stringResource(R.string.month_average_a_month, average.format(currency, kind), currency))
        }
        if (content.planned.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            val planned = content.planned.sumOf { it.amount }
            Fact(stringResource(R.string.figure_still_planned, keptAmount(planned, currency, kind)))
        }
        Spacer(Modifier.height(4.dp))
        Fact(pluralStringResource(R.plurals.figure_transactions, content.count, content.count))
    }
}

// A line under the total: a [finding] in the text's color, bold, anything else in grey.
@Composable
private fun Fact(text: String, finding: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = if (finding) MaterialTheme.colorScheme.onSurface else Gray,
            fontWeight = if (finding) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

// What a transaction is called: by its title, or, without one, by its category.
@Composable
@ReadOnlyComposable
private fun flowName(flow: Flow): String =
    flow.title ?: flow.category?.name?.value ?: stringResource(R.string.unspecified)

// What the figure counts before it's paid: each payment with its day and account, opening its editor. Only the
// fixed costs have any.
@Composable
private fun PlannedPanel(planned: List<Flow>, currency: String, onOpen: (TransactionId) -> Unit) {
    ChartPanel(
        modifier = Modifier.testTag("figure_planned"),
        title = stringResource(R.string.month_planned),
        legend = {},
    ) {
        TallRows {
            planned.forEach { flow ->
                InfoRow(
                    lead = dayLabel(flow.day),
                    title = flowName(flow),
                    note = flow.account?.name?.value,
                    wholeNote = true,
                    value = amountAndCode(flow.amount, currency, AmountKind.Spending),
                    wrapsTitle = true,
                    onOpen = flow.id?.let { id -> { onOpen(id) } },
                )
            }
        }
    }
}
