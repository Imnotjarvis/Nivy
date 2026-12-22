package com.nivy.wallet.ui.edit.core

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.wallet.ui.theme.components.NivyIcon

/**
 * One of the editors' chips, 40 dp tall: filled with [fill], something set, or outlined, an offer;
 * [onPanel], where the outline wouldn't show, an offer is filled with the page's color instead.
 * Its [content] is one part, or two with [ChipLine] between them, each a tap of its own.
 */
@Composable
fun ChipFrame(
    filled: Boolean,
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surfaceVariant,
    onPanel: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val pill = modifier
        .height(ChipHeight)
        .clip(PillShape)
    Row(
        modifier = when {
            filled -> pill.background(fill, PillShape)
            onPanel -> pill.background(MaterialTheme.colorScheme.surface, PillShape)
            else -> pill.border(SoftOutline, PillShape)
        },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A part of a chip, the whole of it the tap [modifier] carries: its icon, its text, and [end] after
 * it. The text gives way first, ending in an ellipsis, when the chip would be wider than the row.
 */
@Composable
fun RowScope.ChipPart(
    text: String,
    @DrawableRes icon: Int?,
    style: ChipStyle,
    modifier: Modifier = Modifier,
    end: Dp = 16.dp,
    iconInset: Dp = 0.dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = modifier
            .weight(1f, fill = false)
            .fillMaxHeight()
            .padding(start = 12.dp, end = end),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            ChipIcon(icon = icon, color = color, inset = iconInset)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = style.weight),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A chip's icon, in a 24 dp box: one drawn larger than the others sits [inset] in it, as big to the
 * eye ([ChipIconInset]). It's drawn in a layer of its own, so its tinted edges come out the same
 * wherever the chip lies, as it slides with a chip coming or going above it.
 */
@Composable
fun ChipIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    inset: Dp = 0.dp,
    contentDescription: String? = null,
) {
    Box(modifier.size(24.dp), contentAlignment = Alignment.Center) {
        NivyIcon(
            modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .size(24.dp - inset * 2),
            icon = icon,
            tint = color,
            contentDescription = contentDescription,
        )
    }
}

/** The thin line between a chip's two parts. */
@Composable
fun ChipLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(1.dp)
            .height(20.dp)
            .background(Gray)
    )
}

/**
 * A chip of one part, a tap of its own: filled once [set], outlined while it's an offer, or [onPanel]
 * in the page's color.
 */
@Composable
fun EditorChip(
    text: String,
    @DrawableRes icon: Int,
    set: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconInset: Dp = 0.dp,
    onPanel: Boolean = false,
) {
    ChipFrame(filled = set, modifier = modifier, onPanel = onPanel) {
        ChipPart(
            modifier = Modifier.clickable(onClick = onClick),
            text = text,
            icon = icon,
            style = if (set) ChipStyle.Set else ChipStyle.Offer,
            iconInset = iconInset,
        )
    }
}

/**
 * A switch as a chip: off, outlined, [offText] offers it; on, filled, [onText] says it's so. The
 * whole chip toggles it; [switchModifier] goes with the switch, as a test tag does.
 */
@Composable
fun SwitchChip(
    on: Boolean,
    offText: String,
    onText: String,
    @DrawableRes icon: Int,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    switchModifier: Modifier = Modifier,
    iconInset: Dp = 0.dp,
) {
    ChipFrame(filled = on, modifier = modifier) {
        ChipPart(
            modifier = Modifier
                .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
                .then(switchModifier),
            text = if (on) onText else offText,
            icon = icon,
            style = if (on) ChipStyle.Set else ChipStyle.Offer,
            iconInset = iconInset,
        )
    }
}

/** How a chip's text is set: an offer's lighter than what's set, dates and amounts in the numbers' weight. */
enum class ChipStyle(val weight: FontWeight) {
    Offer(FontWeight.Medium),
    Set(FontWeight.Bold),
    Numbers(FontWeight.SemiBold),
}

/** How far in its box an icon drawn larger than the others sits, as the card's and the statistics' are. */
val ChipIconInset = 3.dp

private val ChipHeight = 40.dp
