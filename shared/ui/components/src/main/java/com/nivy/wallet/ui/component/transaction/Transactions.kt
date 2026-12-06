package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.White
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.components.NivyButton
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween

// With this many transactions or fewer, the list gets a taller spacer at the end so it can scroll.
private const val FewTransactions = 5

fun LazyListScope.transactions(
    baseData: AppBaseData,

    upcoming: DueSection?,
    overdue: DueSection?,
    history: List<TransactionHistoryItem>,

    emptyStateTitle: String,
    emptyStateText: String,

    dateDividerMarginTop: Dp? = null,
    lastItemSpacer: Dp? = null,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    setUpcomingExpanded: (Boolean) -> Unit,
    setOverdueExpanded: (Boolean) -> Unit,
    onSkipTransaction: (Transaction) -> Unit = {},
    onSkipAllTransactions: (List<Transaction>) -> Unit = {},
    // The history as compact rows; upcoming and overdue keep their cards, with Pay and Skip.
    compact: Boolean = false,
    // Items fade in, fade out and slide to their new places; false for a list whose content a fade
    // through is changing as a whole.
    animated: Boolean = true,
    // Every item's, on what it draws: to change what the list shows as one, with what's around it.
    itemModifier: Modifier = Modifier,
) {
    upcomingSection(
        baseData = baseData,
        upcoming = upcoming,
        shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
        onPayOrGet = onPayOrGet,
        onSkipTransaction = onSkipTransaction,
        setExpanded = setUpcomingExpanded,
        animated = animated,
        modifier = itemModifier,
    )

    overdueSection(
        baseData = baseData,
        overdue = overdue,

        onPayOrGet = onPayOrGet,
        onSkipTransaction = onSkipTransaction,
        onSkipAllTransactions = onSkipAllTransactions,
        shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
        setExpanded = setOverdueExpanded,
        animated = animated,
        modifier = itemModifier,
    )

    historySection(
        baseData = baseData,

        history = history,
        shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
        dateDividerMarginTop = dateDividerMarginTop,
        onPayOrGet = onPayOrGet,
        compact = compact,
        animated = animated,
        modifier = itemModifier,
    )

    if (upcoming?.trns.isNullOrEmpty() && overdue?.trns.isNullOrEmpty() && history.isEmpty()) {
        item(key = "empty_state") {
            Animated(animated, itemModifier) {
                EmptyState(
                    icon = R.drawable.ic_notransactions,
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

private fun LazyListScope.upcomingSection(
    baseData: AppBaseData,

    upcoming: DueSection?,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    onSkipTransaction: (Transaction) -> Unit,
    setExpanded: (Boolean) -> Unit,
    animated: Boolean,
    modifier: Modifier,
) {
    if (upcoming == null) return // guard

    if (upcoming.trns.isNotEmpty()) {
        item(
            key = "upcoming_section"
        ) {
            Animated(animated, modifier) {
                SectionDivider(
                    expanded = upcoming.expanded,
                    setExpanded = setExpanded,
                    title = stringResource(R.string.upcoming),
                    titleColor = upcomingOrange(MaterialTheme.colorScheme.background),
                    baseCurrency = baseData.baseCurrency,
                    income = upcoming.stats.income.toDouble(),
                    expenses = upcoming.stats.expense.abs().toDouble()
                )
            }
        }

        if (upcoming.expanded) {
            trnItems(
                baseData = baseData,

                transactions = upcoming.trns,
                shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
                onPayOrGet = onPayOrGet,
                onSkipTransaction = onSkipTransaction,
                animated = animated,
                modifier = modifier,
            )
        }
    }
}

private fun LazyListScope.overdueSection(
    baseData: AppBaseData,

    overdue: DueSection?,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    onSkipTransaction: (Transaction) -> Unit,
    onSkipAllTransactions: (List<Transaction>) -> Unit,
    setExpanded: (Boolean) -> Unit,
    animated: Boolean,
    modifier: Modifier,
) {
    if (overdue == null) return

    if (overdue.trns.isNotEmpty()) {
        item(
            key = "overdue_section"
        ) {
            Animated(animated, modifier) {
                SectionDivider(
                    expanded = overdue.expanded,
                    setExpanded = setExpanded,
                    title = stringResource(R.string.overdue),
                    // A warning in the theme's red, as expenses: deep on light themes, soft on dark ones.
                    titleColor = expenseRed(MaterialTheme.colorScheme.background),
                    baseCurrency = baseData.baseCurrency,
                    income = overdue.stats.income.toDouble(),
                    expenses = overdue.stats.expense.abs().toDouble()
                )
            }
        }

        if (overdue.expanded) {
            item(key = "overdue_skip_all") {
                Animated(animated, modifier) {
                    val isLightTheme = !ColorMode.dark
                    NivyButton(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        text = stringResource(R.string.skip_all),
                        wrapContentMode = false,
                        backgroundColor = if (isLightTheme) White else Black,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = if (isLightTheme) Black else White,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        onSkipAllTransactions(overdue.trns)
                    }
                }
            }

            trnItems(
                baseData = baseData,

                transactions = overdue.trns,
                shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
                onPayOrGet = onPayOrGet,
                onSkipTransaction = onSkipTransaction,
                animated = animated,
                modifier = modifier,
            )
        }
    }
}

private fun LazyListScope.trnItems(
    baseData: AppBaseData,

    transactions: List<Transaction>,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    onSkipTransaction: (Transaction) -> Unit,
    animated: Boolean,
    modifier: Modifier,
) {
    items(
        items = transactions,
        key = { it.id.value }
    ) {
        val nav = navigation()
        Animated(animated, modifier) {
            TransactionCard(
                baseData = baseData,

                transaction = it,
                shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions,
                onPayOrGet = onPayOrGet,
                onSkipTransaction = onSkipTransaction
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
    baseData: AppBaseData,

    history: List<TransactionHistoryItem>,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    dateDividerMarginTop: Dp? = null,

    onPayOrGet: (Transaction) -> Unit,
    compact: Boolean,
    animated: Boolean,
    modifier: Modifier,
) {
    if (history.isNotEmpty()) {
        items(
            items = history,
            key = {
                when (it) {
                    is TransactionHistoryEntry -> it.transaction.id.value.toString()
                    is TransactionHistoryDateDivider -> it.date.toString()
                }
            }
        ) {
            Animated(animated, modifier) {
                when (it) {
                    is TransactionHistoryEntry -> {
                        val nav = navigation()

                        if (compact) {
                            CompactTransactionRow(
                                baseData = baseData,
                                transaction = it.transaction,
                                onClick = { trn -> onTransactionClick(nav = nav, transaction = trn) },
                            )
                        } else {
                            TransactionCard(
                                baseData = baseData,

                                transaction = it.transaction,
                                tags = it.tags,
                                shouldShowAccountSpecificColorInTransactions =
                                    shouldShowAccountSpecificColorInTransactions,
                                onPayOrGet = onPayOrGet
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
                            date = it.date,
                            spacerTop = dateDividerMarginTop
                                ?: if (it == history.firstOrNull()) 24.dp else 32.dp,
                            baseCurrency = baseData.baseCurrency,
                            income = it.income,
                            expenses = it.expenses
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
