package com.nivy.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BottomBarStylePreview
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

@Composable
internal fun BoxScope.ChooseBottomBarStyleModal(
    visible: Boolean,
    selected: BottomBarStyle,
    dismiss: () -> Unit,
    onSelect: (BottomBarStyle) -> Unit,
) {
    NivyModal(
        id = ModalId,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {},
        includeActionsRowPadding = false,
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.bottom_bar))
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BottomBarStyle.entries.forEach { style ->
                BottomBarStyleOption(style = style, selected = style == selected) {
                    onSelect(style)
                    dismiss()
                }
            }
        }
        // The close button's row is fixed. Keep it clear from the sheet's first frame.
        Spacer(Modifier.height(CloseRowHeight + uncoveredNavigationBar()))
    }
}

@Composable
private fun BottomBarStyleOption(style: BottomBarStyle, selected: Boolean, onSelect: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val colors = MaterialTheme.colorScheme
    val outline = if (selected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.4f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, outline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(style.label),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurface,
            )
        }
        BottomBarStylePreview(style, Modifier.clearAndSetSemantics {})
    }
}

@get:StringRes
internal val BottomBarStyle.label: Int
    get() = when (this) {
        BottomBarStyle.PILL -> R.string.bottom_bar_pill
        BottomBarStyle.CLASSIC -> R.string.bottom_bar_classic
    }

private val ModalId = UUID.randomUUID()
private val CloseRowHeight = 80.dp
