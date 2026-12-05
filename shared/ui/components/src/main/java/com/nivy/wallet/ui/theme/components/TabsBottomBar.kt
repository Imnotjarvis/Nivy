package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.utils.LocalScreenSize
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.navigationBarInset
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.wallet.data.model.MainTab
import kotlin.math.roundToInt

// The bottom bar of the main screen and of Loans, in one place so the two look the same, and the
// menu the main screen's + opens over it.

// How tall the bar is, above the phone's navigation bar; the + button at its end is a square
// inside it, as tall as the add menu's buttons, as far from the bar's top as its bottom. The tabs'
// tray beside it is as tall and level with it.
internal val BarHeight = 80.dp
internal val FabSize = 64.dp
internal val FabInset = (BarHeight - FabSize) / 2
internal val FabEndMargin = 16.dp

// What scrolls under the bar fades into the page over this much above it.
private val PageFade = 16.dp

// The classic bar's hairline along its top: on the light theme, the bar and the page are nearly
// one white. Its tabs start this far in, and stop this far before the + button.
private val ClassicHairline = 1.dp
private val ClassicTabsStart = 8.dp
private val ClassicTabsGap = 8.dp

// On the classic bar, the selected tab's mark, along the bar's top edge above it.
private val MarkWidth = 36.dp
private val MarkHeight = 4.dp

// The screen's blocks' margin from its edges, which the tabs' tray, the add menu and the message
// keep.
internal val BlockMargin = 16.dp

// The add menu's buttons, their icon over their name, are as tall as the + and level with it, with
// this gap between them and above them: they come out from behind it. The tabs' tray keeps it
// before the +.
private val MenuButtonHeight = FabSize
private val MenuGap = 12.dp

// Above the bar, the message.
private val BarGap = 12.dp

internal val MessageElevation = 8.dp

// Above the screen's content and the bar.
private const val FabZIndex = 200f

// Above what the screen puts over its content, like a dim, and under the + button.
internal const val MenuZIndex = 150f

/**
 * The bar along the bottom edge, docked, on down under the phone's navigation bar, in the style
 * chosen in the settings ([AppBottomBar]). Pill: the page's color, what scrolls under it fading
 * into the page above it, its [tabs] in a tray with the blocks' corners and color, the blocks'
 * margin from the screen's start, level with the + button ([BottomBarFab]) at the bar's end and as
 * tall, as far before it as the add menu's buttons are apart. Classic: as wide as the screen, under
 * a hairline, its tabs sharing its row but for the room the + takes. Island: one floating block,
 * the blocks' margin from the screen's sides and 8 dp above the navigation bar, the page around it;
 * its tabs and the + 8 dp inside it. Taps on the bar don't reach what's behind it.
 *
 * [contentAlpha] fades the tabs, not the tray or the bar. It's read as they're drawn, so animating
 * it doesn't recompose the bar.
 */
@Composable
fun BoxWithConstraintsScope.TabsBottomBar(
    tabs: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
) {
    val style = AppBottomBar.style
    if (style == BottomBarStyle.ISLAND) {
        IslandBottomBar(tabs = tabs, modifier = modifier, contentAlpha = contentAlpha)
        return
    }
    val background = style.barBackground()
    TabsBottomBarLayout(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            // Drawn above the bar's top edge, outside it: taps on what fades there still reach it.
            .thenIf(style == BottomBarStyle.PILL) {
                drawBehind {
                    val fade = PageFade.toPx()
                    drawRect(
                        Brush.verticalGradient(
                            listOf(background.copy(alpha = 0f), background),
                            startY = -fade,
                            endY = 0f,
                        ),
                        topLeft = Offset(0f, -fade),
                        size = Size(size.width, fade),
                    )
                }
            }
            .background(background)
            .consumeClicks(rememberInteractionSource())
            .navigationBarsPadding(),
        style = style,
        contentAlpha = contentAlpha,
        tabs = tabs,
    )
}

