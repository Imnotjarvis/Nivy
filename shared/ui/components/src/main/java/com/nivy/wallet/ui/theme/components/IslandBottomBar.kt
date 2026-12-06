package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.nestedRadius
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.shapes.nivyShapes
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.thenIf
import kotlin.math.roundToInt

// The island style of the bottom bar: one floating block holding the tabs and the +, which grows
// upward into the add menu. TabsBottomBar.kt's bar, tabs, menu and + draw it with these parts.

// The island keeps the blocks' margin from the screen's sides and sits this far above the phone's
// navigation bar; what it holds sits as far inside its edge, with corners nested in its.
internal val IslandInset = 8.dp

// Its edge, a step from its fill, as the cards' outline is.
private val IslandEdge = 1.dp

// Its tabs are drawn over the add menu's panel, which covers the island, and the menu's buttons
// over them; all under the + button.
private const val IslandTabsZIndex = MenuZIndex + 1
private const val IslandButtonsZIndex = MenuZIndex + 2

// A tab's icon is centered in a box this wide, its name this far after it; selected, the two have
// this much room before and after them in its block.
private val IconBox = 24.dp
private val IconNameGap = 4.dp
private val TabContentRoom = 12.dp

/**
 * How far in from [BottomBarMenu]'s blocks a line of text over them sits, as a heading: on the
 * island, its blocks sit 8 dp inside it, and its lines as far again; elsewhere, level with them.
 */
val BottomBarMenuLineInset: Dp
    get() = if (AppBottomBar.style == BottomBarStyle.ISLAND) IslandInset else 0.dp

// The island's block: the theme's surface, its edge, the message's shadow and the blocks' corners.
// Under [glass] a pane of it: the page shows through it, blurred, and its edge turns into a rim.
private fun Modifier.island(fill: Color, edge: Color, shape: Shape, glass: Boolean): Modifier {
    val raised = shadow(MessageElevation, shape)
    if (glass) return raised.glassPane(fill, shape, edge = edge)
    return raised.background(fill, shape).border(IslandEdge, edge, shape)
}

@Composable
internal fun Island(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Spacer(modifier.island(colors.surface, colors.surfaceVariant, IslandShape, AppGlass.on))
}

private val IslandShape: Shape
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.shapes.medium

// The theme's shapes for what sits 8 dp inside the island: the quick adds' tiles and the menu's
// buttons read them.
private val NestedShapes
    get() = nivyShapes(nestedRadius(IslandInset))

/**
 * [TabsBottomBar] in the island style: the island above the navigation bar, then its [tabs] in
 * [TabsBottomBarLayout]'s row, over the add menu's panel. Taps on the island don't reach what's
 * behind it; beside and under it, they do.
 */
@Composable
internal fun BoxWithConstraintsScope.IslandBottomBar(
    tabs: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
) {
    val place = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(start = BlockMargin, end = BlockMargin, bottom = IslandInset)
        .fillMaxWidth()
    Island(modifier.then(place).height(BarHeight).consumeClicks(rememberInteractionSource()))
    TabsBottomBarLayout(
        style = BottomBarStyle.ISLAND,
        modifier = place.zIndex(IslandTabsZIndex),
        contentAlpha = contentAlpha,
        tabs = tabs,
    )
}

/**
 * The island's [tabs], across its row: laid out by [islandTabWidths], not by the row's weights. The
 * tabs are the row's, as on the other bars.
 */
@Composable
internal fun RowScope.IslandTabs(tabs: @Composable RowScope.() -> Unit) {
    Layout(content = { tabs() }, modifier = Modifier.fillMaxSize(), measurePolicy = IslandTabsPolicy)
}

// How an island's tab takes its width: [selected], from 0 to 1 as it's chosen, and whether its name
// shows only while it's selected, when the tab widens to hold it.
private class IslandTabWidth(val selected: State<Float>, val widens: Boolean)

