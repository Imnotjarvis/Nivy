package com.nivy.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.glass.glass
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BottomBarStylePreview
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

// The chosen one on the cards' grey, outlined in the accent, as the Colors dialog marks its
// choice. Under its name, the bar on its own colors, as wide as the option: the bottom of a screen.
@Composable
private fun StyleOption(style: BottomBarStyle, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .glass(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent, rim = shape)
            .border(SelectedOutline, if (selected) Nivy else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("bottom_bar_${style.name}"),
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            text = style.label(),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
        BottomBarStylePreview(style)
    }
}

private val SelectedOutline = 2.dp
private val ModalId = UUID.randomUUID()
