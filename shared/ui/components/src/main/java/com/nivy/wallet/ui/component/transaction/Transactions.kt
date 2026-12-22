package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Transaction
import com.nivy.data.temp.migration.getTransactionType
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.components.NivyButton
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween
import java.util.UUID

// With this many transactions or fewer, the list gets a taller spacer at the end so it can scroll.
private const val FewTransactions = 5

/**
 * A list's transactions: what's upcoming and what's overdue, each a panel under its header, which
 * folds it, then a panel for each day under the day's header. Each row is an item of its own, a
 * piece of its panel. On an account's or a category's page, [pageAccountId] or [pageCategoryId],
 * the rows leave out what every one of them would repeat.
 */
fun LazyListScope.transactions(
    baseData: AppBaseData,

    upcoming: DueSection?,
    overdue: DueSection?,
    history: List<TransactionHistoryItem>,

    emptyStateTitle: String,
    emptyStateText: String,

    lastItemSpacer: Dp? = null,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    setUpcomingExpanded: (Boolean) -> Unit,
    setOverdueExpanded: (Boolean) -> Unit,
    onSkipTransaction: (Transaction) -> Unit = {},
    onSkipAllTransactions: (List<Transaction>) -> Unit = {},
    // The history as compact rows; upcoming and overdue keep their full rows, with Pay and Skip.
    compact: Boolean = false,
    // The page's own account and category, on its page.
    pageAccountId: UUID? = null,
    pageCategoryId: UUID? = null,
    // Items fade in, fade out and slide to their new places; false for a list whose content a fade
    // through is changing as a whole.
    animated: Boolean = true,
    // Every item's, on what it draws: to change what the list shows as one, with what's around it.
    itemModifier: Modifier = Modifier,
) {
    val rows = Rows(
        baseData = baseData,
        accountColors = shouldShowAccountSpecificColorInTransactions,
        pageAccountId = pageAccountId,
        pageCategoryId = pageCategoryId,
        onPayOrGet = onPayOrGet,
        onSkip = onSkipTransaction,
        animated = animated,
        modifier = itemModifier,
    )

    upcomingSection(
        rows = rows,
        upcoming = upcoming,
        setExpanded = setUpcomingExpanded,
    )

    overdueSection(
        rows = rows,
        overdue = overdue,
        onSkipAllTransactions = onSkipAllTransactions,
        setExpanded = setOverdueExpanded,
    )

    historySection(
        rows = rows,
        history = history,
        compact = compact,
    )

    if (upcoming?.trns.isNullOrEmpty() && overdue?.trns.isNullOrEmpty() && history.isEmpty()) {
        item(key = "empty_state") {
            Animated(animated, itemModifier) {
                EmptyState(
                    icon = R.drawable.ic_notransactions_l,
                    title = emptyStateTitle,
                    text = emptyStateText
                )
            }
        }
    }

    scrollHackSpacer(
        history = history,
        upcoming = upcoming,
        overdue = overdue,
        lastItemSpacer = lastItemSpacer,
        animated = animated,
        modifier = itemModifier,
    )
}

/** What every row of a list is drawn with, and how its items come and go. */
private class Rows(
    val baseData: AppBaseData,
    val accountColors: Boolean,
    val pageAccountId: UUID?,
    val pageCategoryId: UUID?,
    val onPayOrGet: (Transaction) -> Unit,
    val onSkip: (Transaction) -> Unit,
    val animated: Boolean,
    val modifier: Modifier,
)

private fun LazyListScope.upcomingSection(
    rows: Rows,
    upcoming: DueSection?,
    setExpanded: (Boolean) -> Unit,
) {
    if (upcoming == null) return // guard

    if (upcoming.trns.isNotEmpty()) {
        item(
            key = "upcoming_section"
        ) {
            Animated(rows.animated, rows.modifier) {
                Spacer(Modifier.height(SectionsApart))
                DueSectionHeader(
                    expanded = upcoming.expanded,
                    setExpanded = setExpanded,
                    title = stringResource(R.string.upcoming),
                    titleColor = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant),
                    baseCurrency = rows.baseData.baseCurrency,
                    income = upcoming.stats.income.toDouble(),
                    expenses = upcoming.stats.expense.abs().toDouble()
                )
            }
        }

        if (upcoming.expanded) {
            trnItems(
                rows = rows,
                transactions = upcoming.trns,
            )
        }
    }
}

private fun LazyListScope.overdueSection(
    rows: Rows,
    overdue: DueSection?,
    onSkipAllTransactions: (List<Transaction>) -> Unit,
    setExpanded: (Boolean) -> Unit,
) {
    if (overdue == null) return

    if (overdue.trns.isNotEmpty()) {
        item(
            key = "overdue_section"
        ) {
            Animated(rows.animated, rows.modifier) {
                Spacer(Modifier.height(SectionsApart))
                DueSectionHeader(
                    expanded = overdue.expanded,
                    setExpanded = setExpanded,
                    title = stringResource(R.string.overdue),
                    // A warning in the theme's red, as expenses: deep on light themes, soft on dark ones.
                    titleColor = expenseRed(MaterialTheme.colorScheme.surfaceVariant),
                    baseCurrency = rows.baseData.baseCurrency,
                    income = overdue.stats.income.toDouble(),
                    expenses = overdue.stats.expense.abs().toDouble()
                )
            }
        }

        if (overdue.expanded) {
            item(key = "overdue_skip_all") {
                Animated(rows.animated, rows.modifier) {
                    // On the section's panel, under its header, in from its sides as the rows' content
                    // is, on the page's color as each row's Skip is.
                    Box(
                        Modifier
                            .panelPiece(PanelPiece.Middle, MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = RowSide)
                            .padding(bottom = 12.dp)
                    ) {
                        NivyButton(
                            text = stringResource(R.string.skip_all),
                            wrapContentMode = false,
                            backgroundColor = MaterialTheme.colorScheme.surface,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            onSkipAllTransactions(overdue.trns)
                        }
                    }
                }
            }

            trnItems(
                rows = rows,
                transactions = overdue.trns,
            )
        }
    }
}

