package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.nestedShape
import com.nivy.ui.R
import kotlin.math.ceil
import kotlin.math.floor

// The controls that pick one of a few options, in one place so their selected state looks, and
// reads, the same everywhere.

/**
 * A track of options, one per label, the [selected] one filled with the brand color; [onSelect]
 * gets the index of the one tapped. Picking another slides the fill there as the labels fade to
 * their colors, in 200 ms. The caller gives the room at its sides with [modifier].
 */
@Composable
fun SegmentedTrack(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    // Where each option is in the track, as laid out: the fill goes from one to the other, either
    // way the layout runs.
    val options = remember(labels.size) { List(labels.size) { Rect.Zero }.toMutableStateList() }
    val position by animateFloatAsState(selected.toFloat(), appearTween(), label = "track_fill")
    // The track keeps 8 dp around the options: corners concentric with its own.
    val shape = nestedShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .selectableGroup()
            // Read as it's drawn: the slide doesn't recompose the track.
            .drawBehind {
                val from = floor(position)
                val option = lerp(options[from.toInt()], options[ceil(position).toInt()], position - from)
                // 8 dp inside the option's top and bottom, rounded to pixels as padding rounds it.
                val inset = 8.dp.roundToPx().toFloat()
                val fill = Size(option.width, option.height - 2 * inset)
                translate(option.left, option.top + inset) {
                    drawOutline(shape.createOutline(fill, layoutDirection, this), Nivy)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        labels.forEachIndexed { index, label ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            SegmentedOption(
                label = label,
                selected = index == selected,
                shape = shape,
                modifier = Modifier.onPlaced { options[index] = it.boundsInParent() },
            ) { onSelect(index) }
        }
        Spacer(Modifier.width(8.dp))
    }
}

// One option of SegmentedTrack: its label, tappable within [shape]. The track draws the fill
// behind it.
@Composable
private fun RowScope.SegmentedOption(
    label: String,
    selected: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color by animateColorAsState(
        // Readable on the fill, also where minimal colors turn it into the text color.
        targetValue = if (selected) readableTint(Nivy, White) else Gray,
        animationSpec = appearTween(),
        label = "track_label",
    )
    Text(
        modifier = modifier
            .weight(1f)
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            // Outside the fill, and inside it, around the label.
            .padding(vertical = 8.dp)
            .padding(vertical = 8.dp),
        text = label,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = color,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
    )
}

/**
 * An option in a list to choose from, such as a transaction's type: its icon and name across
 * the width, filled with [selectedFill] and marked "Selected" when it's the one chosen.
 */
@Composable
fun SelectableOptionRow(
    text: String,
    @DrawableRes icon: Int,
    selected: Boolean,
    selectedFill: Color,
    modifier: Modifier = Modifier,
    selectedContent: Color = White,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            // 24 dp from the dialog's edges, as its title and its other controls.
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                color = if (selected) selectedFill else MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(16.dp))

        // Readable on the selected fill, also where minimal colors turn it into the text color.
        val content = readableTint(selectedFill, selectedContent)
        val textColor = if (selected) content else MaterialTheme.colorScheme.onSurface

        NivyIcon(
            icon = icon,
            tint = textColor
        )

        Spacer(Modifier.width(12.dp))

        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge.copy(
                color = textColor,
                fontWeight = FontWeight.Bold
            )
        )

        if (selected) {
            Spacer(Modifier.weight(1f))

            NivyIcon(
                icon = R.drawable.ic_check,
                tint = content
            )

            Text(
                text = stringResource(R.string.selected_text),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = content,
                    fontWeight = FontWeight.SemiBold
                )
            )

            Spacer(Modifier.width(24.dp))
        }
    }
}

/**
 * One of a dialog's choices, in a list across it, 24 dp from its sides: the [chosen] one is filled
 * with the accent and has a tick before its [text], in [style]; the others are outlined. What tells
 * it apart besides its name, as a file's column has its first value, is its [sample], in grey at the
 * row's end: on one line, cut before the name would be.
 */
@Composable
fun ChoiceRow(
    text: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    sample: String? = null,
    onClick: () -> Unit,
) {
    ChoiceFrame(chosen = chosen, onClick = onClick, modifier = modifier) { content ->
        Spacer(Modifier.width(4.dp))
        // Every row keeps the tick's room, the menus' 32 dp, so the texts line up; the rows stay as
        // tall.
        Box(Modifier.size(32.dp)) {
            if (chosen) NivyIcon(icon = R.drawable.ic_check, tint = content)
        }
        Text(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 16.dp),
            text = text,
            style = style.copy(color = content, fontWeight = FontWeight.Bold),
        )
        if (sample != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                modifier = Modifier.widthIn(max = 136.dp),
                text = sample,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (chosen) content else Gray,
                    fontWeight = FontWeight.Normal,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * What each row of a list of choices is drawn on, 8 dp apart: the accent on the [chosen] one, an outline
 * on the others. Its [content] ends 16 dp from its edge, in the color it's given, which reads on either.
 * A choice under another, as an account's card, starts further in, at [start].
 */
@Composable
internal fun ChoiceFrame(
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    start: Dp = 24.dp,
    content: @Composable RowScope.(color: Color) -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .padding(start = start, end = 24.dp, top = 4.dp, bottom = 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .then(if (chosen) Modifier.background(Nivy, shape) else Modifier.border(SoftOutline, shape))
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Readable on the fill, also where minimal colors turn it into the text color.
        content(if (chosen) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface)
    }
}
