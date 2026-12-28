package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.ui.R

/**
 * Where every page has its header: a row this far below the status bar, as tall as the round buttons
 * in it, so that nothing jumps from one page to the next.
 */
val PageHeaderTop = 20.dp
val PageHeaderHeight = 48.dp

// The page's room from the screen's edges, and the title's after the arrow, before what's at the
// row's end and, where it goes under the row, from the row. After the arrow it's as much as the arrow
// has inside its button, or the tight one where that saves the title a line: with it, Categories'
// title, its arrow and two buttons just fit a phone 360 dp wide.
private val PageMargin = 24.dp
private val BackGap = 16.dp
private val TightBackGap = 12.dp
private val EndGap = 4.dp
private val UnderRowGap = 8.dp

/**
 * A page's header, [PageHeaderTop] below the status bar: its [title], centered on the row, and [end],
 * the page's own round buttons, 8 dp apart. A page opened from another has the arrow that leaves it,
 * [onBack], at the start, where Home has its menu button; a tab has none.
 *
 * The title is never cut: too long for its room, it goes on onto a second line, and where one of its
 * words has no room beside the buttons, it goes under them, across the page. Before it takes a line
 * more, it comes 4 dp closer to the arrow, if that's enough to spare it.
 *
 * Once a page that keeps its header in sight has scrolled its figure away under it, [folded],
 * [foldedTitle] takes the title's place, the header as tall as it was.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    folded: Boolean = false,
    foldedTitle: @Composable () -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
) {
    val fold = rememberFadeThrough(target = folded)
    Layout(
        contents = listOf(
            { if (onBack != null) BackArrow(onBack) },
            {
                // It stays there for its height, not drawn, while the folded one is in its place.
                Title(title, if (fold.shown) Modifier.alpha(0f) else fold.modifier)
                if (fold.shown) Box(fold.modifier) { foldedTitle() }
            },
            {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = end,
                )
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin, top = PageHeaderTop, end = PageMargin),
    ) { (arrows, titles, ends), constraints ->
        val width = constraints.maxWidth
        val row = PageHeaderHeight.roundToPx()
        val arrow = arrows.singleOrNull()?.measure(Constraints())
        val text = titles.first()
        val split = RowSplit(width, row, EndGap.roundToPx(), text, ends.single())
        val start = if (arrow != null) {
            val usual = arrow.width + BackGap.roundToPx()
            val tight = arrow.width + TightBackGap.roundToPx()
            if (split.titleHeight(tight) < split.titleHeight(usual)) tight else usual
        } else {
            0
        }

        val buttons = ends.single().measure(Constraints(maxWidth = split.endRoom(start)))
        val room = split.titleRoom(start, buttons.width)
        val onRow = split.isOnRow(room)
        val lines = text.measure(Constraints(maxWidth = if (onRow) room else width))
        // On the row, its first line is centered on it, whatever goes under.
        val top = when {
            onRow -> (row - text.minIntrinsicHeight(Constraints.Infinity)) / 2
            else -> row + UnderRowGap.roundToPx()
        }
        val inPlace = titles.getOrNull(1)?.measure(Constraints(maxWidth = room))

        layout(width, maxOf(row, top + lines.height)) {
            arrow?.placeRelative(0, (row - arrow.height) / 2)
            lines.placeRelative(if (onRow) start else 0, top)
            inPlace?.placeRelative(start, (row - inPlace.height) / 2)
            buttons.placeRelative(width - buttons.width, (row - buttons.height) / 2)
        }
    }
}

/**
 * How a header's row, [width] wide and [row] tall, is shared by its [title] and what's at its [end],
 * [gap] apart, for a title that starts at a given place. In pixels.
 */
private class RowSplit(
    private val width: Int,
    private val row: Int,
    private val gap: Int,
    private val title: IntrinsicMeasurable,
    private val end: IntrinsicMeasurable,
) {
    // The end leaves the title its whole line where it can: words there, as Settings' version, go
    // onto two lines before the title does, and buttons keep their width.
    fun endRoom(start: Int): Int {
        val most = most(start)
        val least = end.minIntrinsicWidth(row).coerceAtMost(most)
        val spare = most - gap - title.maxIntrinsicWidth(Constraints.Infinity)
        return spare.coerceIn(least, most)
    }

    fun titleRoom(start: Int, endWidth: Int): Int =
        if (endWidth > 0) (most(start) - endWidth - gap).coerceAtLeast(0) else most(start)

    // It goes under the row where one of its words has no room on it.
    fun isOnRow(titleRoom: Int): Boolean = title.minIntrinsicWidth(Constraints.Infinity) <= titleRoom

    // From the row's top to its last line: the fewer lines it takes, the less.
    fun titleHeight(start: Int): Int {
        val room = titleRoom(start, end.maxIntrinsicWidth(row).coerceAtMost(endRoom(start)))
        return if (isOnRow(room)) title.minIntrinsicHeight(room) else row + title.minIntrinsicHeight(width)
    }

    private fun most(start: Int) = (width - start).coerceAtLeast(0)
}

/** The arrow that leaves a page, at the start of its header. */
@Composable
fun BackArrow(onBack: () -> Unit, modifier: Modifier = Modifier) {
    CircleButtonFilled(
        modifier = modifier.testTag("toolbar_back"),
        icon = R.drawable.ic_back,
        contentDescription = stringResource(R.string.back),
        onClick = onBack,
    )
}

@Composable
private fun Title(title: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.semantics { heading() },
        text = title,
        style = MaterialTheme.typography.headlineSmall.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}
