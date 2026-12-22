package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Category
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.tinted
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.getCustomIconIdS

/** The category chip: the category in a light tint of its color, or an offer to choose one. */
@Composable
fun CategoryChip(category: Category?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (category == null) {
        EditorChip(
            modifier = modifier,
            text = stringResource(R.string.add_category),
            icon = R.drawable.ic_plus,
            set = false,
            onClick = onClick,
        )
        return
    }
    // A light tint of the category's color, its name and icon in a deeper shade of it.
    val tint = categoryColor(category.color.value).tinted(MaterialTheme.colorScheme.surface)
    ChipFrame(filled = true, fill = tint.fill, modifier = modifier) {
        ChipPart(
            modifier = Modifier.clickable(onClick = onClick),
            text = category.name.value,
            icon = getCustomIconIdS(iconName = category.icon?.id, defaultIcon = R.drawable.ic_custom_category_s),
            style = ChipStyle.Set,
            pickedIcon = true,
            color = tint.content,
        )
    }
}
