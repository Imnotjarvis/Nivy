package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.MaterialTheme
import kotlin.math.ceil

@Composable
fun NivyOutlinedButton(
    text: String,
    @DrawableRes iconStart: Int?,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
    minWidth: Dp = Dp.Unspecified,
    minHeight: Dp = Dp.Unspecified,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    padding: Dp = 12.dp,
    // A × at the end, read as [clearLabel], when there's something to clear.
    onClear: (() -> Unit)? = null,
    clearLabel: String? = null,
    onClick: () -> Unit,
) {
    val pure = MaterialTheme.colorScheme.surface
    // Not PillShape, a circle where it's as tall as it's wide: that would cut words on more than one line.
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .clip(shape)
            .defaultMinSize(minWidth, minHeight)
            .outline(2.dp, borderColor, shape)
            .thenIf(solidBackground) {
                background(pure, shape)
            }
            .clickable(
                onClick = onClick,
            )
            // As tall as its text makes it, for the × to fill.
            .thenIf(onClear != null) { height(IntrinsicSize.Min) }
            // Words end further from the edge than an icon does.
            .roomToSpare(end = if (iconStart != null && onClear == null) 6.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconStart != null) {
            Spacer(Modifier.width(12.dp))

            NivyIcon(
                icon = iconStart,
                tint = iconTint,
            )
            Spacer(Modifier.width(4.dp))
        } else {
            Spacer(Modifier.width(28.dp))
        }

        ButtonText(
            modifier = Modifier
                // The × first: it keeps its room beside a text on more than one line.
                .thenIf(onClear != null) { weight(1f, fill = false) }
                // The room at the end is the text's own, so one on more than one line keeps it too.
                .padding(
                    top = padding,
                    end = when {
                        onClear != null -> 4.dp
                        iconStart != null -> 18.dp
                        else -> 28.dp
                    },
                    bottom = padding,
                ),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.Bold
            ),
        )

        if (onClear != null) {
            ClearIcon(onClear = onClear, label = clearLabel, modifier = Modifier.fillMaxHeight(), tint = iconTint)
        }
    }
}

/**
 * A button's words. On more than one line, the lines are about as long as each other, and the words only as
 * wide as the longest, rather than take all the room there is, away from what's beside them.
 */
@Composable
internal fun ButtonText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val balanced = style.copy(lineBreak = LineBreak.Heading)
    val measurer = rememberTextMeasurer()
    Text(
        modifier = modifier.layout { measurable, constraints ->
            val lines = measurer.measure(text, balanced, constraints = Constraints(maxWidth = constraints.maxWidth))
            val widest = (0 until lines.lineCount).maxOf { lines.getLineRight(it) - lines.getLineLeft(it) }
            val words = measurable.measure(Constraints(maxWidth = minOf(ceil(widest).toInt(), constraints.maxWidth)))
            layout(words.width, words.height) { words.place(0, 0) }
        },
        text = text,
        style = balanced,
    )
}

/**
 * Room before and after what's in a button, as far as there's any to spare: it's never taken from words
 * that go on onto another line. In a button wider than that, as one across a page, what's in it is in the
 * middle.
 */
internal fun Modifier.roomToSpare(start: Dp = 0.dp, end: Dp = 0.dp): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minWidth = 0))
    val withRoom = content.width + start.roundToPx() + end.roundToPx()
    val width = constraints.constrainWidth(withRoom)
    val spare = width - content.width
    layout(width, content.height) {
        content.placeRelative(x = if (width > withRoom) spare / 2 else minOf(start.roundToPx(), spare), y = 0)
    }
}

/**
 * A ×, a tap of its own in a button whose other taps are the button's: wide, and as tall as [modifier]
 * makes it, its icon as big as ever.
 */
@Composable
fun ClearIcon(
    onClear: () -> Unit,
    label: String?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    NivyIcon(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClear)
            .padding(horizontal = 12.dp),
        icon = R.drawable.ic_dismiss,
        tint = tint,
        contentDescription = label,
    )
}

@Composable
fun NivyOutlinedButtonFillMaxWidth(
    text: String,
    @DrawableRes iconStart: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PillShape)
            .outline(2.dp, MaterialTheme.colorScheme.surfaceVariant, PillShape)
            .clickable(
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))

        NivyIcon(
            icon = iconStart,
            tint = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(Modifier.weight(1f))

        Text(
            modifier = Modifier.padding(vertical = 16.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            ),
        )

        Spacer(Modifier.weight(1f))

        Spacer(Modifier.width(12.dp))

        NivyIcon(
            icon = iconStart,
            tint = Color.Transparent,
        )
    }
}
