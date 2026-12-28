package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.glass.glassShown
import com.nivy.design.system.glass.glassTint
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.bottomFade
import com.nivy.design.utils.bottomFadeHeight
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.wallet.data.model.MainTab

// The main screen's bottom bar, its tabs and its + button. The menu the + opens over it is in
// BottomBarMenu.kt.

// How far each style reaches above the system navigation bar: the pill floats at the foot of its 80 dp;
// the classic bar, its 48 dp + 8 dp from its edges, is about as tall as the pill.
private val PillBarHeight = 80.dp
private val ClassicBarHeight = 64.dp
internal val BottomBarStyle.barHeight: Dp
    get() = when (this) {
        BottomBarStyle.PILL -> PillBarHeight
        BottomBarStyle.CLASSIC -> ClassicBarHeight
    }
internal val FabSize = 48.dp
private val PillHeight = 59.dp
private val PillBottom = 4.dp
private val BottomBarStyle.addBottomMargin: Dp
    get() = if (this == BottomBarStyle.PILL) PillBottom else (ClassicBarHeight - FabSize) / 2
internal val FabEndMargin = 16.dp

// The classic bar's hairline along its top: on the light theme, the bar and the page are nearly
// one white.
private val ClassicHairline = 1.dp

// Four 55 dp tabs and the +. In split screen the tabs share the space left after the +.
private val PillWidth = 282.dp
private val PillMinSideMargin = 8.dp

// The + nested in the pill's end: a button 6.5 dp in from the pill's top, bottom and end, its corners
// the radius less that, concentric with the pill's, a gap after the tabs. The gap, the button and
// its margin are its slot, which takes its taps.
private val PillFabInset = 6.5.dp
private val PillFabSize = PillHeight - PillFabInset * 2
private val PillFabGap = 9.5.dp
internal val PillFabSlot = PillFabGap + PillFabSize + PillFabInset

// The screen's blocks' margin from its edges, which the message keeps.
internal val BlockMargin = 16.dp

// Above the screen's content and the bar.
private const val FabZIndex = 200f

// Above what the screen puts over its content, like a dim, and under the + button.
internal const val MenuZIndex = 150f

// The pill, the + and the add menu share the same end edge.
internal fun pillSideMargin(width: Dp): Dp = ((width - PillWidth) / 2).coerceAtLeast(PillMinSideMargin)

/**
 * The bar along the bottom edge, above the phone's navigation bar, in the style chosen in the
 * settings ([AppBottomBar]). Pill: one pill floating over the page, which stays whole beside it and
 * fades out at the screen's edge, as it does at the top ([bottomFade]); centered, [pillSideMargin]
 * from each side of the screen and 4 dp above navigation. Its [tabs] share its width before its end,
 * where [BottomBarFab] nests the + button. Classic: docked, as wide as the screen and on down under
 * the navigation bar, under a hairline, its tabs spaced across its row to mirror the +
 * ([ClassicIconTabs]). Taps on the pill or the classic bar don't reach what's behind them; beside
 * the pill, they do. Either way the current tab shows by its color alone, and the bar stays in its
 * place as the page scrolls.
 */
@Composable
fun BoxWithConstraintsScope.TabsBottomBar(
    tabs: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = AppBottomBar.style
    val background = style.barBackground()
    val fade = bottomFadeHeight()
    // What swallows taps: the classic bar, edge to edge; the pill alone.
    val taps = Modifier.consumeClicks(rememberInteractionSource())
    TabsBottomBarLayout(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .thenIf(style == BottomBarStyle.CLASSIC) { glassPane(background, rim = false).then(taps) }
            .thenIf(style == BottomBarStyle.PILL) { bottomFade(background, fade) }
            .navigationBarsPadding(),
        style = style,
        pillMargin = pillSideMargin(maxWidth),
        pillModifier = taps,
        tabs = tabs,
    )
}

