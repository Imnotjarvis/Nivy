package com.nivy.wallet.ui.component.transaction

import com.nivy.design.system.colors.tinted
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getTransactionType
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.domain.pure.transaction.amountKind
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.amountAndCode
import java.util.UUID

/**
 * A transaction in one row of its day's panel, as [piece] places it: its category's icon, its title
 * over its account, and the signed amount at the end in income's green or the text's color. Its
 * tags and description stay on the full row. One left out of the statistics says so after its
 * account, or under it where the two don't fit side by side. On its account's page,
 * [pageAccountId], a row doesn't repeat the account; a transfer's two accounts stay.
 */
@Composable
fun CompactTransactionRow(
    baseData: AppBaseData,
    transaction: Transaction,
    onClick: (Transaction) -> Unit,
    modifier: Modifier = Modifier,
    piece: PanelPiece = PanelPiece.Alone,
    pageAccountId: UUID? = null,
) {
    val type = transaction.getTransactionType()
    val category = category(transaction.category?.value, baseData.categories)
    val account = account(transaction.getFromAccount().value, baseData.accounts)
    val toAccount = (transaction as? Transfer)?.let { account(it.toAccount.value, baseData.accounts) }
    val panel = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier
            .panelPiece(piece, panel)
            .clickable {
                // Like the full row: a transaction of a deleted account doesn't open.
                if (account != null) onClick(transaction)
            }
            .testTag("compact_transaction_row")
            .compactRowPadding(piece),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryCircle(type, category)

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transaction.title?.value ?: category?.name?.value ?: stringResource(type.label()),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AccountsLine(transaction, account, toAccount, pageAccountId)
        }

        Spacer(Modifier.width(8.dp))

        val value = transaction.getFromValue()
        Text(
            text = amountPrefix(type) + amountAndCode(value.amount.value, value.asset.code, transaction.amountKind),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = when (type) {
                    TransactionType.INCOME -> incomeGreen(panel)
                    TransactionType.EXPENSE, TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                },
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}

/**
 * The circle a transaction's compact row and a quick add start with, [size] wide: the [category]'s icon
 * in a deeper shade of its color on a light tint of it over what the circle is [on]. Without a category,
 * the circle is [plain]; a transfer's has arrows.
 */
@Composable
internal fun CategoryCircle(
    type: TransactionType,
    category: Category?,
    size: Dp = 40.dp,
    on: Color = MaterialTheme.colorScheme.surfaceVariant,
    // The page's color, as the full row's buttons have on its grey.
    plain: Color = MaterialTheme.colorScheme.surface,
) {
    val tinted = category?.let { categoryColor(it.color.value).tinted(on) }
    val background = tinted?.fill ?: plain
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (type == TransactionType.TRANSFER) {
            NivyIcon(icon = R.drawable.ic_transfer, tint = MaterialTheme.colorScheme.onSurface)
        } else {
            ItemIconSDefaultIcon(
                iconName = category?.icon?.id,
                defaultIcon = R.drawable.ic_custom_category_s,
                tint = tinted?.content ?: readableOn(background),
            )
        }
    }
}

/**
 * A compact row's second line: its account's name, or a transfer's two, whole, then Left out, or
 * under them where both don't fit. On its account's page, [pageAccountId], the name is left out; a
 * transfer's two stay.
 */
@Composable
private fun AccountsLine(transaction: Transaction, account: Account?, toAccount: Account?, pageAccountId: UUID?) {
    val names = accountNames(transaction, account, toAccount, pageAccountId, stringResource(R.string.deleted))
    if (names == null && !transaction.metadata.leftOut) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (names != null) {
            Text(
                text = names,
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (transaction.metadata.leftOut) LeftOutPill()
    }
}

/**
 * The names on a compact row's account line: its [account]'s, or a transfer's two, "Bank → Savings",
 * one deleted since named [deleted]. None on its account's page, [pageAccountId]; a transfer's two
 * stay.
 */
internal fun accountNames(
    transaction: Transaction,
    account: Account?,
    toAccount: Account?,
    pageAccountId: UUID?,
    deleted: String,
): String? = when {
    transaction is Transfer -> "${account?.name?.value ?: deleted} → ${toAccount?.name?.value ?: deleted}"
    transaction.getFromAccount().value == pageAccountId -> null
    else -> account?.name?.value ?: deleted
}

/** What names a transaction with neither a title nor a category. */
fun TransactionType.label(): Int = when (this) {
    TransactionType.INCOME -> R.string.income
    TransactionType.EXPENSE -> R.string.expense
    TransactionType.TRANSFER -> R.string.transfer
}

/** A compact row's content is 8 dp from its neighbors' edges, and 12 dp from the panel's top and bottom ones. */
internal fun Modifier.compactRowPadding(piece: PanelPiece): Modifier = padding(
    start = RowSide,
    top = if (piece.first) 12.dp else 8.dp,
    end = RowSide,
    bottom = if (piece.last) 12.dp else 8.dp,
)