// A due section's rows, on its panel under its header.
private fun LazyListScope.trnItems(
    rows: Rows,
    transactions: List<Transaction>,
) {
    itemsIndexed(
        items = transactions,
        key = { _, transaction -> transaction.id.value }
    ) { index, transaction ->
        val nav = navigation()
        Animated(rows.animated, rows.modifier) {
            TransactionCard(
                baseData = rows.baseData,

                transaction = transaction,
                shouldShowAccountSpecificColorInTransactions = rows.accountColors,
                piece = PanelPiece(first = false, last = index == transactions.lastIndex),
                pageAccountId = rows.pageAccountId,
                pageCategoryId = rows.pageCategoryId,
                onPayOrGet = rows.onPayOrGet,
                onSkipTransaction = rows.onSkip
            ) { trn ->
                onTransactionClick(
                    nav = nav,
                    transaction = trn
                )
            }
        }
    }
}

private fun LazyListScope.historySection(
    rows: Rows,
    history: List<TransactionHistoryItem>,
    compact: Boolean,
) {
    if (history.isNotEmpty()) {
        itemsIndexed(
            items = history,
            key = { _, item ->
                when (item) {
                    is TransactionHistoryEntry -> item.transaction.id.value.toString()
                    is TransactionHistoryDateDivider -> item.date.toString()
                }
            }
        ) { index, item ->
            Animated(rows.animated, rows.modifier) {
                when (item) {
                    is TransactionHistoryEntry -> {
                        val nav = navigation()
                        val piece = PanelPiece.of(history, index)

                        if (compact) {
                            CompactTransactionRow(
                                baseData = rows.baseData,
                                transaction = item.transaction,
                                piece = piece,
                                pageAccountId = rows.pageAccountId,
                                onClick = { trn -> onTransactionClick(nav = nav, transaction = trn) },
                            )
                        } else {
                            TransactionCard(
                                baseData = rows.baseData,

                                transaction = item.transaction,
                                tags = item.tags,
                                shouldShowAccountSpecificColorInTransactions = rows.accountColors,
                                piece = piece,
                                pageAccountId = rows.pageAccountId,
                                pageCategoryId = rows.pageCategoryId,
                                onPayOrGet = rows.onPayOrGet
                            ) { trn ->
                                onTransactionClick(
                                    nav = nav,
                                    transaction = trn
                                )
                            }
                        }
                    }

                    is TransactionHistoryDateDivider -> {
                        HistoryDateDivider(
                            date = item.date,
                            baseCurrency = rows.baseData.baseCurrency,
                            income = item.income,
                            expenses = item.expenses
                        )
                    }
                }
            }
        }
    }
}

/**
 * [content], drawn with [modifier]. When [animated], its item fades in as it's added, fades out as
 * it's removed and slides to its new place when what's above it changes: rows come and go softly,
 * and what's around them follows. Switching [animated] keeps [content] as it is.
 *
 * In a column, as the list lays out an item's own children: a section's or a day's header is a
 * spacer then its row, and in a box the row would cover its spacer, losing the room above it.
 */
@Composable
private fun LazyItemScope.Animated(animated: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        if (animated) {
            modifier.animateItem(fadeInSpec = appearTween(), placementSpec = appearTween(), fadeOutSpec = appearTween())
        } else {
            modifier
        }
    ) {
        content()
    }
}

private fun onTransactionClick(
    nav: Navigation,
    transaction: Transaction
) {
    nav.navigateTo(
        EditTransactionScreen(
            initialTransactionId = transaction.id.value,
            type = transaction.getTransactionType()
        )
    )
}

private fun LazyListScope.scrollHackSpacer(
    history: List<TransactionHistoryItem>,
    upcoming: DueSection?,
    overdue: DueSection?,

    lastItemSpacer: Dp?,
    animated: Boolean,
    modifier: Modifier,
) {
    item(key = "last_item_spacer") {
        Animated(animated, modifier) {
            if (lastItemSpacer != null) {
                Spacer(Modifier.height(lastItemSpacer))
            } else {
                // last spacer - scroll hack
                val trnCount = history.size.plus(
                    if (upcoming != null && upcoming.expanded) upcoming.trns.size else 0
                ).plus(
                    if (overdue != null && overdue.expanded) overdue.trns.size else 0
                )
                if (trnCount <= FewTransactions) {
                    Spacer(Modifier.height(300.dp))
                } else {
                    Spacer(Modifier.height(150.dp))
                }
            }
        }
    }
}

// A due section's panel is as far from what's above it as a day is: the day's header has its own.
private val SectionsApart = 24.dp