// The bar's line (Classic) and its row of tabs, in their tray (Pill) or inside the island: docked by
// [TabsBottomBar], or drawn as a sample by [BottomBarStylePreview].
@Composable
internal fun TabsBottomBarLayout(
    style: BottomBarStyle,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
    tabs: @Composable RowScope.() -> Unit,
) {
    val fill = MaterialTheme.colorScheme.surfaceVariant
    val tabModifier = when (style) {
        BottomBarStyle.PILL ->
            Modifier
                .padding(start = BlockMargin, top = FabInset, end = FabEndMargin + FabSize + MenuGap, bottom = FabInset)
                .clip(MaterialTheme.shapes.medium)
                .background(fill)

        BottomBarStyle.CLASSIC -> Modifier.padding(
            start = ClassicTabsStart,
            end = FabEndMargin + FabSize + ClassicTabsGap,
        )

        BottomBarStyle.ISLAND -> Modifier.padding(
            start = IslandInset,
            top = IslandInset,
            end = IslandInset + FabSize + IslandInset,
            bottom = IslandInset,
        )
    }

    Column(modifier) {
        if (style == BottomBarStyle.CLASSIC) {
            Spacer(Modifier.fillMaxWidth().height(ClassicHairline).background(fill))
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(BarHeight).then(tabModifier)
                // As Modifier.alpha does: clipped to the tabs while they fade.
                .graphicsLayer {
                    alpha = contentAlpha()
                    clip = alpha < 1f
                },
            content = if (style == BottomBarStyle.ISLAND) { { IslandTabs(tabs) } } else tabs,
        )
    }
}

@Composable
@ReadOnlyComposable
private fun BottomBarStyle.barBackground(): Color = when (this) {
    BottomBarStyle.PILL, BottomBarStyle.ISLAND -> MaterialTheme.colorScheme.background
    BottomBarStyle.CLASSIC -> MaterialTheme.colorScheme.surface
}

/**
 * Home's bar in [style], as the settings show it to choose: its tabs and its + as the bar draws
 * them, there to look at, not to tap. The island floats on the page with its margins around it.
 */
@Composable
fun BottomBarStylePreview(style: BottomBarStyle, modifier: Modifier = Modifier) {
    val island = style == BottomBarStyle.ISLAND
    val margins = if (island) Modifier.padding(horizontal = BlockMargin, vertical = IslandInset) else Modifier
    Box(modifier.fillMaxWidth().background(style.barBackground())) {
        if (island) Island(Modifier.matchParentSize().then(margins))
        TabsBottomBarLayout(style = style, modifier = Modifier.fillMaxWidth().then(margins)) {
            MainBottomBarTabs(tab = MainTab.HOME, style = style)
        }
        BottomBarAddIcon(
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = style.fabEndMargin(), bottom = style.fabBottomMargin())
                .size(FabSize),
            backgroundColor = MainTab.HOME.bottomBarColor,
            shape = style.fabShape(),
        )
    }
}

/**
 * A tab of [TabsBottomBar]: its icon, at its own size or at [iconSize], and its name beside it,
 * unless [showName] is false, when TalkBack still reads it. Selected, they take [selectedColor],
 * with a mark along the bar's top edge above them in the classic [style]. On the island, selected,
 * they sit in a block of its tint, the name shown there too, and take what reads on it
 * ([IslandTab]). Chosen, they fade to it as the page changes, in 200 ms, and the icon pops; the
 * tab left fades back. Without [onClick], as in a sample of the bar, it can't be tapped and
 * TalkBack skips it.
 */
