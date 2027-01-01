package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon

/**
 * A row of a list in a panel: a [dot] of color, or a tick in its place as far as the row is [ticked],
 * whole on a chosen one, or a short [lead], a [title], in [titleColor], over a [note], a [value], and a
 * [trailing] share or change. Nothing is cut: the title and the note go on onto more lines, and where
 * one of the title's words has no room beside the value, the value goes under it, on as many lines as
 * it needs. A row with any of these lines up at its top, and one [topAligned] always does. A row that
 * opens what's behind its amount, [onOpen], has the amount underlined and answers all across it: it's
 * [tall], 48 dp at least, and so is one with nothing to open among those that do; they go in [TallRows].
 */
@Composable
fun InfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    topAligned: Boolean = false,
    lead: String? = null,
    dot: Color? = null,
    ticked: Float = 0f,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: String? = null,
    trailingColor: Color = Gray,
    onOpen: (() -> Unit)? = null,
    tall: Boolean = onOpen != null,
) {
    // Whether the note, or the title, took a second line, or the value went under them: set as it's
    // laid out, and read only as the row places what it holds, after it, so that the row lines up at
    // its top on the very frame the text wraps in.
    val wraps = remember { mutableStateOf(false) }
    val titleWraps = remember { mutableStateOf(false) }
    val valueUnder = remember { mutableStateOf(false) }
    val hasNote = note != null
    val fromTop = remember(topAligned, hasNote) {
        {
            topAligned || (hasNote && wraps.value) || titleWraps.value || valueUnder.value
        }
    }
    val alignment = remember(fromTop) {
        Alignment.Vertical { size, space ->
            (if (fromTop()) Alignment.Top else Alignment.CenterVertically).align(size, space)
        }
    }
    Row(
        modifier = modifier
            .then(if (tall) Modifier.tallRow(MaterialTheme.shapes.large, onOpen) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = alignment,
    ) {
        if (dot != null || ticked > 0f) {
            DotOrTick(
                dot = dot,
                ticked = ticked,
                tick = titleColor,
                // Beside the title's line, at any text size, when the row lines up at its top.
                modifier = Modifier.offset { IntOffset(0, if (fromTop()) 6.sp.roundToPx() else 0) },
            )
            Spacer(Modifier.width(8.dp))
        }
        if (lead != null) {
            Text(
                // Short ones line the titles up; a longer one, as a date with its year, is whole.
                modifier = Modifier
                    .widthIn(min = 56.dp)
                    .padding(end = 8.dp),
                text = lead,
                maxLines = 1,
                // In a line as tall as the title's, so level with it when the row lines up at its top.
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Gray,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                ),
            )
        }
        TitleAndValue(
            modifier = Modifier.weight(1f),
            alignment = alignment,
            onUnder = { valueUnder.value = it },
            title = {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = titleColor,
                            fontWeight = FontWeight.Bold,
                        ),
                        onTextLayout = { titleWraps.value = it.lineCount > 1 },
                    )
                    if (note != null) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall.copy(color = Gray),
                            onTextLayout = { wraps.value = it.lineCount > 1 },
                        )
                    }
                }
            },
            value = {
                Text(
                    text = value,
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = valueColor,
                        textDecoration = if (onOpen != null) TextDecoration.Underline else null,
                    ),
                )
            },
            trailing = {
                if (trailing != null) {
                    Text(
                        // Short ones line the amounts up; a longer one keeps off the amount before it.
                        modifier = Modifier
                            .widthIn(min = 60.dp)
                            .padding(start = 8.dp),
                        text = trailing,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = trailingColor,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            },
        )
    }
}

