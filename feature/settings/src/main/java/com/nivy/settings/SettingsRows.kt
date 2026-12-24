package com.nivy.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivySwitch
import com.nivy.wallet.ui.theme.components.SectionTitle

/**
 * A section's title, on the page above its panel, as a day's date is over its rows: 24 dp under the
 * panel before, or the page's title, at the page text's edge, its panel 12 dp under it.
 */
@Composable
internal fun SettingsSectionTitle(text: String) {
    Spacer(Modifier.height(24.dp))
    SectionTitle(text = text, modifier = Modifier.padding(horizontal = 24.dp))
    Spacer(Modifier.height(12.dp))
}

/**
 * A setting that opens something: a dialog to choose it, or a page. Its [value], if it shows one,
 * at the end in the text's color, whole: a name too long for the rest of the row wraps. Without an
 * [onClick] it's only something to know: a tap does nothing, and TalkBack reads it as one text.
 */
@Composable
internal fun SettingRow(
    @DrawableRes icon: Int,
    name: String,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
) {
    SettingRowLayout(
        icon = icon,
        name = name,
        description = description,
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier.semantics(mergeDescendants = true) {}
                }
            ),
    ) {
        if (value != null) {
            Spacer(Modifier.width(16.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        }
    }
}

/**
 * A setting that's on or off, its switch at the end: a tap anywhere on the row turns it the other
 * way, and TalkBack reads the row as the switch. When what it turns on has [failed], its
 * [description] says so, in the text's color.
 */
@Composable
internal fun SettingSwitchRow(
    @DrawableRes icon: Int,
    name: String,
    on: Boolean,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    description: String? = null,
    failed: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    SettingRowLayout(
        icon = icon,
        name = name,
        description = description,
        descriptionColor = if (failed) MaterialTheme.colorScheme.onSurface else Gray,
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange),
    ) {
        Spacer(Modifier.width(16.dp))
        NivySwitch(enabled = on, onEnabledChange = null)
    }
}

/**
 * A row of a settings panel, a piece of it ([PanelPiece]): its icon, in the text's color, then its
 * name and, 4 dp under it, what it does, in grey unless [descriptionColor] is another, then [end].
 * 56 dp tall at least; with more lines, as tall as they need.
 */
@Composable
private fun SettingRowLayout(
    @DrawableRes icon: Int,
    name: String,
    description: String?,
    modifier: Modifier = Modifier,
    descriptionColor: Color = Gray,
    end: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = RowMinHeight)
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // In a slot as wide in every row, so their text lines up.
        NivyIcon(icon = icon, modifier = Modifier.size(IconSlot), size = IconSize.Large)
        Spacer(Modifier.width(4.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 16.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            if (description != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = descriptionColor,
                        fontWeight = FontWeight.Normal,
                    ),
                )
            }
        }
        end()
    }
}

private val IconSlot = 48.dp
private val RowMinHeight = 56.dp
