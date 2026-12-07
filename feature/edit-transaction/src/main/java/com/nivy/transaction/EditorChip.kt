package com.nivy.transaction

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.wallet.ui.theme.components.NivyIcon

/**
 * One of the editor's chips, 40 dp tall: filled with [fill], something set, or outlined, an offer.
 * Its [content] is one part, or two with [ChipLine] between them, each a tap of its own.
 */
@Composable
internal fun ChipFrame(
    filled: Boolean,
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable RowScope.() -> Unit,
) {
    val pill = modifier
        .height(ChipHeight)
        .clip(PillShape)
    Row(
        modifier = if (filled) pill.background(fill, PillShape) else pill.border(1.dp, Gray, PillShape),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A part of a chip, the whole of it the tap [modifier] carries: its icon, its text, and [end] after
 * it. The text gives way first, ending in an ellipsis, when the chip would be wider than the row.
 */
@Composable
internal fun RowScope.ChipPart(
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
 * eye. It's drawn in a layer of its own, so its tinted edges come out the same wherever the chip
 * lies, as it slides with a chip coming or going above it.
 */
@Composable
internal fun ChipIcon(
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
internal fun ChipLine() {
    Box(
        Modifier
            .width(1.dp)
            .height(20.dp)
            .background(Gray)
    )
}

/** How a chip's text is set: an offer's lighter than what's set, dates and amounts in the numbers' weight. */
internal enum class ChipStyle(val weight: FontWeight) {
    Offer(FontWeight.Medium),
    Set(FontWeight.Bold),
    Numbers(FontWeight.SemiBold),
}

internal val ChipHeight = 40.dp