@Composable
fun RowScope.BottomBarTab(
    @DrawableRes icon: Int,
    name: String,
    selected: Boolean,
    selectedColor: Color,
    modifier: Modifier = Modifier,
    showName: Boolean = true,
    iconSize: Dp = Dp.Unspecified,
    style: BottomBarStyle = AppBottomBar.style,
    onClick: (() -> Unit)?,
) {
    val tinted = selectedColor.tinted(MaterialTheme.colorScheme.surface)
    val selectedContent = if (style == BottomBarStyle.ISLAND) tinted.content else selectedColor
    val content by animateColorAsState(
        targetValue = if (selected) selectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = appearTween(),
        label = "tab_content",
    )
    val mark = animateFloatAsState(if (selected) 1f else 0f, appearTween(), label = "tab_mark")
    val pop = rememberPop(selected)
    val interaction = if (onClick == null) {
        Modifier
    } else {
        Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick).testTag(name.lowercase())
    }
    if (style == BottomBarStyle.ISLAND) {
        val nameShown = showName || selected
        IslandTab(
            icon = icon,
            name = name,
            showName = showName,
            iconSize = iconSize,
            fill = tinted.fill,
            contentColor = content,
            selected = mark,
            pop = pop,
            iconDescription = name.takeIf { !nameShown && onClick != null },
            nameRead = nameShown && onClick != null,
            modifier = modifier.clip(nestedShape(IslandInset)).then(interaction),
        )
        return
    }
    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .then(interaction),
        contentAlignment = Alignment.Center,
    ) {
        if (style == BottomBarStyle.CLASSIC) {
            Spacer(
                Modifier.align(Alignment.TopCenter)
                    .size(width = MarkWidth, height = MarkHeight)
                    .graphicsLayer { alpha = mark.value }
                    .background(selectedColor, RoundedCornerShape(bottomStart = MarkHeight, bottomEnd = MarkHeight)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NivyIcon(
                modifier = (if (iconSize.isSpecified) Modifier.size(iconSize) else Modifier)
                    // Read as it's drawn: the pop doesn't recompose the tab.
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    },
                icon = icon,
                tint = content,
                contentDescription = name.takeIf { !showName && onClick != null },
            )
            if (showName) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = name,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = content,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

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
 * What the + button ([BottomBarFab]) opens over [TabsBottomBar], [shown] from 0, closed, to 1,
 * open. A panel along the bottom edge, as tall as the menu, turns solid as it comes, and then
 * [above] fades in on it over the bar, as Home's more menu does. The [buttons]
 * ([BottomBarMenuButton]) come out from behind the +, level with it, and unfold to its left, the
 * first ahead and on top, until they share the bar's width: nothing of them shows right of the
 * +'s middle. Taps on the panel don't reach what's behind it. On the island, the island itself
 * grows into the panel ([IslandBottomBarMenu]).
 *
 * [modifier] is the panel's.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMenu(
    shown: () -> Float,
    above: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
) {
    if (AppBottomBar.style == BottomBarStyle.ISLAND) {
        IslandBottomBarMenu(shown = shown, above = above, modifier = modifier, buttons = buttons)
        return
    }
    // [shown] is read while drawing and placing, not in composition. The panel doesn't move: coming
    // up from the bottom edge, it carried [above] behind the buttons as they unfolded.
    val panelColor = MaterialTheme.colorScheme.surface
    Column(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .zIndex(MenuZIndex)
            .drawBehind {
                drawOutline(
                    outline = ShapeTop.createOutline(size, layoutDirection, this),
                    color = panelColor,
                    alpha = (shown() / PanelSolidAt).coerceIn(0f, 1f),
                )
            }
            .consumeClicks(rememberInteractionSource())
            .navigationBarsPadding()
            .padding(start = BlockMargin, top = BlockMargin, end = BlockMargin, bottom = FabInset)
            .graphicsLayer { alpha = aboveAlpha(shown()) }
    ) {
        above()

        // The buttons' place, level with the +.
        Spacer(Modifier.height(MenuGap + MenuButtonHeight))
    }

    UnfoldingButtons(
        shown = shown,
        spacing = MenuGap,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .zIndex(MenuZIndex)
            .navigationBarsPadding()
            // Up to the +'s middle, level with it: as tall as it, the bar's inset below.
            .padding(start = BlockMargin, end = FabEndMargin + MenuButtonHeight / 2, bottom = FabInset)
            .fillMaxWidth()
            .height(MenuButtonHeight),
        buttons = buttons,
    )
}

// How much of what's above the menu's buttons shows: nothing until its panel is solid.
internal fun aboveAlpha(shown: Float) = ((shown - PanelSolidAt) / (1f - PanelSolidAt)).coerceIn(0f, 1f)

// The menu's [buttons], [shown] of the way out from behind the + to their places: from this
// layout's end, the +'s middle, to sharing its width up to [spacing] before the +, [spacing] apart.
@Composable
internal fun UnfoldingButtons(
    shown: () -> Float,
    spacing: Dp,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
) {
    Layout(
        content = buttons,
        modifier = modifier.clipToBounds(),
    ) { measurables, constraints ->
        // From the +'s middle, at this layout's end, to their places across the bar.
        val from = constraints.maxWidth
        val gap = spacing.roundToPx()
        val buttonsWidth = from - gap - (MenuButtonHeight / 2).roundToPx()
        val width = (buttonsWidth - gap * (measurables.size - 1)) / measurables.size
        val placeables = measurables.map { it.measure(Constraints.fixed(width, constraints.maxHeight)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val fraction = shown()
            placeables.forEachIndexed { index, placeable ->
                val to = index * (width + gap)
                placeable.place(
                    x = (from + (to - from) * fraction).roundToInt(),
                    y = 0,
                    zIndex = -index.toFloat()
                )
            }
        }
    }
}

/** A button of [BottomBarMenu]: its icon over its name, on [color], with the blocks' corners. */
@Composable
fun BottomBarMenuButton(
    @DrawableRes icon: Int,
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val content = readableTint(color, White)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(color)
            .clickable(onClick = onClick, role = Role.Button),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NivyIcon(icon = icon, tint = content)

        Text(
            text = name,
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium.copy(
                color = content,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

/**
 * A short message over [TabsBottomBar], as wide as the screen's blocks, a little above the bar,
 * with [action] at its end, as Undo: the theme's text color, with the
 * page's on it, so it stands out from what scrolls under it. It fades in as it turns [visible] and
 * out after; while it shows, taps on it don't reach what's behind.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMessage(
    visible: Boolean,
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = appearTween(),
        label = "bottom_bar_message",
    )
    if (!visible && shown == 0f) return
    val shape = MaterialTheme.shapes.medium
    // Above the bar's top edge: the classic bar's is its hairline, the island's above its margin.
    val barHeight = when (AppBottomBar.style) {
        BottomBarStyle.PILL -> BarHeight
        BottomBarStyle.CLASSIC -> BarHeight + ClassicHairline
        BottomBarStyle.ISLAND -> IslandInset + BarHeight
    }
    Row(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .zIndex(MenuZIndex)
            .graphicsLayer { alpha = shown }
            .navigationBarsPadding()
            .padding(start = BlockMargin, end = BlockMargin, bottom = barHeight + BarGap)
            .fillMaxWidth()
            .height(MessageHeight)
            .shadow(MessageElevation, shape)
            .background(MaterialTheme.colorScheme.onSurface, shape)
            .consumeClicks(rememberInteractionSource())
            .padding(start = BlockMargin, end = MessageInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = text,
            maxLines = 2,
            style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.surface),
        )
        Spacer(Modifier.width(MessageInset))
        // Inside the message, by its end: its corners less the inset, parallel to them.
        Text(
            modifier = Modifier
                .clip(nestedShape(MessageInset))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onAction, role = Role.Button)
                .padding(horizontal = BlockMargin, vertical = 12.dp),
            text = action,
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

// The message is a little lower than the bar; its action sits this far in from its end.
private val MessageHeight = 56.dp
private val MessageInset = 8.dp

/**
 * The + button at the end of [TabsBottomBar]'s row, with the blocks' corners, or on the island
 * nested 8 dp inside it, which TalkBack reads as [contentDescription]. It stays as it is while
 * [BottomBarMenu] opens, its buttons coming out from behind it, level with it. [iconRotation]
 * turns the + alone, into an x say; it's read as the button is drawn, so animating it doesn't
 * recompose it. The + is [contentColor], by default what's readable on [backgroundColor]: fading
 * the button between colors, fade it to what's readable on where it's going, or it would flip from
 * light to dark partway.
 */
@Composable
fun BottomBarFab(
    backgroundColor: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentColor: Color = readableTint(backgroundColor, White),
    iconRotation: () -> Float = { 0f },
    onClick: () -> Unit,
) {
    val screenSize = LocalScreenSize.current
    val navigationBar = navigationBarInset()
    val style = AppBottomBar.style
    BottomBarAddIcon(
        modifier = Modifier
            // At the bar's end, above the navigation bar, as far from the bar's top as its bottom.
            .layout { measurable, _ ->
                val size = FabSize.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(size, size))
                layout(size, size) {
                    placeable.place(
                        x = screenSize.width - style.fabEndMargin().roundToPx() - size,
                        y = screenSize.height - navigationBar - style.fabBottomMargin().roundToPx() - size,
                    )
                }
            }
            .zIndex(FabZIndex)
            .then(modifier),
        backgroundColor = backgroundColor,
        shape = style.fabShape(),
        contentColor = contentColor,
        contentDescription = contentDescription,
        iconRotation = iconRotation,
        onClick = onClick,
    )
}

// The + button as the bar draws it, in [shape], the + readable on [backgroundColor]. Without
// [onClick], as in a sample of the bar, it's a picture: it can't be tapped.
@Composable
private fun BottomBarAddIcon(
    backgroundColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentColor: Color = readableTint(backgroundColor, White),
    contentDescription: String? = null,
    iconRotation: () -> Float = { 0f },
    onClick: (() -> Unit)? = null,
) {
    val interaction = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick, role = Role.Button)
    NivyIcon(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .then(interaction)
            .padding(FabIconPadding)
            .graphicsLayer { rotationZ = iconRotation() },
        icon = R.drawable.ic_add,
        tint = contentColor,
        contentDescription = contentDescription
    )
}

// The + fills its button but for this margin, as a round button's icon does.
private val FabIconPadding = 12.dp