// Each tab measured at its width from islandTabWidths, the widest it gets its widest: its name whole.
// The tabs' fractions are read as they're laid out.
private val IslandTabsPolicy = MeasurePolicy { measurables, constraints ->
    val height = constraints.maxHeight
    val tabs = measurables.map { it.layoutId as IslandTabWidth }
    val widths = islandTabWidths(
        total = constraints.maxWidth.toFloat(),
        fractions = tabs.map { if (it.widens) it.selected.value else 0f },
        full = measurables.mapIndexed { index, tab -> if (tabs[index].widens) tab.maxIntrinsicWidth(height) else 0 },
        least = IconBox.toPx(),
    )
    var end = 0f
    val placeables = measurables.mapIndexed { index, tab ->
        val start = end.roundToInt()
        end += widths[index]
        start to tab.measure(Constraints.fixed((end.roundToInt() - start).coerceAtLeast(0), height))
    }
    layout(constraints.maxWidth, height) {
        placeables.forEach { (start, placeable) -> placeable.placeRelative(start, 0) }
    }
}

/**
 * The tabs' widths in [total]. A tab [fractions] f of the way to selected takes f of its [full]
 * width, the rest of it a share of what's left: (1 - f) B + f full, with B, what a tab not selected
 * at all takes, (total - Σ f full) / (N - Σ f). So the chosen tab widens as the one left narrows and
 * the others slide, and a third chosen midway does the same from where they are: nothing jumps.
 * A tab whose name always shows has f 0: they share [total] equally. B is never under [least], the
 * widened tabs narrowing for it.
 */
private fun islandTabWidths(total: Float, fractions: List<Float>, full: List<Int>, least: Float): List<Float> {
    val chosen = fractions.sum()
    val chosenWidth = fractions.zip(full) { f, width -> f * width }.sum()
    val rest = fractions.size - chosen
    val share = if (rest > 0f) (total - chosenWidth) / rest else 0f
    val base = share.coerceAtLeast(least)
    val narrowing = if (share < least && chosenWidth > 0f) {
        ((total - base * rest) / chosenWidth).coerceAtLeast(0f)
    } else {
        1f
    }
    return fractions.zip(full) { f, width -> (1 - f) * base + f * width * narrowing }
}

/**
 * A tab of the island ([BottomBarTab]): its icon, at its own size or at [iconSize], and its name
 * beside it while it's [selected], or always when [showName], in [contentColor]; selected, a block
 * of [fill], as tall as the +, behind them, as [modifier] clips it. As it's chosen, the block fades in and the name
 * widens from nothing as it fades in, the icon and the name centered together; the icon pops, as
 * [pop] scales it. A name that's drawn is read by TalkBack when [nameRead], once: the icon alone,
 * as [iconDescription].
 */
