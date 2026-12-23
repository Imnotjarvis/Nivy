package com.nivy.wallet.ui.edit.core

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.design.system.colors.accountColor
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivyIcon

/** One of the app's own icons, as an editor's rows have it. */
@Composable
fun RowIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    NivyIcon(icon = icon, modifier = modifier, size = IconSize.Large)
}

/** [account]'s icon in a circle of its color, tinted as it reads [on] a panel, or on another color. */
@Composable
fun AccountIcon(
    account: Account,
    modifier: Modifier = Modifier,
    on: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    TintedCircle(accountColor(account.color.value), on, modifier) { tint ->
        ItemIconSDefaultIcon(account.icon?.id, R.drawable.ic_custom_account_s, tint = tint)
    }
}

/** A credit card's icon, in the color of the [account] it's charged to. */
@Composable
fun CardIcon(
    account: Account,
    modifier: Modifier = Modifier,
    on: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    TintedCircle(accountColor(account.color.value), on, modifier) { tint ->
        NivyIcon(R.drawable.ic_card, tint = tint)
    }
}

/** [category]'s icon in a circle of its color, as [AccountIcon] is. */
@Composable
fun CategoryIcon(
    category: Category,
    modifier: Modifier = Modifier,
    on: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    TintedCircle(categoryColor(category.color.value), on, modifier) { tint ->
        ItemIconSDefaultIcon(category.icon?.id, R.drawable.ic_custom_category_s, tint = tint)
    }
}

@Composable
private fun TintedCircle(
    color: Color,
    on: Color,
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit,
) {
    val tinted = color.tinted(on)
    Box(
        modifier = modifier
            .size(32.dp)
            .background(tinted.fill, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        icon(tinted.content)
    }
}
