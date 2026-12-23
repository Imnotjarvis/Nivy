package com.nivy.design.utils

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

// How a page fades out as it scrolls off the screen, the same at both ends: at the top under the
// status bar ([WithStatusBarShade]), at the bottom under what floats over the page ([bottomFade]).

/** How far a page's fade goes from the screen's edge, in heights of the phone's bar there. */
internal const val FadePerBar = 1.4f

// How much of the page's color is over the page along its fade, from the screen's edge, 0, to the
// fade's end, 1: most of it under the phone's bar, which stays legible over what passes there, then
// less and less, without a line where the fade ends.
private val FadeStops = listOf(0f to 0.76f, 0.5f to 0.64f, 0.8f to 0.14f, 1f to 0f)

/** Fades the page out into its [color] from [end] to the screen's [edge], both in px. */
internal fun CacheDrawScope.pageFade(color: Color, edge: Float, end: Float): DrawResult {
    if (edge == end) return onDrawBehind {}
    val fade = Brush.verticalGradient(
        colorStops = FadeStops.map { (at, alpha) -> at to color.copy(alpha = alpha) }.toTypedArray(),
        startY = edge,
        endY = end,
    )
    val top = Offset(0f, minOf(edge, end))
    val area = Size(size.width, abs(end - edge))
    return onDrawBehind { drawRect(fade, topLeft = top, size = area) }
}

/**
 * Behind what floats over a page at the screen's bottom edge, fades the page out into its [color],
 * [height] px up from the edge: [bottomFadeHeight].
 */
fun Modifier.bottomFade(color: Color, height: Float): Modifier = drawWithCache {
    pageFade(color, edge = size.height, end = size.height - height)
}

/**
 * How far up from the screen's bottom edge a page fades out, in px: as far as down from the top, under
 * the status bar. Three navigation buttons stand taller than that bar, and the fade goes past them
 * instead: a shorter one would end behind the veil the phone draws under them.
 */
@Composable
fun bottomFadeHeight(): Float {
    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.getTop(density)
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    return maxOf(statusBar, navigationBar) * FadePerBar
}
