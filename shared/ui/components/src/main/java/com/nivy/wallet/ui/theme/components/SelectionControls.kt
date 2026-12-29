package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

// The controls that pick one of a few options, in one place so their selected state looks, and
// reads, the same everywhere.

/**
 * A track of options, one per label, the [selected] one filled with the brand color; [onSelect]
 * gets the index of the one tapped. Another picked, the fill glides there in about 250 ms, and each
 * label takes the color that reads on the fill where the fill is, and only there. One picked on the way
 * turns it without a stop. A press on an option shows where its fill would be; all of the option takes
 * the tap. The caller gives the room at its sides with [modifier]. The track is [track]: the panels'
 * color, or on a panel the page's. The options are side by side, or one under the other where a word of
 * a label wouldn't fit beside the others with 8 dp on each side of it. The one that [opens] something, by its
 * index, is a button: tapped again once it's selected, it opens it again.
 */
@Composable
fun SegmentedTrack(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    opens: Int? = null,
    onSelect: (Int) -> Unit,
) {
    // Where each option is in the track, as laid out: the fill goes from one to the other, either
    // way the layout runs.
    val options = remember(labels.size) { List(labels.size) { Rect.Zero }.toMutableStateList() }
    val position = animateFloatAsState(selected.toFloat(), Glide, visibilityThreshold = Settled, label = "track_fill")
    val gliding by remember(selected) { derivedStateOf { position.value != selected.toFloat() } }
    // The track keeps 8 dp around the fill: corners concentric with its own.
    val shape = nestedShape(FillInset)
    // Readable on the fill, also where minimal colors turn it into the text color.
    val onFill = readableTint(Nivy, White)

    fun DrawScope.drawFill(color: Color, blendMode: BlendMode = BlendMode.SrcOver) {
        // A spring turned on its way can pass the last option by a hair.
        val at = position.value.coerceIn(0f, options.lastIndex.toFloat())
        val from = floor(at)
        val option = lerp(options[from.toInt()], options[ceil(at).toInt()], at - from)
        // 8 dp inside the option's top and bottom, rounded to pixels as padding rounds it.
        val inset = FillInset.roundToPx().toFloat()
        val fill = Size(option.width, option.height - 2 * inset)
        translate(option.left, option.top + inset) {
            drawOutline(shape.createOutline(fill, layoutDirection, this), color, blendMode = blendMode)
        }
    }
    val drawn = modifier
        .fillMaxWidth()
        .background(track, MaterialTheme.shapes.extraLarge)
        .selectableGroup()
        // Read as it's drawn: the glide doesn't recompose the track.
        .drawBehind { drawFill(Nivy) }
        // The labels on their own, to be colored again where the fill passes under them.
        .graphicsLayer {
            compositingStrategy = if (gliding) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            if (gliding) drawFill(onFill, BlendMode.SrcAtop)
        }
    SegmentedOptions(drawn) {
        labels.forEachIndexed { index, label ->
            SegmentedOption(
                label = label,
                selected = index == selected,
                // Of a selected radio button, TalkBack doesn't say that it takes a tap.
                role = if (index == opens) Role.Button else Role.RadioButton,
                color = if (index == selected && !gliding) onFill else Gray,
                shape = shape,
                modifier = Modifier.onPlaced { options[index] = it.boundsInParent() },
            ) { onSelect(index) }
        }
    }
}

// A track's [options], as wide as each other, 8 dp apart and from its ends: side by side, all as tall as the
// tallest, or one under the other where the widest word of one doesn't fit so.
@Composable
private fun SegmentedOptions(modifier: Modifier = Modifier, options: @Composable () -> Unit) {
    Layout(options, modifier) { measurables, constraints ->
        val gap = OptionGap.roundToPx()
        val beside = evenShares(constraints.maxWidth - gap * (measurables.size + 1), measurables.size)
        val stacked = measurables.zip(beside).any { (option, width) ->
            option.minIntrinsicWidth(Constraints.Infinity) > width
        }
        val placeables = if (stacked) {
            measurables.map { it.measure(Constraints.fixedWidth(constraints.maxWidth - 2 * gap)) }
        } else {
            val height = measurables.zip(beside).maxOf { (option, width) -> option.maxIntrinsicHeight(width) }
            measurables.zip(beside).map { (option, width) -> option.measure(Constraints.fixed(width, height)) }
        }
        val height = if (stacked) placeables.sumOf { it.height } else placeables.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            placeables.fold(IntOffset(gap, 0)) { at, option ->
                option.placeRelative(at)
                if (stacked) at + IntOffset(0, option.height) else at + IntOffset(option.width + gap, 0)
            }
        }
    }
}