// The bar's line (Classic) and its row of tabs, in the pill (Pill), [pillMargin] from each side,
// [pillModifier] the pill's: along the bottom edge by [TabsBottomBar], or as a sample by
// [BottomBarStylePreview]. On the classic bar, the tabs take the whole row, as [ClassicIconTabs]
// spaces them.
@Composable
internal fun TabsBottomBarLayout(
    style: BottomBarStyle,
    pillMargin: Dp,
    modifier: Modifier = Modifier,
    pillModifier: Modifier = Modifier,
    tabs: @Composable RowScope.() -> Unit,
) {
    val edge = MaterialTheme.colorScheme.surfaceVariant
    val tabModifier = when (style) {
        // On its own over the page: a card of the edge's grey passing behind it would take it in.
        // The tabs share what's left before the +'s slot at its end.
        BottomBarStyle.PILL ->
            Modifier
                .padding(horizontal = pillMargin)
                .padding(top = PillBarHeight - PillHeight - PillBottom, bottom = PillBottom)
                .glassPane(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium, rim = false)
                .outline(FloatingBlockEdge, edge, MaterialTheme.shapes.medium)
                .then(pillModifier)
                .padding(end = PillFabSlot)

        BottomBarStyle.CLASSIC -> Modifier
    }

    Column(modifier) {
        if (style == BottomBarStyle.CLASSIC) {
            Spacer(Modifier.fillMaxWidth().height(ClassicHairline).background(edge))
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(style.barHeight).then(tabModifier),
            content = if (style == BottomBarStyle.CLASSIC) {
                { ClassicIconTabs(tabs) }
            } else {
                tabs
            },
        )
    }
}

// The floating block's edge, a line around its fill: the pill's, the menus' panels'
// and the box's of Insights' question.
val FloatingBlockEdge = 1.dp

@Composable
@ReadOnlyComposable
private fun BottomBarStyle.barBackground(): Color = when (this) {
    BottomBarStyle.PILL -> MaterialTheme.colorScheme.background
    BottomBarStyle.CLASSIC -> MaterialTheme.colorScheme.surface
}

/**
 * Home's bar in [style], as the settings show it to choose: its tabs and its + as the bar draws
 * them, there to look at, not to tap. The pill keeps its margin from the sample's sides, as it does
 * from the screen's, and stands on the page's color, as it does over the page.
 */
@Composable
fun BottomBarStylePreview(style: BottomBarStyle, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().background(style.barBackground())) {
        val pillMargin = pillSideMargin(maxWidth)
        TabsBottomBarLayout(
            style = style,
            pillMargin = pillMargin,
            modifier = Modifier.fillMaxWidth(),
        ) {
            MainBottomBarTabs(tab = MainTab.HOME)
        }
        AddButton(
            style = style,
            backgroundColor = MainTab.HOME.bottomBarColor,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = style.addEndMargin(pillMargin), bottom = style.addBottomMargin),
        )
    }
}

/**
 * A tab of [TabsBottomBar]: its icon, which TalkBack reads by the tab's [name]. Selected, it takes
 * [selectedColor], which alone shows the current tab: there's no mark or pill. Chosen, it fades to
 * it as the page changes, in 200 ms, and pops; the tab left fades back. All of its share of the bar
 * takes a tap, and shows it by a circle around the icon. Without [onClick], as in a sample of the bar,
 * it can't be tapped and TalkBack skips it.
 */
@Composable
fun RowScope.BottomBarTab(
    @DrawableRes icon: Int,
    name: String,
    selected: Boolean,
    selectedColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?,
) {
    val content by animateColorAsState(
        targetValue = if (selected) selectedColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = appearTween(),
        label = "tab_content",
    )
    val pop = rememberPop(selected)
    val interaction = if (onClick == null) {
        Modifier
    } else {
        Modifier.selectable(
            selected = selected,
            interactionSource = null,
            // Center the press on the icon without cutting into the tab's tap area.
            indication = ripple(bounded = false, radius = PressRadius),
            role = Role.Tab,
            onClick = onClick,
        ).testTag(name.lowercase())
    }
    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .then(interaction),
        contentAlignment = Alignment.Center,
    ) {
        NivyIcon(
            // Read as it's drawn: the pop doesn't recompose the tab.
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
            icon = icon,
            size = IconSize.Large,
            tint = content,
            contentDescription = name.takeIf { onClick != null },
        )
    }
}

// The circle a tab's press shows, inside the pill and the classic bar alike.
private val PressRadius = 22.dp

