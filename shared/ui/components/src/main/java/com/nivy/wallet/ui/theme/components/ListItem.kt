package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import androidx.compose.material3.MaterialTheme

/**
 * A chip to choose, with its icon and [text]. In a row that scrolls, the row puts 12 dp after each
 * one; in a dialog, they go in a [ListItemFlowRow].
 */
@Composable
fun ListItem(
    icon: String?,
    @DrawableRes defaultIcon: Int,
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: (selected: Boolean) -> Unit
) {
    // Picked, it's filled with the accent and has a tick before its icon; the tick, the icon and the
    // name are readable on it, as on a button. The others are outlined in the grey of the editors'
    // offers.
    val textColor = if (selected) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface

    val rFull = PillShape

    Row(
        modifier = modifier
            .clip(PillShape)
            .then(if (selected) Modifier.background(Nivy, rFull) else Modifier.border(1.dp, Gray, rFull))
            .clickable(
                onClick = {
                    onClick(selected)
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(if (selected) 4.dp else 12.dp))

        if (selected) {
            NivyIcon(icon = R.drawable.ic_check, tint = textColor)
        }

        ItemIconSDefaultIcon(
            iconName = icon,
            defaultIcon = defaultIcon,
            tint = textColor
        )

        Spacer(Modifier.width(4.dp))

        Text(
            modifier = Modifier.padding(vertical = 12.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

/**
 * [ListItem]s to choose from in a dialog, across it, 24 dp from its sides: they wrap onto as many
 * lines as they need, 12 dp apart, rather than scroll, so the chosen ones are always in sight.
 */
@Composable
fun ListItemFlowRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
