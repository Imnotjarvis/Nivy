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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.shapes.nestedRadius
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.utils.LocalScreenSize
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.navigationBarInset
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import kotlin.math.roundToInt

// The bottom bar of the main screen and of Loans, in one place so the two look the same, and the
// menu the main screen's + opens over it.

// How tall the bar's tabs are, above the phone's navigation bar; the + button at its end is a
// square inside it, as tall as the add menu's buttons, as far from the bar's top as its bottom.
private val BarHeight = 80.dp
private val FabSize = 64.dp
private val FabInset = (BarHeight - FabSize) / 2
private val FabEndMargin = 16.dp

// A hairline along the bar's top: on the light theme, the bar and the page are nearly one white.
private val Hairline = 1.dp

// The tabs start this far in, and stop this far before the + button.
private val TabsStart = 8.dp
private val TabsGap = 8.dp

// The screen's blocks' margin from its edges, which the add menu and the message keep.
private val BlockMargin = 16.dp

// The add menu's buttons, their icon over their name, are as tall as the +, with this gap between
// them and above them; the + rises level with them and takes their corners as they come out from
// behind it.
private val MenuButtonHeight = FabSize
private val MenuGap = 12.dp

// Above the bar, the message.
private val BarGap = 12.dp

// The selected tab's mark, along the bar's top edge above it.
private val MarkWidth = 36.dp
private val MarkHeight = 4.dp

private val MessageElevation = 8.dp

// Above the screen's content and the bar.
private const val FabZIndex = 200f

// Above what the screen puts over its content, like a dim, and under the + button.
private const val MenuZIndex = 150f

/**
 * The bar along the bottom edge, docked: as wide as the screen, under a hairline, on down under
 * the phone's navigation bar. Its [tabs] share its row, all but the room the + button
 * ([BottomBarFab]) takes at its end. Taps on the bar don't reach what's behind it.
 *
 * [contentAlpha] fades the tabs, not the bar. It's read as they're drawn, so animating it
 * doesn't recompose the bar.
 */
@Composable
fun BoxWithConstraintsScope.TabsBottomBar(
    tabs: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
) {
    Column(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .consumeClicks(rememberInteractionSource())
            .navigationBarsPadding()
    ) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(Hairline)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .padding(start = TabsStart, end = FabEndMargin + FabSize + TabsGap)
                // As Modifier.alpha does: clipped to the tabs while they fade.
                .graphicsLayer {
                    alpha = contentAlpha()
                    clip = alpha < 1f
                },
        ) {
            tabs()
        }
    }
}

/**
 * A tab of [TabsBottomBar]: its icon, at its own size or at [iconSize], and its name beside it,
 * unless [showName] is false, when TalkBack still reads it.
 * Selected, they take [selectedColor], with a short mark along the bar's top edge above them.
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
    onClick: () -> Unit,
) {
    val content = if (selected) selectedColor else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag(name.lowercase()),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Spacer(
                Modifier
                    .align(Alignment.TopCenter)
                    .size(width = MarkWidth, height = MarkHeight)
                    .background(selectedColor, RoundedCornerShape(bottomStart = MarkHeight, bottomEnd = MarkHeight))
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NivyIcon(
                modifier = if (iconSize.isSpecified) Modifier.size(iconSize) else Modifier,
                icon = icon,
                tint = content,
                contentDescription = name.takeUnless { showName },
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

/**
 * What the + button ([BottomBarFab]) opens over [TabsBottomBar], [shown] from 0, closed, to 1,
 * open. A panel along the bottom edge, as tall as the menu, turns solid as it comes, and then
 * [above] fades in on it over the bar, as Home's more menu does. The [buttons]
 * ([BottomBarMenuButton]) come out from behind the +, which rises level with them as they do
 * ([BottomBarFab]'s open), and unfold to its left, the first ahead and on top, until they share
 * the bar's width: nothing of them shows right of the +'s middle. Taps on the panel don't reach
 * what's behind it.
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
            .padding(BlockMargin)
            .graphicsLayer { alpha = ((shown() - PanelSolidAt) / (1f - PanelSolidAt)).coerceIn(0f, 1f) }
    ) {
        above()

        // The buttons' place.
        Spacer(Modifier.height(MenuGap + MenuButtonHeight))
    }

    Layout(
        content = buttons,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .zIndex(MenuZIndex)
            .navigationBarsPadding()
            // Up to the open +'s middle, as tall as the buttons and their margin below them.
            .padding(start = BlockMargin, end = FabEndMargin + MenuButtonHeight / 2)
            .fillMaxWidth()
            .height(BlockMargin + MenuButtonHeight)
            .clipToBounds()
    ) { measurables, constraints ->
        // As tall as the + and level with it, as it rises from the bar's inset to their margin;
        // from its middle, at this layout's end, to their places across the bar.
        val fraction = shown()
        val height = MenuButtonHeight.roundToPx()
        val bottom = lerp(FabInset, BlockMargin, fraction).roundToPx()
        val from = constraints.maxWidth
        val gap = MenuGap.roundToPx()
        val buttonsWidth = from - gap - (MenuButtonHeight / 2).roundToPx()
        val width = (buttonsWidth - gap * (measurables.size - 1)) / measurables.size
        val placeables = measurables.map { it.measure(Constraints.fixed(width, height)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val to = index * (width + gap)
                placeable.place(
                    x = (from + (to - from) * fraction).roundToInt(),
                    y = constraints.maxHeight - bottom - height,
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
    Row(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .zIndex(MenuZIndex)
            .graphicsLayer { alpha = shown }
            .navigationBarsPadding()
            .padding(start = BlockMargin, end = BlockMargin, bottom = Hairline + BarHeight + BarGap)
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
 * The + button at the end of [TabsBottomBar]'s row, with the corners of a block inside it, which
 * TalkBack reads as [contentDescription]. As [open] goes from 0 to 1, with [BottomBarMenu]'s
 * shown, it rises level with the menu's buttons and takes their corners, so that they come out
 * from behind it. [iconRotation] turns the + alone, into an x say. Both are read as the
 * button is laid out and drawn, so animating them doesn't recompose it.
 */
@Composable
fun BottomBarFab(
    backgroundColor: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    open: () -> Float = { 0f },
    iconRotation: () -> Float = { 0f },
    onClick: () -> Unit,
) {
    val screenSize = LocalScreenSize.current
    val navigationBar = navigationBarInset()
    val barRadius = nestedRadius(FabInset)
    val menuRadius = AppCornerRadius.value
    NivyIcon(
        modifier = Modifier
            // At the bar's end, above the navigation bar: in the bar's row, or as the menu's
            // buttons, their margin below it.
            .layout { measurable, _ ->
                val size = FabSize.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(size, size))
                layout(size, size) {
                    val bottom = lerp(FabInset, BlockMargin, open()).roundToPx()
                    placeable.place(
                        x = screenSize.width - FabEndMargin.roundToPx() - size,
                        y = screenSize.height - navigationBar - bottom - size,
                    )
                }
            }
            .zIndex(FabZIndex)
            .then(modifier)
            .graphicsLayer {
                shape = RoundedCornerShape(lerp(barRadius, menuRadius, open()))
                clip = true
            }
            .background(backgroundColor)
            .clickable(onClick = onClick, role = Role.Button)
            .padding(FabIconPadding)
            .graphicsLayer { rotationZ = iconRotation() },
        icon = R.drawable.ic_add,
        tint = readableTint(backgroundColor, White),
        contentDescription = contentDescription
    )
}

// The + fills its button but for this margin, as a round button's icon does.
private val FabIconPadding = 12.dp
