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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.ui.R
import androidx.compose.material3.MaterialTheme

/**
 * A chip to choose, an account or a category say, with its [text] and the [icon] picked for it, or
 * its [defaultIcon]. In a row that scrolls, the row puts 12 dp after each one; in a dialog, they go
 * in a [ListItemFlowRow].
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
    ListItemChip(text = text, selected = selected, onClick = onClick, modifier = modifier) { tint ->
        ItemIconSDefaultIcon(iconName = icon, defaultIcon = defaultIcon, tint = tint)
    }
}

/** A [ListItem] whose [icon] is one of the app's own, as an income's or an expense's. */
@Composable
fun ListItem(
    @DrawableRes icon: Int,
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: (selected: Boolean) -> Unit
) {
    ListItemChip(text = text, selected = selected, onClick = onClick, modifier = modifier) { tint ->
        NivyIcon(icon = icon, tint = tint)
    }
}

@Composable
private fun ListItemChip(
    text: String,
    selected: Boolean,
    onClick: (selected: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (tint: Color) -> Unit,
) {
    // Picked, it's filled with the accent and has a tick before its icon; the tick, the icon and the
    // name are readable on it, as on a button. The others are outlined.
    val textColor = if (selected) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier
            .clip(PillShape)
            .then(if (selected) Modifier.background(Nivy, PillShape) else Modifier.border(SoftOutline, PillShape))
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

        icon(textColor)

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
