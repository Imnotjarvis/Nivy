package com.nivy.accounts

import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.motion.appearTween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import com.nivy.base.model.AccountType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nivy.design.utils.outlineBehind
import com.nivy.design.system.colors.Gray
import com.nivy.domain.usecase.account.invested
import com.nivy.wallet.ui.displayName
import com.nivy.wallet.ui.iconName
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatGainPercent
import com.nivy.design.system.typography.numberBodyLarge
import kotlinx.collections.immutable.ImmutableList
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.wallet.data.model.AccountData
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.ReorderButton
import com.nivy.wallet.ui.theme.components.ReorderModal
import com.nivy.wallet.ui.theme.components.TwoAmountsRow
import com.nivy.design.system.colors.readableOn
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.accountColor
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.onTint

@Composable
fun BoxWithConstraintsScope.AccountsTab(modifier: Modifier = Modifier, onAddAccount: () -> Unit) {
    val viewModel: AccountsViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    UI(
        state = uiState,
        modifier = modifier,
        onEvent = viewModel::onEvent,
        onAddAccount = onAddAccount,
    )
}

/**
 * The tab; its account cards, and the line under them, fade in as they come, fade out as they go
 * and slide to their new places, unless [animated] is false.
 */
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: AccountsState,
    modifier: Modifier = Modifier,
    onEvent: (AccountsEvent) -> Unit = {},
    onAddAccount: () -> Unit = {},
    animated: Boolean = true,
) {
    val nav = navigation()
    // Until the accounts are loaded, the totals keep their place, empty; then they fade in.
    val totalsShown = animateFloatAsState(if (state.loaded) 1f else 0f, appearTween(), label = "totals")
    val monthRow = state.showsMonthRow()
    var listState = rememberLazyListState()
    if (!state.accountsData.isEmpty()) {
        listState = rememberScrollPositionListState(key = "accounts_lazy_column")
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = WindowInsets.systemBars.asPaddingValues(),
        state = listState
    ) {
        item {
            PageHeader(title = stringResource(R.string.accounts)) {
                // The tab's own add, a new account; the bar's + adds transactions.
                CircleButtonFilled(
                    modifier = Modifier.testTag("add_account"),
                    icon = R.drawable.ic_plus,
                    contentDescription = stringResource(R.string.add_account),
                    onClick = onAddAccount,
                )
                ReorderButton {
                    onEvent(AccountsEvent.OnReorderModalVisible(reorderVisible = true))
                }
            }
            if (!state.hideTotalBalance) {
                Column(Modifier.graphicsLayer { alpha = totalsShown.value }) {
                    Spacer(Modifier.height(16.dp))
                    Totals(
                        currency = state.baseCurrency,
                        activeBalance = state.totalBalanceWithoutExcluded,
                        netWorth = state.totalBalanceWithExcluded,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            if (state.accountTypes.size > 1) {
                // The totals leave this room under them; without them, it's under the title.
                if (state.hideTotalBalance) Spacer(Modifier.height(16.dp))
                AccountTypeFilter(
                    types = state.accountTypes,
                    selected = state.typeFilter,
                    onSelect = { onEvent(AccountsEvent.OnTypeFilter(it)) }
                )
            }

            if (monthRow) {
                // As far under the type chips, or the title, as the cards are under the totals.
                if (state.accountTypes.size > 1 || state.hideTotalBalance) Spacer(Modifier.height(16.dp))
                SmallLabel(stringResource(R.string.month_income_and_expenses), Modifier.padding(horizontal = 24.dp))
            }
        }
        itemsIndexed(state.shownAccountsData, key = { _, data -> data.account.id.value }) { index, accountData ->
            Column(
                if (animated) {
                    Modifier.animateItem(
                        fadeInSpec = appearTween(),
                        placementSpec = appearTween(),
                        fadeOutSpec = appearTween()
                    )
                } else {
                    Modifier
                }
            ) {
                // The first card nearer the label over the cards, which it's about.
                Spacer(Modifier.height(if (index == 0 && monthRow) 8.dp else 16.dp))
                AccountCard(
                    baseCurrency = state.baseCurrency,
                    accountData = accountData,
                    compactModeEnabled = state.compactAccountsModeEnabled,
                    onBalanceClick = {
                        nav.navigateTo(
                            TransactionsScreen(
                                accountId = accountData.account.id.value,
                                categoryId = null
                            )
                        )
                    }
                ) {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = accountData.account.id.value,
                            categoryId = null
                        )
                    )
                }
            }
        }

        if (state.archivedCount > 0) {
            // Keyed, so that it slides with the cards above it rather than being taken for another.
            item(key = "show_archived") {
                Column(
                    if (animated) {
                        Modifier.animateItem(
                            fadeInSpec = appearTween(),
                            placementSpec = appearTween(),
                            fadeOutSpec = appearTween()
                        )
                    } else {
                        Modifier
                    }
                ) {
                    Spacer(Modifier.height(24.dp))

                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEvent(AccountsEvent.OnShowArchived(!state.showArchived)) }
                            .padding(vertical = 12.dp)
                            .testTag("accounts_show_archived"),
                        text = if (state.showArchived) {
                            stringResource(R.string.hide_archived_accounts)
                        } else {
                            stringResource(R.string.show_archived_accounts, state.archivedCount.toString())
                        },
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = Gray,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(BarRoom))
        }
    }

    ReorderModal(
        visible = state.reorderVisible,
        initialItems = state.accountsData,
        dismiss = {
            onEvent(AccountsEvent.OnReorderModalVisible(reorderVisible = false))
        },
        onReordered = {
            onEvent(AccountsEvent.OnReorder(reorderedList = it))
        }
    ) { _, item ->
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 24.dp)
                .padding(vertical = 8.dp),
            text = item.account.name.value,
            style = MaterialTheme.typography.titleLarge.copy(
                color = accountColor(item.account.color.value),
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun AccountCard(
    baseCurrency: String,
    accountData: AccountData,
    compactModeEnabled: Boolean,
    onBalanceClick: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            // Behind the content: the colored header covers it, so it frames only the rest.
            .outlineBehind(2.dp, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .clickable(
                onClick = onClick
            )
    ) {
        val account = accountData.account
        val currency = account.asset.code

        AccountHeader(
            accountData = accountData,
            currency = currency,
            baseCurrency = baseCurrency,
            onBalanceClick = onBalanceClick
        )

        // One line per credit card, so that the label and the amounts share a baseline: the
        // label in the text font, the amounts in the number font.
        accountData.creditCards.forEach { (card, usedAmount) ->
            Spacer(Modifier.height(12.dp))

            val used = usedAmount.format(currency, AmountKind.Spending)
            val amounts = card.creditLimit?.let {
                val limit = it.value.format(currency, AmountKind.Spending)
                stringResource(R.string.credit_used_of_limit, used, limit, currency)
            } ?: amountAndCode(usedAmount, currency, AmountKind.Spending)
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("account_credit_used"),
                text = buildAnnotatedString {
                    append(stringResource(R.string.credit_card_used, card.name.value))
                    append("  ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(amounts)
                    }
                },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        if (compactModeEnabled && accountData.creditCards.isNotEmpty()) {
            // Nothing follows them in compact mode: they would sit on the card's border.
            Spacer(Modifier.height(12.dp))
        }

        if (!compactModeEnabled) {
            Spacer(Modifier.height(12.dp))

            val gain = accountData.gain
            if (gain != null) {
                // An investment account with a value: what was invested, and what it made, without its
                // percentage and its color where they'd tell a hidden amount.
                val invested = invested(accountData.balance, gain, accountData.cash)
                TwoAmountsRow(
                    currency = currency,
                    startLabel = stringResource(R.string.invested),
                    startAmount = invested,
                    endLabel = formatGainPercent(gain, invested)
                        ?.takeUnless { AmountPrivacy.hidesHint(AmountKind.Invested) }
                        ?.let { stringResource(R.string.gain_percent, it) }
                        ?: stringResource(R.string.gain),
                    endAmount = gain,
                    endColor = when {
                        AmountPrivacy.hidesSign(AmountKind.Invested) -> MaterialTheme.colorScheme.onSurface
                        gain < 0 -> expenseRed(MaterialTheme.colorScheme.surface)
                        else -> incomeGreen(MaterialTheme.colorScheme.surface)
                    },
                    startKind = AmountKind.Invested,
                    endKind = AmountKind.Invested,
                )
            } else {
                // Their month said once, over the cards: each figure has the glyph Home's cards
                // have, and the label only for TalkBack.
                TwoAmountsRow(
                    currency = currency,
                    startLabel = stringResource(R.string.month_income),
                    startAmount = accountData.monthlyIncome,
                    endLabel = stringResource(R.string.month_expenses),
                    endAmount = accountData.monthlyExpenses,
                    // Green as on Home's cards, also in minimal colors; money out in the text's
                    // color, as amounts are.
                    startColor = incomeGreen(MaterialTheme.colorScheme.surface),
                    startIcon = R.drawable.ic_income,
                    endIcon = R.drawable.ic_expense,
                    startKind = accountData.incomeKind,
                    endKind = accountData.expensesKind,
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AccountHeader(
    accountData: AccountData,
    currency: String,
    baseCurrency: String,
    onBalanceClick: () -> Unit
) {
    val account = accountData.account
    // A tint of the account's color, stronger on dark themes. Its labels are in the color itself,
    // deepened or lightened until they read on it; its money is in the text's color.
    val color = accountColor(account.color.value)
    val headerColor = color.headerTintOver(MaterialTheme.colorScheme.surface)
    val contrastColor = readableOn(headerColor)
    val secondaryColor = color.onTint(headerColor)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerColor)
    ) {
        Spacer(Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(20.dp))

            ItemIconSDefaultIcon(
                iconName = account.icon?.id,
                defaultIcon = R.drawable.ic_custom_account_s,
                tint = contrastColor
            )

            Spacer(Modifier.width(8.dp))

            // A long name gives way to the labels after it, which would otherwise be pushed out.
            Text(
                modifier = Modifier.weight(1f, fill = false),
                text = account.name.value,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = contrastColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            if (account.archived) {
                Spacer(Modifier.width(8.dp))

                Text(
                    text = stringResource(R.string.archived),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = secondaryColor,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            if (!account.includeInBalance) {
                Spacer(Modifier.width(8.dp))

                Text(
                    text = stringResource(R.string.excluded),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = secondaryColor,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(Modifier.width(20.dp))
        }

        Spacer(Modifier.height(4.dp))

        BalanceRow(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickableNoIndication(rememberInteractionSource()) {
                    onBalanceClick()
                },
            textColor = contrastColor,
            currency = currency,
            balance = accountData.balance,

            // A step under the totals' figure, which leads.
            balanceFontSize = 24.sp,

            kind = AmountKind.Balance,
        )

        if (currency != baseCurrency && accountData.balanceBaseCurrency != null) {
            BalanceRow(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickableNoIndication(rememberInteractionSource()) {
                        onBalanceClick()
                    }
                    .testTag("baseCurrencyEquivalent"),
                textColor = contrastColor,
                currency = baseCurrency,
                balance = accountData.balanceBaseCurrency,
                balanceFontSize = 16.sp,
                kind = AmountKind.Balance,
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

/**
 * Whether the cards show this month's income and expenses, whose month is then said once above
 * them: full cards do, but for an investment account with its value entered, whose card shows
 * what was put in and what it made instead.
 */
internal fun AccountsState.showsMonthRow(): Boolean =
    !compactAccountsModeEnabled && shownAccountsData.any { it.gain == null }

// The active balance leads, as Home's balance does: its label over it, at the page's figure size
// and the page text's edge. Net worth follows on a line of its own, smaller.
@Composable
private fun Totals(currency: String, activeBalance: Double, netWorth: Double) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        SmallLabel(text = stringResource(R.string.active_balance))

        Spacer(Modifier.height(4.dp))

        BalanceRow(currency = currency, balance = activeBalance, kind = AmountKind.Balance)

        Spacer(Modifier.height(4.dp))

        Row {
            SmallLabel(
                modifier = Modifier.alignByBaseline(),
                text = stringResource(R.string.net_worth),
            )

            Spacer(Modifier.width(8.dp))

            Text(
                modifier = Modifier.alignByBaseline(),
                text = amountAndCode(netWorth, currency, AmountKind.Balance),
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

// A small grey label over amounts, in regular weight, so the amounts lead.
@Composable
private fun SmallLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
    )
}

@Composable
private fun AccountTypeFilter(
    types: ImmutableList<AccountType>,
    selected: AccountType?,
    onSelect: (AccountType?) -> Unit,
) {
    LazyRow(
        modifier = Modifier.testTag("accounts_type_filter")
    ) {
        item {
            Spacer(Modifier.width(16.dp))

            ListItem(
                icon = null,
                defaultIcon = R.drawable.ic_custom_account_s,
                text = stringResource(R.string.all_account_types),
                selected = selected == null,
            ) {
                onSelect(null)
            }
            Spacer(Modifier.width(12.dp))
        }

        items(items = types) { type ->
            ListItem(
                icon = type.iconName(),
                defaultIcon = R.drawable.ic_custom_account_s,
                text = type.displayName(),
                selected = type == selected,
            ) {
                onSelect(type)
            }
            Spacer(Modifier.width(12.dp))
        }

        item {
            Spacer(Modifier.width(4.dp))
        }
    }
}
