package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.design.system.colors.Transparent
import com.nivy.wallet.ui.theme.components.CircleButton
import com.nivy.wallet.ui.theme.components.DeleteButton
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.PageHeaderHeight
import com.nivy.wallet.ui.theme.components.PageHeaderTop

/**
 * The top row of an account's, a category's or a loan's page, on its colored header: the arrow that
 * leaves it, where every page's header has it, and Edit and delete at the end.
 */
@Composable
fun ItemStatisticToolbar(
    contrastColor: Color,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    showEditButton: Boolean = true,
    showDeleteButton: Boolean = true,
    onDelete: () -> Unit,
) {
    Row(
        modifier = modifier
            .padding(top = PageHeaderTop)
            .heightIn(min = PageHeaderHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        val nav = navigation()
        CircleButton(
            modifier = Modifier.testTag("toolbar_back"),
            icon = R.drawable.ic_back,
            contentDescription = stringResource(R.string.back),
            borderColor = contrastColor,
            tint = contrastColor,
            backgroundColor = Transparent,
            clickAreaPadding = 8.dp,
        ) {
            nav.back()
        }

        Spacer(Modifier.weight(1f))

        if (showEditButton) {
            NivyOutlinedButton(
                iconStart = R.drawable.ic_edit,
                text = stringResource(R.string.edit),
                borderColor = contrastColor,
                iconTint = contrastColor,
                textColor = contrastColor,
                solidBackground = false
            ) {
                onEdit()
            }
        }

        Spacer(Modifier.width(16.dp))

        if (showDeleteButton) {
            DeleteButton {
                onDelete()
            }
        }

        Spacer(Modifier.width(24.dp))
    }
}
