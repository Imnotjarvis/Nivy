package com.nivy.wallet.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.utils.springBounce

/**
 * A chart's panel: its [title], a [legend] beside it, and the chart below. With [onExpandedChange],
 * its title's row folds it down to itself, and opens it again, as the arrow at its end shows; the
 * legend then goes under the title, and what the fold hides closes and opens in place, the panel's
 * height following. [onFoldingChange] is told when a fold starts moving and when it comes to rest:
 * for what's under the panel that would move on its own, as a list's rows, to hold still meanwhile
 * and follow the panel's edge. A legend that changes, as from one of the panel's views to another,
 * is laid out for the [widestLegend] it can be, measured but never drawn: beside the title or under
 * it whichever shows, so the panel stays as tall. With [legendUnder], the legend is under the title
 * even where it has room beside it: for a title that changes, whose length would move it from one to
 * the other. A panel that doesn't fold may go without a title, an empty one: it's then its content
 * alone, with no legend either, as a finding on its own.
 */
@Composable
fun ChartPanel(
    title: String,
    legend: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onFoldingChange: (Boolean) -> Unit = {},
    widestLegend: (@Composable RowScope.() -> Unit)? = null,
    legendUnder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        if (onExpandedChange == null) {
            if (title.isNotEmpty()) TitleAndLegend(title, legend, widestLegend, legendUnder)
        } else {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clickable(interactionSource, indication = null, role = Role.Button) {
                        onExpandedChange(!expanded)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(title)
                Spacer(Modifier.weight(1f))
                FoldArrow(expanded)
            }
        }
        if (onExpandedChange == null) {
            if (expanded) {
                if (title.isNotEmpty()) Spacer(Modifier.height(16.dp))
                content()
            }
        } else {
            // Shown or hidden at once as the panel first shows; a change opens or closes it softly.
            val fold = remember { MutableTransitionState(expanded) }
            fold.targetState = expanded
            val folding = !fold.isIdle
            val currentOnFoldingChange by rememberUpdatedState(onFoldingChange)
            // A panel that leaves mid-fold isn't folding anymore.
            DisposableEffect(folding) {
                currentOnFoldingChange(folding)
                onDispose { currentOnFoldingChange(false) }
            }
            AnimatedVisibility(visibleState = fold, enter = openInPlace(), exit = closeInPlace()) {
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = legend,
                    )
                    Spacer(Modifier.height(16.dp))
                    content()
                }
            }
        }
    }
}

// A panel's title with its legend at the row's end, or under the title where the two would meet:
// a longer title, a narrower phone; always under it with [under]. Laid out for the [widest] legend
// too, when there is one.
@Composable
private fun TitleAndLegend(
    title: String,
    legend: @Composable RowScope.() -> Unit,
    widest: (@Composable RowScope.() -> Unit)?,
    under: Boolean,
) {
    Layout(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .fillMaxWidth(),
        content = {
            SectionTitle(title)
            Row(verticalAlignment = Alignment.CenterVertically, content = legend)
            // Only measured: never placed, so never seen, and nothing to read out.
            if (widest != null) {
                Row(
                    modifier = Modifier.clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically,
                    content = widest,
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titlePlaced = measurables[0].measure(loose)
        val legendPlaced = measurables[1].measure(loose)
        val widestPlaced = measurables.getOrNull(2)?.measure(loose)
        val roomWidth = maxOf(legendPlaced.width, widestPlaced?.width ?: 0)
        val roomHeight = maxOf(legendPlaced.height, widestPlaced?.height ?: 0)
        val width = constraints.maxWidth
        if (!under && legendBeside(titlePlaced.width, roomWidth, TitleGap.roundToPx(), width)) {
            val height = maxOf(titlePlaced.height, roomHeight)
            layout(width, height) {
                titlePlaced.place(0, (height - titlePlaced.height) / 2)
                legendPlaced.place(width - legendPlaced.width, (height - legendPlaced.height) / 2)
            }
        } else {
            val legendTop = titlePlaced.height + LegendUnder.roundToPx()
            layout(width, legendTop + roomHeight) {
                titlePlaced.place(0, 0)
                legendPlaced.place(0, legendTop)
            }
        }
    }
}

/**
 * Whether a panel's [legend] has room beside its [title] in a row [width] wide, the two [gap]
 * apart or more: widths in pixels. Without a legend the title has the row to itself.
 */
internal fun legendBeside(title: Int, legend: Int, gap: Int, width: Int): Boolean =
    legend == 0 || title + gap + legend <= width

// Down while folded, up while open, as on the lists' sections.
@Composable
private fun FoldArrow(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) OpenRotation else 0f,
        animationSpec = springBounce(),
    )
    NivyIcon(modifier = Modifier.rotate(rotation), icon = R.drawable.ic_expandarrow)
}

private const val OpenRotation = -180f

// A title and the legend beside it come no nearer than this; under it, the legend is as far as when folded.
private val TitleGap = 12.dp
private val LegendUnder = 8.dp

/**
 * How a legend draws a series' key: as its chart draws the series, so that each still reads in
 * minimal colors.
 */
enum class LegendMark {
    /** A dot: bars, slices and points. */
    Dot,

    /** A short line: a chart's solid line. */
    Line,

    /** A short dashed line: what's planned or charged later. */
    Dashed,

    /** A short dotted line: what's likely, or a pace to keep. */
    Dotted,

    /** A square, light-filled inside its edge ([lightFilled]): an amount that isn't final yet. */
    LightFilled,

    /** A square's edge ([outlined]): a bar, or a part of one, of a time the chart partly covers. */
    Outlined,

    /** A square as light as the area between two lines it stands for ([ShadeAlpha]). */
    Area,
}

/** A series' color in a chart's legend, drawn as its [mark], and its name. */
@Composable
fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier, mark: LegendMark = LegendMark.Dot) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        when (mark) {
            LegendMark.Dot -> Spacer(
                Modifier
                    .size(8.dp)
                    .background(color, PillShape)
            )
            LegendMark.Line, LegendMark.Dashed, LegendMark.Dotted -> Canvas(Modifier.size(LineKey, 8.dp)) {
                // Inset by half the stroke, so that its round ends stay inside.
                val stroke = when (mark) {
                    LegendMark.Dashed -> plannedStroke()
                    LegendMark.Dotted -> likelyStroke()
                    else -> Stroke(ChartLineWidth.toPx(), cap = StrokeCap.Round)
                }
                val y = size.height / 2
                drawLine(
                    color,
                    Offset(stroke.width / 2, y),
                    Offset(size.width - stroke.width / 2, y),
                    strokeWidth = stroke.width,
                    cap = stroke.cap,
                    pathEffect = stroke.pathEffect,
                )
            }
            LegendMark.LightFilled, LegendMark.Outlined, LegendMark.Area -> Canvas(Modifier.size(SquareKey)) {
                val square = roundBar(Offset.Zero, size, SquareRadius.toPx())
                when (mark) {
                    LegendMark.LightFilled -> lightFilled(square, color)
                    LegendMark.Outlined -> outlined(square, color)
                    else -> drawPath(square, color.copy(alpha = ShadeAlpha))
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
    }
}

private val LineKey = 20.dp
private val SquareKey = 12.dp
private val SquareRadius = 2.dp
