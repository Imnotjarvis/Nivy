package com.nivy.wallet.ui.component.quickadd

import com.nivy.design.system.colors.tinted
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountId
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.amountPrefix
import com.nivy.wallet.ui.component.transaction.compactRowPadding
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.amountKind

/**
 * A quick add as a row of the add menu: its category's icon on its color, its name, and at the
 * row's end its signed amount, colored as in their list, or that it's entered each time. A tap adds
 * it; a long press, which TalkBack names Edit, opens it. The amount is measured first and is never
 * cut or shrunk: the name wraps in what's left.
 */
@Composable
fun QuickAddMenuRow(
    quickAdd: QuickAdd,
    baseData: AppBaseData,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.edit),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickAddIcon(quickAdd, baseData, size = 32.dp, on = surface, plain = MaterialTheme.colorScheme.surfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            modifier = Modifier.weight(1f),
            text = quickAdd.name(baseData),
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.width(16.dp))
        // The sign says whether it's money in or out, in minimal colors too.
        val amount = quickAdd.signedAmount(baseData)
        Text(
            text = amount ?: stringResource(R.string.any_amount),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = if (amount == null) {
                    Gray
                } else {
                    amountColor(quickAdd.type, surface, MaterialTheme.colorScheme.onSurface)
                },
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

/**
 * A quick add as a row of their list's panel, [piece], as Home's compact rows show a transaction: its
 * category's icon on its color, its name over its account, and its signed amount, or that it's entered
 * each time.
 */
@Composable
fun QuickAddRow(
    quickAdd: QuickAdd,
    baseData: AppBaseData,
    piece: PanelPiece,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier
            .panelPiece(piece, panel)
            .clickable(onClick = onClick)
            .compactRowPadding(piece),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickAddIcon(quickAdd, baseData, size = 40.dp, on = panel, plain = MaterialTheme.colorScheme.surface)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = quickAdd.name(baseData),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = quickAdd.accounts(baseData),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        val amount = quickAdd.signedAmount(baseData)
        if (amount == null) {
            Text(
                text = stringResource(R.string.any_amount),
                style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                maxLines = 1,
            )
        } else {
            Text(
                text = amount,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = amountColor(quickAdd.type, panel, MaterialTheme.colorScheme.onSurface),
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

/** What names a quick add: its title, else its category's name, else its type. */
@Composable
@ReadOnlyComposable
fun QuickAdd.name(baseData: AppBaseData): String =
    title?.value
        ?: baseData.categories.find { it.id == category }?.name?.value
        ?: stringResource(type.label())

/** Its amount, signed, in its account's currency; null when it's entered each time. */
internal fun QuickAdd.signedAmount(baseData: AppBaseData): String? =
    amount?.let { amountPrefix(type) + amountAndCode(it.value, currency(baseData), type.amountKind) }

/**
 * The color of an amount of [type] on [background], in the add menu and in the list alike: income's
 * green; money out and transfers in the [text] color, as the transactions' amounts are, a minus
 * sign saying which is money out.
 */
internal fun amountColor(type: TransactionType, background: Color, text: Color): Color =
    when (type) {
        TransactionType.INCOME -> incomeGreen(background)
        TransactionType.EXPENSE, TransactionType.TRANSFER -> text
    }

/** The currency of the account it's added to. */
fun QuickAdd.currency(baseData: AppBaseData): String =
    baseData.accounts.find { it.id == account }?.asset?.code ?: baseData.baseCurrency

// Its account, or a transfer's two.
@Composable
@ReadOnlyComposable
private fun QuickAdd.accounts(baseData: AppBaseData): String {
    fun name(id: AccountId) = baseData.accounts.find { it.id == id }?.name?.value
    val from = name(account) ?: stringResource(R.string.deleted)
    val to = toAccount ?: return from
    return "$from → ${name(to) ?: stringResource(R.string.deleted)}"
}

// The category's icon on a light tint of its color over what it's [on], as Home's compact rows draw it;
// a transfer's arrows, or no category's icon, on [plain].
@Composable
private fun QuickAddIcon(quickAdd: QuickAdd, baseData: AppBaseData, size: Dp, on: Color, plain: Color) {
    val category = baseData.categories.find { it.id == quickAdd.category }
    val tinted = category?.let { categoryColor(it.color.value).tinted(on) }
    val background = tinted?.fill ?: plain
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (quickAdd.type == TransactionType.TRANSFER) {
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
