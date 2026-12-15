package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

// The classic bar's tabs when they show their icons alone, in a file of their own: TabsBottomBar.kt
// holds the bar, its tabs and its +.

/**
 * The classic bar's [tabs], their icons alone, across its row, not by its weights, mirroring the +:
 * the first one's middle as far from the row's start as the +'s is from its end, 48 dp, and the
 * tabs' middles evenly spaced from there to the +'s, the + as the next one, however many tabs there
 * are. Each tab is as wide as that spacing and as tall as the bar, all of it there to tap. The tabs
 * are the row's, as on the other bars, and run from its end in a right-to-left layout.
 */
@Composable
internal fun RowScope.ClassicIconTabs(tabs: @Composable RowScope.() -> Unit) {
    Layout(content = { tabs() }, modifier = Modifier.fillMaxSize(), measurePolicy = ClassicIconTabsPolicy)
}

// Each tab measured at the spacing's width, centered on its middle. In a window wider than about
// 480 dp, the first one's share starts before the row, past the screen's edge, where nothing of it
// is drawn: its icon is well inside.
private val ClassicIconTabsPolicy = MeasurePolicy { measurables, constraints ->
    val height = constraints.maxHeight
    val first = (FabEndMargin + FabSize / 2).toPx()
    val plus = constraints.maxWidth - first
    val spacing = (plus - first) / measurables.size
    val placeables = measurables.mapIndexed { index, tab ->
        val middle = first + spacing * index
        val start = (middle - spacing / 2).roundToInt()
        val end = (middle + spacing / 2).roundToInt()
        start to tab.measure(Constraints.fixed((end - start).coerceAtLeast(0), height))
    }
    layout(constraints.maxWidth, height) {
        placeables.forEach { (start, placeable) -> placeable.placeRelative(start, 0) }
    }
}
