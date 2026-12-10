package com.nivy.wallet.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.springBounce

/**
 * A chart's panel: its [title], a [legend] beside it, and the chart below. With [onExpandedChange],
 * its title's row folds it down to itself, and opens it again, as the arrow at its end shows; the
 * legend then goes under the title, and what the fold hides closes and opens in place, the panel's
 * height following. [onFoldingChange] is told when a fold starts moving and when it comes to rest:
 * for what's under the panel that would move on its own, as a list's rows, to hold still meanwhile
 * and follow the panel's edge. A legend that changes, as from one of the panel's views to another,
 * is laid out for the [widestLegend] it can be, measured but never drawn: beside the title or under
 * it whichever shows, so the panel stays as tall.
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
            TitleAndLegend(title, legend, widestLegend)
        } else {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clickable(interactionSource, indication = null, role = Role.Button) {
                        onExpandedChange(!expanded)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PanelTitle(title)
                Spacer(Modifier.weight(1f))
                FoldArrow(expanded)
            }
        }
        if (onExpandedChange == null) {
            if (expanded) {
                Spacer(Modifier.height(16.dp))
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

@Composable
private fun PanelTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold
        ),
    )
}

// A panel's title with its legend at the row's end, or under the title where the two would meet:
// a longer title, a narrower phone. Laid out for the [widest] legend too, when there is one.
@Composable
private fun TitleAndLegend(
    title: String,
    legend: @Composable RowScope.() -> Unit,
    widest: (@Composable RowScope.() -> Unit)?,
) {
    Layout(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .fillMaxWidth(),
        content = {
            PanelTitle(title)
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
        if (legendBeside(titlePlaced.width, roomWidth, TitleGap.roundToPx(), width)) {
            val height = maxOf(titlePlaced.height, roomHeight)
            layout(width, height) {
                titlePlaced.place(0, (height - titlePlaced.height) / 2)
                legendPlaced.place(width - legendPlaced.width, (height - legendPlaced.height) / 2)
            }
        } else {
            val under = titlePlaced.height + LegendUnder.roundToPx()
            layout(width, under + roomHeight) {
                titlePlaced.place(0, 0)
                legendPlaced.place(0, under)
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

/** A series' color in a chart's legend, and its name. */
@Composable
fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Spacer(
            Modifier
                .size(8.dp)
                .background(color, PillShape)
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
    }
}
