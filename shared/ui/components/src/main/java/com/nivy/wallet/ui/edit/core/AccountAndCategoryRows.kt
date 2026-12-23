package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.ui.R
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.utils.unbroken

// The rows all the editors have: what their item is paid with, where a transfer goes, and the category.

/** What the account of an item of [type] is called, on its row and on the sheet it's chosen on. */
@Composable
@ReadOnlyComposable
internal fun accountLabel(type: TransactionType): String = stringResource(
    when (type) {
        TransactionType.INCOME -> R.string.add_money_to
        TransactionType.EXPENSE -> R.string.pay_with
        TransactionType.TRANSFER -> R.string.from
    }
)

/**
 * The [account] of an item of [type], or the [creditCard] it's paid with, with a note of the account that
 * card is charged to and, once there's a [charge], of the day. A tap chooses another.
 */
@Composable
fun PayWithRow(
    type: TransactionType,
    account: Account?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    creditCard: CreditCard? = null,
    charge: CardCharge? = null,
    loaded: Boolean = true,
) {
    EditorRow(
        modifier = modifier,
        name = accountLabel(type),
        value = (creditCard?.name ?: account?.name)?.value.orEmpty(),
        note = account?.takeIf { creditCard != null }?.let { chargedTo(it, charge) },
        loaded = loaded,
        onClick = onClick,
    ) {
        when {
            account == null -> RowIcon(R.drawable.ic_accounts)
            creditCard != null -> CardIcon(account)
            else -> AccountIcon(account)
        }
    }
}

@Composable
@ReadOnlyComposable
private fun chargedTo(account: Account, charge: CardCharge?): String {
    val name = account.name.value
    return if (charge == null) {
        stringResource(R.string.charged_to, name)
    } else {
        stringResource(R.string.charged_to_on, name, dayLabel(charge.day).unbroken())
    }
}

/** The [account] a transfer goes to, or an offer to choose one. */
@Composable
fun ToAccountRow(account: Account?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    EditorRow(
        modifier = modifier,
        name = stringResource(R.string.to),
        value = account?.name?.value ?: stringResource(R.string.choose),
        offers = account == null,
        onClick = onClick,
    ) {
        if (account == null) RowIcon(R.drawable.ic_accounts) else AccountIcon(account)
    }
}

/** The item's [category], or an offer to add one. */
@Composable
fun CategoryRow(category: Category?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    EditorRow(
        modifier = modifier,
        name = stringResource(R.string.category),
        value = category?.name?.value ?: stringResource(R.string.add),
        offers = category == null,
        onClick = onClick,
    ) {
        if (category == null) RowIcon(R.drawable.home_more_menu_categories) else CategoryIcon(category)
    }
}