// The icon's scale: 1, but as its tab is chosen, a fifth bigger, then back, a little past as it
// settles: not as the bar first shows it selected. Chosen again before it settles, it settles from
// where it is.
@Composable
private fun rememberPop(selected: Boolean): State<Float> {
    val pop = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        val chosen = selected && !wasSelected
        wasSelected = selected
        if (chosen) pop.animateTo(PopScale, tween(PopUpMillis, easing = FastOutSlowInEasing))
        pop.animateTo(1f, spring(dampingRatio = PopDamping, stiffness = Spring.StiffnessMedium))
    }
    return pop.asState()
}

// Up to a fifth bigger in 120 ms, then a spring back that goes a little past.
private const val PopScale = 1.2f
private const val PopUpMillis = 120
private const val PopDamping = 0.5f

/**
 * The + button at the end of [TabsBottomBar], which TalkBack reads as [contentDescription]. On the
 * pill, it's nested in the pill's end: a 46 dp button, 6.5 dp in from the pill's top, bottom and end,
 * its corners following the pill's with the same inset, down to 4 dp. A tap anywhere
 * in its slot, from the tabs to the pill's end, takes it, and the button alone shows it. On the
 * classic bar, it's a 48 dp button with the blocks' corners, 16 dp from the screen's end. It stays
 * as it is while [BottomBarMenu] opens, over the dim. [iconRotation] turns the + alone, into an x
 * say; it's read as the button is drawn, so animating it doesn't recompose it. The + is
 * [contentColor], by default what's readable on [backgroundColor]: fading the button between colors,
 * fade it to what's readable on where it's going, or it would flip from light to dark partway.
 * [modifier] is its slot's.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarFab(
    backgroundColor: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentColor: Color = readableTint(glassShown(backgroundColor), White),
    iconRotation: () -> Float = { 0f },
    onClick: () -> Unit,
) {
    val style = AppBottomBar.style
    val interactions = rememberInteractionSource()
    AddButton(
        style = style,
        backgroundColor = backgroundColor,
        modifier = Modifier
            // At the bar's end, above the navigation bar.
            .align(Alignment.BottomEnd)
            .zIndex(FabZIndex)
            .navigationBarsPadding()
            .padding(end = style.addEndMargin(pillSideMargin(maxWidth)), bottom = style.addBottomMargin)
            .then(modifier)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentColor = contentColor,
        iconRotation = iconRotation,
        interactions = interactions,
    )
}

// How far the +'s slot is from the bar's end in this style: on the pill, the pill's [pillMargin];
// on the classic bar, the +'s own.
private fun BottomBarStyle.addEndMargin(pillMargin: Dp): Dp = when (this) {
    BottomBarStyle.PILL -> pillMargin
    BottomBarStyle.CLASSIC -> FabEndMargin
}

// The + as the bar draws it in [style], [modifier] its slot's, which the caller places at the bar's
// end: on the pill, 62 by 59 dp, the button 6.5 dp inside its top, bottom and end; on the classic bar,
// the button alone. The + is readable on [backgroundColor], turned by [iconRotation]. With
// [interactions], the button shows a press on its slot; without, as in a sample of the bar, it's a
// picture.
@Composable
private fun AddButton(
    style: BottomBarStyle,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = readableTint(glassShown(backgroundColor), White),
    iconRotation: () -> Float = { 0f },
    interactions: InteractionSource? = null,
) {
    val pill = style == BottomBarStyle.PILL
    val shape = if (pill) nestedShape(PillFabInset) else MaterialTheme.shapes.medium
    val indication = LocalIndication.current
    Box(
        modifier = if (pill) modifier.size(PillFabSlot, PillHeight) else modifier.size(FabSize),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .padding(end = if (pill) PillFabInset else 0.dp)
                .size(if (pill) PillFabSize else FabSize)
                .clip(shape)
                .glassTint(backgroundColor, rim = shape)
                .then(interactions?.let { Modifier.indication(it, indication) } ?: Modifier),
            contentAlignment = Alignment.Center,
        ) {
            NivyIcon(
                modifier = Modifier.graphicsLayer { rotationZ = iconRotation() },
                icon = R.drawable.ic_plus,
                size = IconSize.Large,
                tint = contentColor,
            )
        }
    }
}
