package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.wallet.ui.component.IncomeExpensesCards
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.transaction.netKind
import com.nivy.wallet.ui.component.InvestmentCards
import com.nivy.wallet.ui.component.ItemStatisticToolbar
import com.nivy.wallet.utils.balancePrefix
import com.nivy.wallet.utils.flowKind
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.StatusBarDarkText
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.ItemIconMDefaultIcon
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.isDarkColor
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import kotlinx.collections.immutable.persistentListOf
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.onTint

@Composable
internal fun Header(
    screen: TransactionsScreen,
    // The figures in the cards, and a category's under its name, are the month's, and change with it.
    month: ChangingContent<TransactionsState>,
    itemColor: Color,
    pickedColor: Color,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBalanceClick: () -> Unit,
    onUpdateValue: (() -> Unit)?,
) {
    val content = month.shown.content
    val account = content.account
    val category = content.category
    val currency = content.currency
    val investment = content.investment
    val treatTransfersAsIncomeExpense = content.treatTransfersAsIncomeExpense
    val contrastColor = readableOn(itemColor)
    // The account's or category's color, deepened or lightened until it reads on its tint: for
    // labels and dates, never for money, which is in contrastColor.
    val secondaryColor = pickedColor.onTint(itemColor)

    val darkColor = isDarkColor(itemColor)
    StatusBarDarkText(darkText = !darkColor)

    Column(
        modifier = Modifier.background(itemColor)
    ) {
        // The account transfers Reports opens, as a category.
        val transfers = screen.transactions.any { it is Transfer }

        // Only an account, or a category of the person's, can be edited or deleted: not the
        // Unspecified page, nor the account transfers.
        val editable = (account != null || category != null) && !screen.unspecifiedCategory && !transfers

        // What a total by its side is, to hide it by: an account's over all time would tell its balance, and
        // transfers are spending on either side.
        fun totalKind(side: AmountKind): AmountKind = when {
            transfers -> AmountKind.Spending
            account != null -> month.shown.period.totalKind(side)
            else -> side
        }

        ItemStatisticToolbar(
            onEdit = onEdit,
            onDelete = onDelete,
            showEditButton = editable,
            showDeleteButton = editable,
        )

        Spacer(Modifier.height(24.dp))

        Item(
            contrastColor = contrastColor,
            secondaryColor = secondaryColor,
            account = account,
            category = category,
            onClick = onEdit,
        )

        // A category's figure, or the unspecified one's, is its month's; an account's, its balance, isn't.
        if (account == null) {
            val kind = totalKind(content.figureKind)
            InPlace(month) {
                PageFigure(
                    balance = content.balance,
                    currency = currency,
                    textColor = contrastColor,
                    prefix = category?.let { balancePrefix(content.income, content.expenses) }
                        ?.takeUnless { AmountPrivacy.hidesSign(kind) },
                    kind = kind,
                    onClick = onBalanceClick,
                )
            }
        } else {
            PageFigure(
                balance = content.balance,
                currency = currency,
                textColor = contrastColor,
                prefix = null,
                kind = AmountKind.Balance,
                onClick = onBalanceClick,
            )
        }

        if (currency != content.baseCurrency && content.balanceBaseCurrency != null) {
            BalanceRow(
                modifier = Modifier
                    .padding(start = 32.dp, end = 24.dp)
                    .clickableNoIndication(rememberInteractionSource()) {
                        onBalanceClick()
                    },
                textColor = contrastColor,
                currency = content.baseCurrency,
                balance = content.balanceBaseCurrency,
                balanceFontSize = 26.sp,
                kind = AmountKind.Balance,
            )
        }

        investment?.values?.firstOrNull()?.let { latest ->
            Text(
                modifier = Modifier.padding(start = 32.dp, end = 24.dp),
                text = stringResource(
                    R.string.last_value_update,
                    with(LocalTimeFormatter.current) {
                        latest.value.time.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true))
                    }
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = secondaryColor,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(Modifier.height(20.dp))

        val nav = navigation()
        if (investment != null && account != null && onUpdateValue != null) {
            InvestmentCards(
                currency = currency,
                invested = investment.invested,
                gain = investment.gain,
                cash = investment.cash,
                transfersIn = investment.transfersIn,
                // The page's surface, which the header's tint is made to stand off.
                tileColor = MaterialTheme.colorScheme.surface,
                onAddTransfer = {
                    nav.navigateTo(
                        EditTransactionScreen(
                            initialTransactionId = null,
                            type = TransactionType.TRANSFER,
                            toAccountId = account.id.value,
                        )
                    )
                },
                onUpdateValue = onUpdateValue,
            )
        } else {
            // An account's tiles open its pie charts. A category's have none to open, so they take no tap.
            val pieChart: (TransactionType) -> (() -> Unit)? = { type ->
                account?.let {
                    {
                        nav.navigateTo(
                            PieChartStatisticScreen(
                                type = type,
                                accountList = persistentListOf(it.id.value),
                                treatTransfersAsIncomeExpense = treatTransfersAsIncomeExpense
                            )
                        )
                    }
                }
            }
            InPlace(month) {
                IncomeExpensesCards(
                    history = content.history,
                    currency = currency,
                    income = content.income,
                    expenses = content.expenses,

                    hasAddButtons = true,

                    // The page's surface, which the header's tint is made to stand off.
                    tileColor = MaterialTheme.colorScheme.surface,
                    incomeKind = totalKind(AmountKind.Income),
                    expensesKind = totalKind(AmountKind.Spending),
                    incomeHeaderCardClicked = pieChart(TransactionType.INCOME),
                    expenseHeaderCardClicked = pieChart(TransactionType.EXPENSE),
                ) { trnType ->
                    nav.navigateTo(
                        EditTransactionScreen(
                            initialTransactionId = null,
                            type = trnType,
                            accountId = account?.id?.value,
                            categoryId = category?.id?.value
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

// What a category's figure is, its income less its expenses, to hide it by.
private val PageContent.figureKind: AmountKind
    get() = history.filterIsInstance<TransactionHistoryEntry>()
        .map { it.transaction }
        .countedInStats()
        .netKind(flowKind(income, expenses))

// What the account holds, or what the category's month comes to, under its name.
@Composable
private fun PageFigure(
    balance: Double,
    currency: String,
    textColor: Color,
    prefix: String?,
    kind: AmountKind,
    onClick: () -> Unit,
) {
    BalanceRow(
        modifier = Modifier
            // 16 dp at the end, not 24: with them, a figure in the millions just fits a phone 360 dp wide.
            .padding(start = 32.dp, end = 16.dp)
            .testTag("balance")
            .clickableNoIndication(rememberInteractionSource(), onClick),
        textColor = textColor,
        currency = currency,
        balance = balance,
        balanceAmountPrefix = prefix,
        kind = kind,
    )
}

@Composable
private fun Item(
    contrastColor: Color,
    secondaryColor: Color,
    account: Account?,
    category: Category?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = 22.dp, end = 24.dp)
            .clickableNoIndication(rememberInteractionSource(), onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ItemIconMDefaultIcon(
            iconName = (account?.icon ?: category?.icon)?.id,
            defaultIcon = if (account != null) R.drawable.ic_custom_account_m else R.drawable.ic_custom_category_m,
            tint = contrastColor
        )

        Spacer(Modifier.width(8.dp))

        // "(excluded)" goes under a name that leaves it no room.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = (account?.name ?: category?.name)?.value ?: stringResource(R.string.unspecified),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = contrastColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            if (account?.includeInBalance == false) {
                Text(
                    text = stringResource(R.string.excluded),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = secondaryColor,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
