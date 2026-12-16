package com.nivy.wallet.ui.component.transaction

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.temp.migration.getTransactionType
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.colors.tintOver
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.wallet.AmountCurrencyB1
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDateTime
import java.util.UUID

/**
 * A transaction as a row of a panel, of its day's or its due section's, as [piece] places it: its
 * title, with its signed amount at the end, green for money in, orange while it's due ahead, red
 * once overdue, else the text's color; under them, a grey line each for its due date, its purchase
 * date and its description; its chips, then its [tags]; and, while it's due, Skip and Pay, Get or
 * Transfer. Without a title, its chips take the title's place. They leave out the page's own
 * account, [pageAccountId], and category, [pageCategoryId], which every row there would repeat,
 * but not a transfer's two accounts, which say which way the money went. The row is the tap target.
 */
@Suppress("LongMethod")
@Composable
fun TransactionCard(
    baseData: AppBaseData,
    transaction: Transaction,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    onPayOrGet: (Transaction) -> Unit,
    modifier: Modifier = Modifier,
    tags: ImmutableList<Tag> = persistentListOf(),
    piece: PanelPiece = PanelPiece.Alone,
    pageAccountId: UUID? = null,
    pageCategoryId: UUID? = null,
    onSkipTransaction: (Transaction) -> Unit = {},
    onClick: (Transaction) -> Unit,
) {
    val title = transaction.title?.value
    val category = chipCategory(transaction, baseData.categories, pageCategoryId)
    val showAccount = showsAccountChip(transaction, pageAccountId)
    val hasChips = category != null || showAccount || transaction.metadata.leftOut
    val chips = @Composable { chipsModifier: Modifier ->
        TransactionChips(
            modifier = chipsModifier,
            transaction = transaction,
            category = category,
            showAccount = showAccount,
            accounts = baseData.accounts,
            shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions
        )
    }
    Column(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                if (baseData.accounts.find { it.id == transaction.getFromAccount() } != null) {
                    onClick(transaction)
                }
            }
            .testTag("transaction_card")
            .padding(horizontal = RowSide)
            .padding(
                top = if (piece.first) PanelEdge else FullRowEdge,
                bottom = if (piece.last) PanelEdge else FullRowEdge
            )
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (title == null && hasChips) {
                chips(Modifier.weight(1f))
            } else {
                // A transaction with neither a title nor a chip to show, as on its account's page,
                // goes by its type, as a compact row does.
                Text(
                    modifier = Modifier.weight(1f),
                    text = title ?: stringResource(transaction.getTransactionType().label()),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            // Beside chips, in the middle of their first line; beside a title, on its first line.
            Box(
                modifier = Modifier.heightIn(min = if (title == null && hasChips) ChipHeight else 0.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                RowAmount(transaction)
            }
        }

        RowNotes(transaction)

        if (title != null && hasChips) {
            Spacer(Modifier.height(8.dp))
            chips(Modifier)
        }

        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            TransactionTags(tags)
        }

        if (!transaction.settled) {
            Spacer(Modifier.height(12.dp))
            DueButtons(
                transaction = transaction,
                onSkip = onSkipTransaction,
                onPayOrGet = onPayOrGet
            )
        }
    }
}

/**
 * The category whose chip a row shows: its own, but not on that category's page, [pageCategoryId],
 * where every row would repeat it.
 */
internal fun chipCategory(transaction: Transaction, categories: List<Category>, pageCategoryId: UUID?): Category? =
    category(transaction.category?.value, categories)?.takeUnless { it.id.value == pageCategoryId }

/**
 * Whether a row shows its account's chip: not on that account's page, [pageAccountId], where every
 * row would repeat it; a transfer's two accounts always, which say which way the money went.
 */
internal fun showsAccountChip(transaction: Transaction, pageAccountId: UUID?): Boolean =
    transaction is Transfer || transaction.getFromAccount().value != pageAccountId

/**
 * A row's signed amount, on one line, never cut; a transfer into another currency, what it arrives
 * as, in grey under it.
 */
@Composable
private fun RowAmount(transaction: Transaction) {
    val value = transaction.getFromValue()
    val type = transaction.getTransactionType()
    val dueDate = with(LocalTimeConverter.current) {
        transaction.time.takeUnless { transaction.settled }?.toLocalDateTime()
    }
    Column(horizontalAlignment = Alignment.End) {
        SignedAmount(
            type = type,
            amount = value.amount.value,
            currency = value.asset.code,
            color = amountColor(type, dueDate)
        )
        if (transaction is Transfer && transaction.toValue.asset.code != value.asset.code) {
            Text(
                text = amountAndCode(transaction.toValue.amount.value, transaction.toValue.asset.code),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.End
                )
            )
        }
    }
}

/**
 * An amount as a row shows it at the end of its title's first line, a transaction's or a planned
 * payment's: the sign of its [type] ([amountPrefix]), then the amount with its currency's code
 * ("-750.00 EUR"), in [color].
 */
@Composable
fun SignedAmount(
    type: TransactionType,
    amount: Double,
    currency: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        modifier = modifier,
        text = amountPrefix(type) + amountAndCode(amount, currency),
        style = MaterialTheme.typography.numberBodyLarge.copy(
            color = color,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End
        )
    )
}

/**
 * An amount's color on a panel: money in green, an expense orange while it's due ahead and red once
 * overdue, a warning also in minimal colors; any other expense and a transfer, money that only
 * moves, in the text's color.
 */