// A row's mark: its [dot], giving way to a [tick] of that color as far as the row is [ticked].
@Composable
private fun DotOrTick(dot: Color?, ticked: Float, tick: Color, modifier: Modifier = Modifier) {
    val fill = dot?.let { it.copy(alpha = it.alpha * (1f - ticked)) } ?: Color.Transparent
    Box(
        modifier = modifier
            .size(10.dp)
            .background(fill, MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
        // Where the dot would be, about as wide.
        if (ticked > 0f) {
            NivyIcon(
                icon = R.drawable.ic_check,
                modifier = Modifier.graphicsLayer { alpha = ticked },
                size = IconSize.Small,
                tint = tick,
            )
        }
    }
}

/**
 * A row's [title] with its [value] and its [trailing], if it has one, at the end, each where
 * [alignment] puts it. Where one of the title's words has no room beside them, as in large text on a
 * narrow phone, they go under it, still at the end, one under the other where the two don't fit a
 * line: none of them is cut. [onUnder] hears if they did.
 */
@Composable
private fun TitleAndValue(
    alignment: Alignment.Vertical,
    onUnder: (Boolean) -> Unit,
    title: @Composable () -> Unit,
    value: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(title, value, trailing), modifier = modifier) { (titles, values, trailings), constraints ->
        val width = constraints.maxWidth
        val start = titles.single()
        val amount = values.single().measure(Constraints(maxWidth = width))
        val share = trailings.singleOrNull()?.measure(Constraints(maxWidth = width))
        val shareWidth = share?.width ?: 0
        val beside = (width - 8.dp.roundToPx() - amount.width).coerceAtLeast(0) - shareWidth
        val under = start.minIntrinsicWidth(Constraints.Infinity) > beside
        onUnder(under)
        if (under) {
            val text = start.measure(Constraints(maxWidth = width))
            val top = text.height + 4.dp.roundToPx()
            val oneLine = amount.width + shareWidth <= width
            val shareTop = if (oneLine) top else top + amount.height
            layout(width, maxOf(top + amount.height, shareTop + (share?.height ?: 0))) {
                text.placeRelative(0, 0)
                amount.placeRelative(width - amount.width - if (oneLine) shareWidth else 0, top)
                share?.placeRelative(width - shareWidth, shareTop)
            }
        } else {
            val text = start.measure(Constraints(maxWidth = beside))
            val height = maxOf(text.height, amount.height, share?.height ?: 0)
            layout(width, height) {
                text.placeRelative(0, alignment.align(text.height, height))
                amount.placeRelative(width - shareWidth - amount.width, alignment.align(amount.height, height))
                share?.placeRelative(width - shareWidth, alignment.align(share.height, height))
            }
        }
    }
}

// As tall as a finger needs, and 16 dp from its text to the next one's; with an [onOpen], it answers
// all across, a tap filling the [shape].
private fun Modifier.tallRow(shape: Shape, onOpen: (() -> Unit)?): Modifier = fillMaxWidth()
    .then(
        if (onOpen == null) {
            Modifier
        } else {
            Modifier
                .clip(shape)
                .clickable(role = Role.Button, onClick = onOpen)
        }
    )
    .heightIn(min = 48.dp)
    .padding(vertical = 8.dp)
    .wrapContentHeight()
    .layout { measurable, constraints ->
        val text = measurable.measure(constraints)
        layout(text.width, text.height, mapOf(TextTop to 0, TextBottom to text.height)) { text.place(0, 0) }
    }

// Where the text of tall rows starts and ends: the first's top and the last's foot.
private val TextTop = HorizontalAlignmentLine { one, other -> minOf(one, other) }
private val TextBottom = HorizontalAlignmentLine { one, other -> maxOf(one, other) }

/**
 * [rows] that are tall to answer a tap ([InfoRow]'s `tall`), one under the other. What the first keeps
 * over its text, and the last under its own, still answers a tap there, but adds nothing to the room the
 * panel leaves over and under them, so it's the same as around any other row.
 */
@Composable
fun TallRows(modifier: Modifier = Modifier, rows: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val top = placeable[TextTop].takeIf { it != AlignmentLine.Unspecified } ?: 0
            val bottom = placeable[TextBottom].takeIf { it != AlignmentLine.Unspecified } ?: placeable.height
            layout(placeable.width, bottom - top) { placeable.place(0, -top) }
        },
        content = rows,
    )
}

/** [items], each as [row] draws it, one under the other. */
@Composable
fun <T> InfoRows(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    Column(modifier) {
        items.forEachIndexed { index, item ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            row(item)
        }
    }
}

/**
 * An amount in a panel's words, bold and in its own [color], that opens the transactions behind it,
 * [onOpen]: underlined, as a link is. Compose stretches its reach to 48 dp, nothing else to tap being
 * that close. Without anything to open, it's the words alone. Its text is 4 dp in from its sides, so
 * that the tap's round corners don't cut the line: 4 dp from a panel's content edge, it lines up with
 * the panel's notes.
 */
@Composable
fun AmountLink(
    text: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(
        modifier = modifier
            .then(
                if (onOpen == null) {
                    Modifier
                } else {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = onOpen)
                }
            )
            .padding(horizontal = 4.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = color,
            fontWeight = FontWeight.Bold,
            textDecoration = if (onOpen != null) TextDecoration.Underline else null,
        ),
    )
}
