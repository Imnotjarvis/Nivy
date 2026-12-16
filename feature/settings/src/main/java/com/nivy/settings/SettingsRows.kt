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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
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
 * at the end in the text's color, whole: a name too long for the rest of the row wraps.
 */
@Composable
internal fun SettingRow(
    @DrawableRes icon: Int,
    iconSize: Dp,
    name: String,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    onClick: () -> Unit,
) {
    SettingRowLayout(
        icon = icon,
        iconSize = iconSize,
        name = name,
        description = description,
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick),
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
 * way, and TalkBack reads the row as the switch.
 */
@Composable
internal fun SettingSwitchRow(
    @DrawableRes icon: Int,
    iconSize: Dp,
    name: String,
    on: Boolean,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    description: String? = null,
    onChange: (Boolean) -> Unit,
) {
    SettingRowLayout(
        icon = icon,
        iconSize = iconSize,
        name = name,
        description = description,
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
 * name and, 4 dp under it, what it does in grey, then [end]. 56 dp tall at least; with more lines,
 * as tall as they need.
 */
@Composable
private fun SettingRowLayout(
    @DrawableRes icon: Int,
    iconSize: Dp,
    name: String,
    description: String?,
    modifier: Modifier = Modifier,
    end: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = RowMinHeight)
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowIcon(icon = icon, size = iconSize, tint = MaterialTheme.colorScheme.onSurface)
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
                    style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
                )
            }
        }
        end()
    }
}

/**
 * A settings row's icon, in a slot as wide in every row so their text lines up, drawn [size] big.
 * Each icon takes its own size, so they all look as big: their drawings fill their boxes
 * differently, and at its size each one's outline covers about as much as the others', as
 * Material's icon keylines balance a circle, a square and a long shape. Bigger than its slot, an
 * icon spills into the room around it.
 */
@Composable
internal fun SettingsRowIcon(@DrawableRes icon: Int, size: Dp, tint: Color) {
    Icon(
        modifier = Modifier.size(IconSlot).requiredSize(size),
        painter = painterResource(icon),
        contentDescription = null,
        tint = tint,
    )
}

private val IconSlot = 48.dp
private val RowMinHeight = 56.dp