@Composable
@ReadOnlyComposable
private fun amountColor(type: TransactionType, dueDate: LocalDateTime?): Color {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val timeProvider = LocalTimeProvider.current
    return when {
        type == TransactionType.INCOME -> incomeGreen(panel)
        type == TransactionType.TRANSFER || dueDate == null -> MaterialTheme.colorScheme.onSurface
        dueDate.isAfter(timeProvider.localNow()) -> upcomingOrange(panel)
        dueDate.isBefore(timeProvider.localDateNow().atStartOfDay()) -> expenseRed(panel)
        else -> MaterialTheme.colorScheme.onSurface
    }
}

/**
 * Under a row's title, full width and a line each, in grey: its due date, orange while it's ahead,
 * its purchase date, as a credit card's expense is listed on its charge date, and its description.
 */
@Composable
private fun RowNotes(transaction: Transaction) {
    val style = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Normal
    )
    val timeFormatter = LocalTimeFormatter.current
    val dueDate = transaction.time.takeUnless { transaction.settled }
    if (dueDate != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.due_on,
                with(timeFormatter) { dueDate.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true)) }
            ),
            style = if (dueDate.isAfter(LocalTimeProvider.current.utcNow())) {
                style.copy(color = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant))
            } else {
                style
            }
        )
    }

    val purchaseDate = transaction.metadata.purchaseDateTime
    if (purchaseDate != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            modifier = Modifier.testTag("transaction_purchase_date"),
            text = stringResource(
                R.string.purchased_on,
                with(timeFormatter) { purchaseDate.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true)) }
            ),
            style = style
        )
    }

    val description = getTransactionDescription(transaction)
    if (!description.isNullOrBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = description,
            style = style,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A due row's Skip, on the page's color, and Pay, Get or Transfer, in the accent, as every main
 * action is: side by side, as wide as the row's content.
 */
@Composable
private fun DueButtons(
    transaction: Transaction,
    onSkip: (Transaction) -> Unit,
    onPayOrGet: (Transaction) -> Unit,
) {
    Row {
        NivyButton(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.skip),
            wrapContentMode = false,
            backgroundColor = MaterialTheme.colorScheme.surface,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        ) {
            onSkip(transaction)
        }

        Spacer(Modifier.width(8.dp))

        NivyButton(
            modifier = Modifier.weight(1f),
            text = stringResource(
                when (transaction.getTransactionType()) {
                    TransactionType.INCOME -> R.string.get
                    TransactionType.EXPENSE -> R.string.pay
                    TransactionType.TRANSFER -> R.string.transfer
                }
            ),
            wrapContentMode = false,
            backgroundColor = Nivy,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = White,
                fontWeight = FontWeight.Bold
            )
        ) {
            onPayOrGet(transaction)
        }
    }
}

@Composable
fun TypeAmountCurrency(
    transactionType: TransactionType,
    dueDate: LocalDateTime?,
    currency: String,
    amount: Double,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.testTag("type_amount_currency"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        val style = when (transactionType) {
            TransactionType.INCOME -> {
                AmountTypeStyle(
                    icon = R.drawable.ic_income,
                    color = incomeGreen(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            TransactionType.EXPENSE -> {
                when {
                    dueDate != null && dueDate.isAfter(LocalTimeProvider.current.localNow()) -> {
                        // Upcoming Expense
                        AmountTypeStyle(
                            icon = R.drawable.ic_expense,
                            color = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }

                    dueDate != null && dueDate.isBefore(LocalTimeProvider.current.localDateNow().atStartOfDay()) -> {
                        // Overdue Expense: a warning, red also in minimal colors.
                        AmountTypeStyle(
                            icon = R.drawable.ic_overdue,
                            color = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }

                    else -> {
                        // Normal Expense: money out, in the text's color, its icon on a neutral
                        // gray; red means over or below zero.
                        AmountTypeStyle(
                            icon = R.drawable.ic_expense,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            TransactionType.TRANSFER -> {
                // Transfer: money that only moves, in the text's color. The accent means
                // action, choice and state, never money.
                AmountTypeStyle(
                    icon = R.drawable.ic_transfer,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // The icon on a light tint of the amount's color, in the color itself, deepened until it reads.
        val iconFill = style.color.tintOver(MaterialTheme.colorScheme.surfaceVariant)
        NivyIcon(
            modifier = Modifier
                .background(iconFill, PillShape),
            icon = style.icon,
            tint = style.color.onTint(iconFill)
        )

        Spacer(Modifier.width(12.dp))

        AmountCurrencyB1(
            amount = amount,
            currency = currency,
            textColor = style.color,
            prefix = amountPrefix(transactionType)
        )

        Spacer(Modifier.width(24.dp))
    }
}

/**
 * The sign before a transaction's amount: "+" for income, "-" for expenses, none for transfers.
 * It tells them apart where color doesn't: money out is in the text's color, as a transfer is.
 */
fun amountPrefix(type: TransactionType): String = when (type) {
    TransactionType.INCOME -> "+"
    TransactionType.EXPENSE -> "-"
    TransactionType.TRANSFER -> ""
}

private data class AmountTypeStyle(
    @DrawableRes val icon: Int,
    val color: Color
)

// A full row's content is 12 dp from its neighbors' edges, and the panel's edges 16 dp from the
// content of its first and last rows: the panel's edge is as far from its content as its sides.
private val FullRowEdge = 12.dp
private val PanelEdge = 16.dp

// The chips' height: an amount beside them, where a row has no title, is in the middle of their
// first line.
private val ChipHeight = 32.dp
