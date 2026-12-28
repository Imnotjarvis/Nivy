package com.nivy.wallet.ui.component.transaction

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.design.system.colors.tagBlue
import com.nivy.design.system.glass.glass
import com.nivy.wallet.utils.capitalizeLocal
import com.nivy.wallet.utils.unbroken
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.colors.tintOver
import kotlinx.collections.immutable.ImmutableList
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.accountColor

/**
 * A row's [tags], after its chips: "#Holiday #Family", in the tags' color. A line breaks only
 * between tags, never in a tag's name.
 */
@Composable
internal fun TransactionTags(tags: ImmutableList<Tag>, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = tags.joinToString(" ") { "#" + it.name.value.unbroken() },
        style = MaterialTheme.typography.labelMedium.copy(
            color = tagBlue(MaterialTheme.colorScheme.surfaceVariant),
            fontWeight = FontWeight.Normal
        )
    )
}

/**
 * A row's chips, 8 dp apart on as many lines as they take: its [category]'s, its account's when
 * [showAccount] (a deleted one's says so), or a transfer's two accounts, which say which way the
 * money went, then Left out. A chip opens its category's or account's page.
 */
@Composable
internal fun TransactionChips(
    transaction: Transaction,
    category: Category?,
    showAccount: Boolean,
    accounts: List<Account>,
    shouldShowAccountSpecificColorInTransactions: Boolean,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (category != null) {
            CategoryBadgeDisplay(category, nav)
        }

        if (transaction is Transfer) {
            TransferHeader(
                accounts = accounts,
                transaction = transaction,
                shouldShowAccountSpecificColorInTransactions = shouldShowAccountSpecificColorInTransactions
            )
        } else if (showAccount) {
            val account = account(
                accountId = transaction.getFromAccount().value,
                accounts = accounts
            )

            TransactionBadge(
                text = account?.name?.value ?: stringResource(R.string.deleted),
                color = account?.takeIf { shouldShowAccountSpecificColorInTransactions }
                    ?.let { accountColor(it.color.value) },
                icon = account?.icon?.id,
                defaultIcon = R.drawable.ic_custom_account_s
            ) {
                account?.let {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = account.id.value,
                            categoryId = null
                        )
                    )
                }
            }
        }

        if (transaction.metadata.leftOut) LeftOutChip()
    }
}

@Composable
private fun CategoryBadgeDisplay(
    category: Category,
    nav: Navigation,
) {
    TransactionBadge(
        text = category.name.value,
        color = categoryColor(category.color.value),
        icon = category.icon?.id,
        defaultIcon = R.drawable.ic_custom_category_s
    ) {
        // Navigation logic
        nav.navigateTo(
            TransactionsScreen(
                accountId = null,
                categoryId = category.id.value
            )
        )
    }
}

@Composable
@ReadOnlyComposable
internal fun getTransactionDescription(transaction: Transaction): String? {
    val paidFor = with(LocalTimeConverter.current) {
        transaction.metadata.paidForDateTime?.toLocalDateTime()
    }
    val description = transaction.description?.value
    return when {
        description != null -> description
        transaction.metadata.recurringRuleId != null &&
                transaction.settled &&
                paidFor != null -> {
            stringResource(
                R.string.bill_paid,
                paidFor.month.name.lowercase().capitalizeLocal(),
                paidFor.year.toString()
            )
        }

        else -> null
    }
}

/**
 * A pill naming a transaction's category or account. With the item's [color], a light tint of it
 * with the name and icon in the color itself, deepened until they read; without, a plain pill.
 */
@Composable
private fun TransactionBadge(
    text: String,
    color: Color?,
    icon: String?,
    @DrawableRes
    defaultIcon: Int,

    onClick: () -> Unit
) {
    val fill = color?.tintOver(MaterialTheme.colorScheme.surfaceVariant) ?: MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier
            // Not a pill's: as tall as wide, with a long name in large text, it would be a circle.
            .clip(MaterialTheme.shapes.large)
            .glass(fill, MaterialTheme.shapes.large)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(8.dp))

        val contrastColor = color?.onTint(fill) ?: readableOn(fill)

        ItemIconSDefaultIcon(
            iconName = icon,
            defaultIcon = defaultIcon,
            tint = contrastColor
        )

        Spacer(Modifier.width(4.dp))

        Text(
            // What's at the end keeps its room where the name goes on onto a second line.
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 8.dp),
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                color = contrastColor,
                fontWeight = FontWeight.ExtraBold
            )
        )

        // As much room after the text as before the icon's drawing, which sits a few dp inside
        // its box.
        Spacer(Modifier.width(14.dp))
    }
}

