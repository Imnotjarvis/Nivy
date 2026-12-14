package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BottomBarStylePreview
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

/**
 * The bottom bar's styles, each with Home's bar drawn in it: pill-shaped, its tabs in a tray beside
 * the + button, classic, from edge to edge under a line, or an island, one floating block holding
 * the tabs and the +. Choosing one closes it.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseBottomBarStyleModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onChoose: (BottomBarStyle) -> Unit,
) {
    NivyModal(id = ModalId, visible = visible, dismiss = dismiss, primaryAction = { }) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.bottom_bar))
        Spacer(Modifier.height(12.dp))

        BottomBarStyle.entries.forEach { style ->
            StyleOption(style, selected = AppBottomBar.style == style) {
                onChoose(style)
                dismiss()
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The style's name, as the settings show it. */
@Composable
@ReadOnlyComposable
internal fun BottomBarStyle.label(): String = stringResource(
    when (this) {
        BottomBarStyle.PILL -> R.string.bottom_bar_pill
        BottomBarStyle.CLASSIC -> R.string.bottom_bar_classic
        BottomBarStyle.ISLAND -> R.string.bottom_bar_island
    }
)

// Under its name, the bar on its own colors, as wide as the option: the bottom of a screen. The
// chosen one has its name's band filled with the accent, the tick and the name readable on it, and
// the bar under it in the accent's outline; the others are outlined in grey. Every option keeps the
// tick's room, as the settings' choices do, so the names line up.
@Composable
private fun StyleOption(style: BottomBarStyle, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val content = if (selected) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface
    val frame = if (selected) {
        Modifier.background(Nivy).border(SelectedOutline, Nivy, shape)
    } else {
        Modifier.border(1.dp, Gray, shape)
    }
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .then(frame)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("bottom_bar_${style.name}"),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                if (selected) NivyIcon(icon = R.drawable.ic_check, tint = content)
            }
            Text(
                modifier = Modifier.padding(vertical = 12.dp),
                text = style.label(),
                style = MaterialTheme.typography.bodyLarge.copy(color = content, fontWeight = FontWeight.Bold),
            )
        }
        BottomBarStylePreview(style)
    }
}

private val SelectedOutline = 2.dp
private val ModalId = UUID.randomUUID()
