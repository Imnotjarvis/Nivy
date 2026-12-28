package com.nivy.home

import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.nivy.design.system.glass.glass
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlin.math.roundToInt

/**
 * Home's search bar, out of sight until Home's list, already at its top, is pulled further down.
 * It follows the finger; let go part way and it opens or closes, the way the finger was going or
 * else whichever is nearer, at the app's motion speed. Scrolling the list on takes it away first.
 */
@Stable
internal class PullToSearch(
    private val slotPx: Float,
    private val flingPx: Float,
) : NestedScrollConnection {
    /** How much of the bar's slot shows, from none of it to all of it. */
    var shownPx by mutableFloatStateOf(0f)
        private set

    /** How much of it the list is laid out with: [shownPx] as of the last frame, set by the bar. */
    var laidOutPx by mutableFloatStateOf(0f)

    /**
     * Whether the bar is on its way, until the list is laid out with it whole or gone: the rows it
     * moves don't slide on their own meanwhile. It changes only as the bar sets off and once it's
     * there, so reading it doesn't recompose on every frame.
     */
    val moving by derivedStateOf { partlyShown() || shownPx != laidOutPx }

    // Scrolling on, the finger going up: the bar leaves before the list moves.
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y >= 0f || shownPx == 0f) return Offset.Zero
        val hidden = minOf(shownPx, -available.y)
        shownPx -= hidden
        return Offset(0f, -hidden)
    }

    // Pulled down past the list's top, by the finger only: what the list can't scroll shows the bar.
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        val shown = minOf(slotPx - shownPx, available.y)
        shownPx += shown
        return Offset(0f, shown)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!partlyShown()) return Velocity.Zero
        settle(
            open = when {
                available.y > flingPx -> true
                available.y < -flingPx -> false
                else -> shownPx >= slotPx / 2
            }
        )
        return available
    }

    // A fling that stopped while taking the bar away leaves it whole or gone.
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (partlyShown()) settle(open = shownPx >= slotPx / 2)
        return Velocity.Zero
    }

    private fun partlyShown() = shownPx > 0f && shownPx < slotPx

    private suspend fun settle(open: Boolean) {
        animate(shownPx, if (open) slotPx else 0f, animationSpec = appearTween()) { value, _ ->
            shownPx = value
        }
    }
}

@Composable
internal fun rememberPullToSearch(): PullToSearch {
    val density = LocalDensity.current
    return remember(density) {
        with(density) { PullToSearch(slotPx = SearchSlotHeight.toPx(), flingPx = SettleFling.toPx()) }
    }
}

/**
 * The search bar, as much of it as [pull] shows, coming down from under the header. It alone recomposes
 * as the finger moves. Were the pull read as the list is laid out, the bar could move the rows before
 * they know not to slide: a fast scroll lays the list out ahead of the frame's recomposition.
 */
@Composable
internal fun HomeSearchBar(
    pull: PullToSearch,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shownPx = pull.shownPx
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val shown = shownPx.roundToInt()
                pull.laidOutPx = shownPx
                layout(placeable.width, shown) {
                    placeable.place(0, shown - placeable.height)
                }
            }
            .height(SearchSlotHeight)
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp)
            .testTag("home_search"),
        contentAlignment = Alignment.Center,
    ) {
        SearchButton(onClick = onClick)
    }
}

@Composable
private fun SearchButton(
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SearchBarHeight)
            .clip(PillShape)
            .glass(MaterialTheme.colorScheme.surface, rim = PillShape)
            .outline(SoftOutline, PillShape)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Laid out as Search's own field, its hint in the same grey, so only the lens changes, to
        // the back arrow, once Search opens.
        NivyIcon(icon = R.drawable.ic_search, modifier = Modifier.weight(1f))

        Text(
            modifier = Modifier
                .weight(5f)
                .padding(vertical = 12.dp),
            text = stringResource(R.string.search_transactions),
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

// The bar, 48 dp, with 8 dp above it, 24 dp under the header's 16, and 24 dp below it: as far
// from the balance's name as the balance is from the income and expense tiles.
private val SearchSlotHeight = 80.dp

// As tall as Search's field.
private val SearchBarHeight = 48.dp

// Let go faster than this and the bar settles the way the finger was going: Material's threshold
// for swipeable sheets, per second.
private val SettleFling = 125.dp