@Composable
internal fun IslandTab(
    @DrawableRes icon: Int,
    name: String,
    showName: Boolean,
    iconSize: Dp,
    fill: Color,
    contentColor: Color,
    selected: State<Float>,
    pop: State<Float>,
    iconDescription: String?,
    nameRead: Boolean,
    modifier: Modifier = Modifier,
) {
    val width = remember(selected, showName) { IslandTabWidth(selected, widens = !showName) }
    val policy = remember(selected, showName) { IslandTabPolicy { if (showName) 1f else selected.value } }
    Layout(
        modifier = modifier
            .layoutId(width)
            // Read as they're drawn: the tab doesn't recompose as it's chosen.
            .drawBehind { drawRect(fill, alpha = selected.value) },
        content = {
            NivyIcon(
                modifier = (if (iconSize.isSpecified) Modifier.size(iconSize) else Modifier)
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    },
                icon = icon,
                tint = contentColor,
                contentDescription = iconDescription,
            )
            // As much of the name as shows, cut at its end.
            Box(
                Modifier
                    .clipToBounds()
                    .graphicsLayer { alpha = if (showName) 1f else selected.value }
                    .thenIf(!nameRead) { clearAndSetSemantics { } }
            ) {
                Text(
                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                    text = name,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = contentColor,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        },
        measurePolicy = policy,
    )
}

// The icon, centered in its box, and as much of the name after it as [named] shows, 0 to 1, the
// gap between them with it, centered together in the tab. At its widest, the name whole, the tab
// is as wide as they are and their room before and after.
private class IslandTabPolicy(private val named: () -> Float) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (icon, name) = measurables
        val shown = named()
        val iconPlaceable = icon.measure(Constraints())
        val nameWidth = (name.maxIntrinsicWidth(constraints.maxHeight) * shown).roundToInt()
        val namePlaceable = name.measure(Constraints(maxWidth = nameWidth))
        val box = IconBox.toPx()
        val gap = IconNameGap.toPx() * shown
        val start = (constraints.maxWidth - (box + gap + namePlaceable.width)) / 2
        val height = constraints.maxHeight
        return layout(constraints.maxWidth, height) {
            iconPlaceable.placeRelative(
                x = (start + (box - iconPlaceable.width) / 2).roundToInt(),
                y = (height - iconPlaceable.height) / 2,
            )
            namePlaceable.placeRelative(x = (start + box + gap).roundToInt(), y = (height - namePlaceable.height) / 2)
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        (TabContentRoom * 2 + IconBox + IconNameGap).roundToPx() + measurables[1].maxIntrinsicWidth(height)
}

/**
 * [BottomBarMenu] on the island: the island itself grows upward into it. Its panel is drawn over the
 * island, the same sides, bottom, fill, edge, shadow and corners: at [shown] 0 it's the island, and
 * its top edge rises with [shown] to what it holds, laid out once on its bottom edge. [above], 8 dp
 * inside it, nests its blocks in it; the [buttons] come out from behind the + into the island's
 * row, over its tabs, which fade under them and can't be tapped while it shows.
 */
@Composable
internal fun BoxWithConstraintsScope.IslandBottomBarMenu(
    shown: () -> Float,
    above: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
) {
    val nested = NestedShapes
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .zIndex(MenuZIndex)
            .navigationBarsPadding()
            .padding(start = BlockMargin, end = BlockMargin, bottom = IslandInset)
            .fillMaxWidth()
            .island(colors.surface, colors.surfaceVariant, IslandShape, AppGlass.on)
            .consumeClicks(rememberInteractionSource())
            // [shown] is read as it's placed: the island's height at 0, what it holds at 1, which
            // stays on its bottom edge as its top rises, cut by its corners.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                val closed = BarHeight.roundToPx()
                val height = (closed + (placeable.height - closed) * shown()).roundToInt()
                layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
            },
    ) {
        Column(
            Modifier
                .padding(start = IslandInset, top = IslandInset, end = IslandInset)
                .graphicsLayer { alpha = aboveAlpha(shown()) }
        ) {
            val column = this
            MaterialTheme(shapes = nested) { column.above() }
        }

        // The island's row, where the buttons come.
        Spacer(Modifier.height(BarHeight))
    }

    UnfoldingButtons(
        shown = shown,
        spacing = IslandInset,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .zIndex(IslandButtonsZIndex)
            .navigationBarsPadding()
            // From 8 dp inside the island's start to the +'s middle, level with it.
            .padding(
                start = BlockMargin + IslandInset,
                end = BlockMargin + IslandInset + FabSize / 2,
                bottom = IslandInset * 2,
            )
            .fillMaxWidth()
            .height(FabSize)
            .consumeClicks(rememberInteractionSource()),
    ) {
        MaterialTheme(shapes = nested, content = buttons)
    }
}

/** How far the + sits from the screen's end: on the island, 8 dp inside its end. */
internal fun BottomBarStyle.fabEndMargin(): Dp =
    if (this == BottomBarStyle.ISLAND) BlockMargin + IslandInset else FabEndMargin

/** How far the + sits above the navigation bar: on the island, 8 dp inside its bottom. */
internal fun BottomBarStyle.fabBottomMargin(): Dp = if (this == BottomBarStyle.ISLAND) IslandInset * 2 else FabInset

/** The +'s corners: the blocks', or on the island, those of a block 8 dp inside it. */
@Composable
@ReadOnlyComposable
internal fun BottomBarStyle.fabShape(): Shape =
    if (this == BottomBarStyle.ISLAND) nestedShape(IslandInset) else MaterialTheme.shapes.medium
