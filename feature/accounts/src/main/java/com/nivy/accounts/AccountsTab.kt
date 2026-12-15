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
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.Gray
import com.nivy.domain.usecase.account.invested
import com.nivy.wallet.ui.displayName
import com.nivy.wallet.ui.iconName
import com.nivy.wallet.ui.theme.components.TabHeader
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatGainPercent
import kotlinx.collections.immutable.ImmutableList
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.base.model.Theme
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountData
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.BalanceRowMini
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.ReorderButton
import com.nivy.wallet.ui.theme.components.ReorderModalSingleType
import com.nivy.wallet.ui.theme.components.TwoAmountsRow
import com.nivy.design.system.colors.readableOn
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID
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
    var listState = rememberLazyListState()
    if (!state.accountsData.isEmpty()) {
        listState = rememberScrollPositionListState(key = "accounts_lazy_column")
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        state = listState
    ) {
        item {
            TabHeader(title = stringResource(R.string.accounts)) {
                // The tab's own add, a new account; the bar's + adds transactions.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
            if (!state.hideTotalBalance) {
                Column(Modifier.graphicsLayer { alpha = totalsShown.value }) {
                    Spacer(Modifier.height(16.dp))
                    TwoAmountsRow(
                        currency = state.baseCurrency,
                        startLabel = stringResource(id = R.string.active_balance),
                        startAmount = state.totalBalanceWithoutExcluded.toDoubleOrNull() ?: 0.00,
                        endLabel = stringResource(id = R.string.net_worth),
                        endAmount = state.totalBalanceWithExcluded.toDoubleOrNull() ?: 0.00
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            if (state.accountTypes.size > 1) {
                AccountTypeFilter(
                    types = state.accountTypes,
                    selected = state.typeFilter,
                    onSelect = { onEvent(AccountsEvent.OnTypeFilter(it)) }
                )
            }
        }
        items(state.shownAccountsData, key = { it.account.id.value }) {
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
                Spacer(Modifier.height(16.dp))
                AccountCard(
                    baseCurrency = state.baseCurrency,
                    accountData = it,
                    compactModeEnabled = state.compactAccountsModeEnabled,
                    onBalanceClick = {
                        nav.navigateTo(
                            TransactionsScreen(
                                accountId = it.account.id.value,
                                categoryId = null
                            )
                        )
                    }
                ) {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = it.account.id.value,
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
            Spacer(Modifier.height(150.dp)) // scroll hack
        }
    }

    ReorderModalSingleType(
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

            val used = usedAmount.format(currency)
            val amounts = card.creditLimit?.let {
                stringResource(R.string.credit_used_of_limit, used, it.value.format(currency), currency)
            } ?: amountAndCode(usedAmount, currency)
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
                // An investment account with a value: what was invested, and what it made.
                val invested = invested(accountData.balance, gain, accountData.cash)
                TwoAmountsRow(
                    currency = currency,
                    startLabel = stringResource(R.string.invested),
                    startAmount = invested,
                    endLabel = formatGainPercent(gain, invested)
                        ?.let { stringResource(R.string.gain_percent, it) }
                        ?: stringResource(R.string.gain),
                    endAmount = gain,
                    endColor = if (gain < 0) {
                        expenseRed(MaterialTheme.colorScheme.surface)
                    } else {
                        incomeGreen(MaterialTheme.colorScheme.surface)
                    },
                )
            } else {
                TwoAmountsRow(
                    currency = currency,
                    startLabel = stringResource(R.string.month_income),
                    startAmount = accountData.monthlyIncome,
                    endLabel = stringResource(R.string.month_expenses),
                    endAmount = accountData.monthlyExpenses,
                    // Green and red as on Home's cards, also in minimal colors.
                    startColor = incomeGreen(MaterialTheme.colorScheme.surface),
                    endColor = expenseRed(MaterialTheme.colorScheme.surface),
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

            balanceFontSize = 30.sp,

        )

        if (currency != baseCurrency && accountData.balanceBaseCurrency != null) {
            BalanceRowMini(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickableNoIndication(rememberInteractionSource()) {
                        onBalanceClick()
                    }
                    .testTag("baseCurrencyEquivalent"),
                textColor = contrastColor,
                currency = baseCurrency,
                balance = accountData.balanceBaseCurrency,
            )
        }

        Spacer(Modifier.height(16.dp))
    }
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

/** Four accounts, for the previews and the screenshot tests. */
@Composable
private fun AccountsTabSample(theme: Theme, compact: Boolean) {
    NivyPreview(theme = theme) {
        val acc1 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Phyre"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc2 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("DSK"),
            color = ColorInt(Palette.GreenLight.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc3 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Revolut"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = IconAsset.unsafe("revolut"),
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc4 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Cash"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = IconAsset.unsafe("cash"),
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )
        val accounts = persistentListOf(
            AccountData(
                account = acc1,
                balance = 2125.0,
                balanceBaseCurrency = null,
                monthlyExpenses = 920.0,
                monthlyIncome = 3045.0,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc2,
                balance = 12125.21,
                balanceBaseCurrency = null,
                monthlyExpenses = 1350.50,
                monthlyIncome = 8000.48,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc3,
                balance = 1200.0,
                balanceBaseCurrency = 1979.64,
                monthlyExpenses = 750.0,
                monthlyIncome = 1000.30,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc4,
                balance = 820.0,
                balanceBaseCurrency = null,
                monthlyExpenses = 340.0,
                monthlyIncome = 400.0,
                creditCards = persistentListOf()
            ),
        )
        val state = AccountsState(
            baseCurrency = "BGN",
            accountsData = accounts,
            shownAccountsData = accounts,
            accountTypes = persistentListOf(),
            typeFilter = null,
            archivedCount = 0,
            showArchived = false,
            totalBalanceWithExcluded = "25.54",
            totalBalanceWithoutExcluded = "25.54",
            reorderVisible = false,
            compactAccountsModeEnabled = compact,
            hideTotalBalance = false,
            loaded = true,
        )
        // Previews and screenshots draw one frame: the cards as shown, not as they start to fade in.
        UI(state = state, animated = false)
    }
}

@Preview
@Composable
private fun PreviewAccountsTabCompactModeDisabled() = AccountsTabSample(Theme.LIGHT, compact = false)

@Preview
@Composable
private fun PreviewAccountsTabCompactModeEnabled() = AccountsTabSample(Theme.LIGHT, compact = true)

/** For screen shot testing **/
@Composable
fun AccountsTabNonCompactUITest(dark: Boolean) =
    AccountsTabSample(theme = if (dark) Theme.DARK else Theme.LIGHT, compact = false)

/** For screen shot testing **/
@Composable
fun AccountsTabCompactUITest(dark: Boolean) =
    AccountsTabSample(theme = if (dark) Theme.DARK else Theme.LIGHT, compact = true)
