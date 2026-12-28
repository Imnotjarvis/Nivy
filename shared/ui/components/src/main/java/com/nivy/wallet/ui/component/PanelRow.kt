package com.nivy.wallet.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece

/**
 * A row of a [PanelPage]'s panels, a piece of one, laid out as a setting's: a slot for its [lead], an
 * icon or a step's number, then its [name], a [note] 4 dp under it, in grey, or in the text's color
 * where it says what's wrong, and at the end its [value], or a [button] of its own.
 */
@Composable
fun PanelRow(
    name: String,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    note: String? = null,
    noteColor: Color = Gray,
    noteLines: Int = Int.MAX_VALUE,
    value: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    button: (@Composable () -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .readAsOne()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(start = if (lead != null) 4.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { lead() }
            Spacer(Modifier.width(4.dp))
        }
        NameAndValue(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
            name = {
                Column {
                    RowName(name)
                    if (note != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = note,
                            maxLines = noteLines,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = noteColor,
                                fontWeight = FontWeight.Normal,
                            ),
                        )
                    }
                }
            },
            value = {
                when {
                    value != null -> RowValue(value, valueColor)
                    button != null -> button()
                }
            },
        )
    }
}

/**
 * A row's [name] at its start, and its [value], if it has one, at the end, beside its middle. A long
 * value, as a column's name can be, wraps at half the row, unless it's to stay a [wholeValue]; where a
 * word at the start has no room beside it, as in large text on a narrow phone, it goes under, still at
 * the end. So neither is cut.
 */
@Composable
fun NameAndValue(
    name: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    wholeValue: Boolean = false,
) {
    Layout(contents = listOf(name, value), modifier = modifier) { (names, values), constraints ->
        val width = constraints.maxWidth
        val gap = 16.dp.roundToPx()
        val start = names.single()
        val end = values.singleOrNull()
        val most = if (wholeValue) width - gap else (width - gap) / 2
        val endWidth = end?.let { minOf(it.maxIntrinsicWidth(Constraints.Infinity), most) } ?: 0
        val startWidth = if (end == null) width else width - gap - endWidth
        val beside = start.minIntrinsicWidth(Constraints.Infinity) <= startWidth

        val first = start.measure(Constraints(maxWidth = if (beside) startWidth else width))
        val second = end?.measure(Constraints(maxWidth = if (beside) endWidth else width))
        val under = first.height + 4.dp.roundToPx()
        val height = when {
            second == null -> first.height
            beside -> maxOf(first.height, second.height)
            else -> under + second.height
        }
        layout(width, height) {
            first.placeRelative(0, if (beside) (height - first.height) / 2 else 0)
            second?.placeRelative(width - second.width, if (beside) (height - second.height) / 2 else under)
        }
    }
}

/** Makes TalkBack read what's in it together, as a count with what it counts. */
fun Modifier.readAsOne(): Modifier = semantics(mergeDescendants = true) {}

/** What a row is called, or why something stayed out. */
@Composable
fun RowName(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
fun RowValue(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.numberBodyLarge.copy(color = color, fontWeight = FontWeight.Bold),
    )
}

/** Small grey text: what a section holds, a row's number, what a row that stayed out holds. */
@Composable
fun GreyText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(
        modifier = modifier,
        text = text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
}