// [room] in as many [shares], the pixels that don't divide on the first ones, as a row's weights have it.
private fun evenShares(room: Int, shares: Int): List<Int> {
    val share = (room.toFloat() / shares).roundToInt()
    val left = room - share * shares
    return List(shares) { share + if (it < abs(left)) left.sign else 0 }
}

// One option of SegmentedTrack: its label in [color]. All of it takes a tap, and shows it only where the
// fill, of this [shape], would be. The track draws the fill behind it, and, as it glides, the label's part
// on it.
@Composable
private fun SegmentedOption(
    label: String,
    selected: Boolean,
    role: Role,
    color: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val touches = rememberInteractionSource()
    Box(modifier) {
        // The press: behind the label, so its corners don't cut a wide one, and drawn on the whole option,
        // so it starts under the finger.
        Box(Modifier.matchParentSize().clip(FillShape(shape)).indication(touches, LocalIndication.current))
        Text(
            modifier = Modifier
                .fillMaxSize()
                .selectable(selected, touches, indication = null, role = role, onClick = onClick)
                // Outside the fill, and inside it, around the label.
                .padding(vertical = FillInset)
                .padding(8.dp)
                .wrapContentHeight(),
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = color,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

// Between a track's options, and between them and its ends.
private val OptionGap = 8.dp

// How far inside an option's top and bottom its fill is.
private val FillInset = 8.dp

// Where an option's fill goes, of this [shape], on the whole option.
private data class FillShape(private val shape: Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val inset = with(density) { FillInset.roundToPx() }.toFloat()
        val fill = shape.createOutline(Size(size.width, size.height - 2 * inset), layoutDirection, density)
        return Outline.Generic(
            Path().apply {
                addOutline(fill)
                translate(Offset(0f, inset))
            },
        )
    }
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
    val share = chosenShare(selected)
    Row(
        modifier = modifier
            // 24 dp from the dialog's edges, as its title and its other controls.
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                color = lerp(MaterialTheme.colorScheme.surfaceVariant, selectedFill, share),
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(16.dp))

        // Readable on the selected fill, also where minimal colors turn it into the text color.
        val content = readableTint(selectedFill, selectedContent)
        val textColor = choiceColor(share, on = content)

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

        if (share > 0f) {
            Spacer(Modifier.weight(1f))

            NivyIcon(
                icon = R.drawable.ic_check,
                tint = content.copy(alpha = content.alpha * share),
            )

            Text(
                text = stringResource(R.string.selected_text),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = content.copy(alpha = content.alpha * share),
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
 * row's end: on one line, cut before the name would be. Where several can be chosen, its [role] is a
 * checkbox. On a page, its [sides] are the page's rows'.
 */
@Composable
fun ChoiceRow(
    text: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    sample: String? = null,
    role: Role = Role.RadioButton,
    sides: Dp = 24.dp,
    onClick: () -> Unit,
) {
    ChoiceFrame(chosen, onClick, modifier, start = sides, end = sides, role = role) { share, content ->
        Spacer(Modifier.width(4.dp))
        // Every row keeps the tick's room, the menus' 32 dp, so the texts line up; the rows stay as
        // tall.
        Box(Modifier.size(32.dp)) {
            ChoiceTick(share, content)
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
                    color = choiceColor(share, off = Gray),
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
 * on the others, one going into the other in 200 ms. Its [content] ends 16 dp from its edge, in the color
 * it's given, which reads on either, and is told how far the row is filled.
 * A choice under another, as an account's card, starts further in, at [start].
 */
@Composable
internal fun ChoiceFrame(
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    start: Dp = 24.dp,
    end: Dp = 24.dp,
    role: Role = Role.RadioButton,
    content: @Composable RowScope.(share: Float, color: Color) -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val share = chosenShare(chosen)
    Row(
        modifier = modifier
            .padding(start = start, end = end, top = 4.dp, bottom = 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .choiceFrame(share, SoftOutline, shape)
            .selectable(selected = chosen, role = role, onClick = onClick)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content(share, choiceColor(share))
    }
}

// How the fill glides from an option to another: a spring, which keeps its speed where another is picked
// on the way, with no bounce, and how near the option, of the way from one to the next, it's there.
private val Glide = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)
private const val Settled = 0.004f
