package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline

/**
 * A dialog's few short choices, all in sight in a grid of [ChoicePill]s across it, 24 dp from its
 * sides: [inRow] a line, or as many fewer as fill every line, where a choice has no room to be whole
 * in its pill, as with larger text on a narrow phone. The [selected] one, by its place in [labels],
 * is filled, and a tap on one sends its place to [onSelect].
 */
@Composable
fun ChoiceGrid(
    labels: List<String>,
    selected: Int?,
    inRow: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val widest = widestPill(labels)
    BoxWithConstraints(modifier.padding(horizontal = 24.dp)) {
        val fitting = choicesInRow(count = labels.size, most = inRow) { widest <= pillWidth(maxWidth, inRow = it) }
        PillRows(places = labels.indices, inRow = fitting) { place, pill ->
            ChoicePill(
                modifier = pill,
                text = labels[place],
                selected = place == selected,
                onClick = { onSelect(place) },
            )
        }
    }
}

/**
 * One of a grid's choices, as a month is, 48 dp tall: the [selected] one is filled with the accent,
 * its [text] readable on it, with no tick, as a name fills its pill; the others are outlined. One
 * that can't be picked, without [onClick], is its name alone, in grey. A name written short is read
 * as the whole one, [description].
 */
@Composable
fun ChoicePill(
    text: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val frame = when {
        selected -> Modifier.background(Nivy, PillShape)
        onClick != null -> Modifier.border(SoftOutline, PillShape)
        else -> Modifier
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(PillShape)
            .then(frame)
            .selectable(selected = selected, enabled = onClick != null, role = Role.RadioButton) { onClick?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
            text = text,
            maxLines = 1,
            style = pillStyle().copy(
                color = when {
                    // Readable on the accent, also where minimal colors turn it into the text color.
                    selected -> readableTint(Nivy, White)
                    onClick != null -> MaterialTheme.colorScheme.onSurface
                    else -> Gray
                },
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/**
 * How many of a grid's [count] choices go on a line: [most], or as many fewer as each has the room to
 * be whole at, which [fit] tells, and as leave no line with room to spare. At worst, one.
 */
internal fun choicesInRow(count: Int, most: Int, fit: (inRow: Int) -> Boolean): Int =
    (most downTo 1).first { it == 1 || (count % it == 0 && fit(it)) }

/** A grid's [places], [inRow] a line, each drawn by [pill] in as wide a room as the others' and 8 dp apart. */
@Composable
internal fun PillRows(places: Iterable<Int>, inRow: Int, pill: @Composable (place: Int, modifier: Modifier) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(PillGap)) {
        for (row in places.chunked(inRow)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PillGap)) {
                for (place in row) pill(place, Modifier.weight(1f))
            }
        }
    }
}

/** How wide a pill has to be for each of [texts] to be whole in it, with 12 dp on each side of the widest. */
@Composable
internal fun widestPill(texts: List<String>): Dp {
    val style = pillStyle()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) {
        with(density) { texts.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } + NameRoom * 2
    }
}

/** How wide each of [inRow] pills is, with [width] for them all. */
internal fun pillWidth(width: Dp, inRow: Int): Dp = (width - PillGap * (inRow - 1)) / inRow

@Composable
@ReadOnlyComposable
private fun pillStyle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)

private val PillGap = 8.dp

// The least room on each side of a name in its pill.
private val NameRoom = 12.dp