@Composable
private fun TransferHeader(
    accounts: List<Account>,
    transaction: Transfer,
    shouldShowAccountSpecificColorInTransactions: Boolean
) {
    val account = remember(accounts, transaction) {
        accounts.find { it.id == transaction.fromAccount }
    }
    val toAccount = remember(accounts, transaction) {
        accounts.find { it.id == transaction.toAccount }
    }
    TransferAccounts(
        account = account,
        toAccount = toAccount,
        accountColors = shouldShowAccountSpecificColorInTransactions,
    )
}

/**
 * A transfer's two accounts in one pill: the one it leaves, an arrow, the one it goes to; one over
 * the other where they don't fit side by side, so neither name is squeezed. With [accountColors],
 * each half takes its account's color. A deleted account reads as deleted.
 */
@Composable
fun TransferAccounts(
    account: Account?,
    toAccount: Account?,
    accountColors: Boolean,
    modifier: Modifier = Modifier,
) {
    // Two tinted halves where both accounts are there to color them; a plain pill otherwise.
    val tinted = accountColors && account != null && toAccount != null
    Layout(
        content = {
            TransferHalf(account, tinted) { color ->
                // Plain, in the middle between the name and the next icon's drawing; tinted, inside its own half.
                Spacer(Modifier.width(if (tinted) 12.dp else 16.dp))
                NivyIcon(icon = R.drawable.ic_arrow_right, tint = color)
                if (tinted) Spacer(Modifier.width(4.dp))
            }
            // As much room after the text as before the first icon's drawing, as a chip has.
            TransferHalf(toAccount, tinted) { Spacer(Modifier.width(14.dp)) }
        },
        modifier = modifier.clip(MaterialTheme.shapes.large),
        measurePolicy = BesideOrUnder,
    )
}

// The two halves side by side, or one over the other where that's too wide.
private object BesideOrUnder : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val widths = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val sideBySide = widths.sum() <= constraints.maxWidth
        val widest = widths.max().coerceAtMost(constraints.maxWidth)
        val (from, to) = measurables.zip(widths) { half, width ->
            half.measure(Constraints.fixedWidth(if (sideBySide) width else widest))
        }
        return if (sideBySide) {
            layout(from.width + to.width, maxOf(from.height, to.height)) {
                from.placeRelative(0, 0)
                to.placeRelative(from.width, 0)
            }
        } else {
            layout(widest, from.height + to.height) {
                from.placeRelative(0, 0)
                to.placeRelative(0, from.height)
            }
        }
    }

    // One over the other is as narrow as it gets: a row asks how much room its words need.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.minIntrinsicWidth(height) }
}

// One of a transfer's accounts, its icon and its name, on its own color when it's [tinted], then its
// [end] in the same color as they are.
@Composable
private fun TransferHalf(account: Account?, tinted: Boolean, end: @Composable (Color) -> Unit) {
    val own = account?.takeIf { tinted }?.let { accountColor(it.color.value) }
    val fill = own?.tintOver(MaterialTheme.colorScheme.surfaceVariant) ?: MaterialTheme.colorScheme.surface
    val color = own?.onTint(fill) ?: MaterialTheme.colorScheme.onSurface
    Row(Modifier.background(fill), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(8.dp))

        ItemIconSDefaultIcon(
            iconName = account?.icon?.id,
            defaultIcon = R.drawable.ic_custom_account_s,
            tint = color
        )

        Spacer(Modifier.width(4.dp))

        Text(
            // What's at the end keeps its room where the name goes on onto a second line.
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 8.dp),
            text = account?.name?.value ?: stringResource(R.string.deleted),
            style = MaterialTheme.typography.labelMedium.copy(
                color = color,
                fontWeight = FontWeight.ExtraBold
            )
        )

        end(color)
    }
}
