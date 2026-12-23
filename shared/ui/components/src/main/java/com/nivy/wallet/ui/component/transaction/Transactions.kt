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
import com.nivy.data.model.getTransactionType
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
import com.nivy.wallet.ui.theme.components.PageEnd
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.appearTween
import java.util.UUID

/** How a list's transactions move as what they are changes. */
enum class RowsMotion {
    /** They don't, for content that's replaced as a whole or moves with what's around it. */
    Still,

    /** Each comes and goes where it is, as another month's content takes the place of one's. */
    InPlace,

    /** Each fades in and out, and the others slide to their new places. */
    Each,
}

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

    lastItemSpacer: Dp = PageEnd,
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
    motion: RowsMotion = RowsMotion.Each,
    // What the list is of, where it changes in place: a section's header stays in the list through it.
    change: ChangingContent<*>? = null,
) {
    val rows = Rows(
        baseData = baseData,
        accountColors = shouldShowAccountSpecificColorInTransactions,
        pageAccountId = pageAccountId,
        pageCategoryId = pageCategoryId,
        onPayOrGet = onPayOrGet,
        onSkip = onSkipTransaction,
        motion = motion,
        change = change,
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
            Staying(rows) {
                EmptyState(
                    icon = R.drawable.ic_notransactions_l,
                    title = emptyStateTitle,
                    text = emptyStateText
                )
            }
        }
    }

    item(key = "last_item_spacer") {
        Moving(rows.motion) {
            Spacer(Modifier.height(lastItemSpacer))
        }
    }
}

/** What every row of a list is drawn with, and how its items come and go. */
private class Rows(
    val baseData: AppBaseData,
    val accountColors: Boolean,
    val pageAccountId: UUID?,
    val pageCategoryId: UUID?,
    val onPayOrGet: (Transaction) -> Unit,
    val onSkip: (Transaction) -> Unit,
    val motion: RowsMotion,
    val change: ChangingContent<*>?,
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
            Staying(rows) {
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
            Staying(rows) {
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
                Moving(rows.motion) {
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
        Moving(rows.motion) {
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
            Moving(rows.motion) {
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
 * An item's [content], moving as [motion] says. Another [motion] keeps [content] as it is.
 *
 * In a column, as the list lays out an item's own children: a day's header is a spacer then its row,
 * and in a box the row would cover its spacer, losing the room above it.
 */
@Composable
private fun LazyItemScope.Moving(motion: RowsMotion, content: @Composable () -> Unit) {
    Column(moving(motion, fadesIn = true)) { content() }
}

/**
 * As [Moving], for an item that can stay while the list changes in place to other content, its own changing
 * with it, as a section's header does. One that comes with that content fades in as a part of the change.
 */
@Composable
private fun LazyItemScope.Staying(rows: Rows, content: @Composable () -> Unit) {
    if (rows.change == null) {
        Moving(rows.motion, content)
    } else {
        InPlace(rows.change, moving(rows.motion, fadesIn = rows.motion == RowsMotion.Each)) { content() }
    }
}

private fun LazyItemScope.moving(motion: RowsMotion, fadesIn: Boolean): Modifier = when (motion) {
    RowsMotion.Still -> Modifier
    RowsMotion.InPlace, RowsMotion.Each -> Modifier.animateItem(
        fadeInSpec = if (fadesIn) appearTween() else null,
        placementSpec = if (motion == RowsMotion.Each) appearTween() else null,
        fadeOutSpec = appearTween(),
    )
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

// A due section's panel is as far from what's above it as a day is: the day's header has its own.
private val SectionsApart = 24.dp
