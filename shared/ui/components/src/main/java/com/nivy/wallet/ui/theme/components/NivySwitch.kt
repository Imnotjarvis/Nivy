package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint

// A Material3 switch in Nivy's colors: the accent when on, as everything chosen is, a gray outline
// when off. Without onEnabledChange it only shows the state, for a row that toggles it as a whole;
// with it, its tap is 48 dp tall though the switch is 32, as the row around it can have its own.
@Composable
fun NivySwitch(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onEnabledChange: ((checked: Boolean) -> Unit)?
) {
    val touches = remember { MutableInteractionSource() }
    Switch(
        modifier = if (onEnabledChange == null) {
            modifier
        } else {
            modifier
                .toggleable(enabled, touches, indication = null, role = Role.Switch, onValueChange = onEnabledChange)
                .heightIn(min = 48.dp)
        },
        checked = enabled,
        onCheckedChange = null,
        interactionSource = touches,
        colors = SwitchDefaults.colors(
            // Readable on the track, also where minimal colors turn it into the text color.
            checkedThumbColor = readableTint(Nivy, White),
            checkedTrackColor = Nivy,
            checkedBorderColor = Nivy,
            uncheckedThumbColor = Gray,
            uncheckedTrackColor = MaterialTheme.colorScheme.surface,
            uncheckedBorderColor = Gray,
        )
    )
}
