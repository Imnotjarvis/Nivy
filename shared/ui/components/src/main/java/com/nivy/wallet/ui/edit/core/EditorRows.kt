package com.nivy.wallet.ui.edit.core

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.wallet.ui.theme.components.NivySwitch

// The rows of an editor's panel, one for each thing it has besides its amount and its text: an icon, a
// name, and at the end what it is. 56 dp tall at least; nothing on them is cut (NameAndEnd).

/**
 * A row that says what one of the editor's things is, its [value]; in grey when it only [offers] to set
 * it, as "Add" does. A [note] in grey under the name says more; it comes and goes as a row does
 * ([EditorFold]). The whole row is the button; without [onClick] it's only read.
 */
@Composable
fun EditorRow(
    name: String,
    value: String,
    modifier: Modifier = Modifier,
    offers: Boolean = false,
    note: String? = null,
    loaded: Boolean = true,
    onClick: (() -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    val taps = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    RowFrame(name = name, icon = icon, modifier = modifier.then(taps), note = note, loaded = loaded) {
        Text(
            text = value,
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = if (offers) Gray else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (offers) FontWeight.Medium else FontWeight.ExtraBold,
            ),
        )
    }
}

/** A row that's [on] or off, its switch at the end: a tap anywhere on it turns it the other way. */
@Composable
fun EditorSwitchRow(
    name: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    RowFrame(
        name = name,
        icon = icon,
        modifier = modifier.toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        wrapsName = true,
    ) {
        NivySwitch(enabled = on, onEnabledChange = null)
    }
}

/** A row whose value is in parts, each a tap of its own, as a day and a time: [chips], each a [PanelChip]. */
@Composable
fun EditorChipsRow(
    name: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    chips: @Composable () -> Unit,
) {
    RowFrame(name = name, icon = icon, modifier = modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chips()
        }
    }
}

/** One of an [EditorChipsRow]'s chips, in the page's color on the panel. */
@Composable
fun PanelChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ChipFrame(filled = false, onPanel = true, modifier = modifier) {
        ChipPart(
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            text = text,
            icon = null,
            style = ChipStyle.Set,
            end = 12.dp,
        )
    }
}

/**
 * A row, or a row's note, that comes and goes with what the editor's item is, null while there's none.
 * Once the item is [loaded] it opens and closes in place, what's under it following; before, as it's
 * read, it's drawn at once, a new one each time it comes or goes. While it closes, it's drawn with the
 * last [value] it had.
 */
@Composable
fun <T : Any> EditorFold(value: T?, loaded: Boolean, content: @Composable (T) -> Unit) {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    val visible = value != null
    key(if (loaded) null else visible) {
        AnimatedVisibility(visible = visible, enter = openInPlace(), exit = closeInPlace()) {
            last.value?.let { content(it) }
        }
    }
}

// What every row is: its icon in a 48 dp slot, 4 dp from the panel's side, then its name and its end.
@Composable
private fun RowFrame(
    name: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    loaded: Boolean = true,
    wrapsName: Boolean = false,
    end: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The name says what it is, so the icon isn't read.
        Box(Modifier.size(48.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(4.dp))
        NameAndEnd(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp),
            name = {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            },
            end = end,
            wrapsName = wrapsName,
        ) {
            EditorFold(value = note, loaded = loaded) { shown ->
                Text(
                    modifier = Modifier.padding(top = 4.dp),
                    text = shown,
                    style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
                )
            }
        }
    }
}
