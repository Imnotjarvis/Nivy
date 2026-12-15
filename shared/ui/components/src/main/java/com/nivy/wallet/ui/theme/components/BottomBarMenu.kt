package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource

// The menu the main screen's + opens over the bottom bar, in a file of its own: TabsBottomBar.kt
// holds the bar, its tabs and its +.

/**
 * What the + button ([BottomBarFab]) opens over [TabsBottomBar], [shown] from 0, closed, to 1,
 * open: a panel of rows ([BottomBarMenuRow]) as wide as its widest one, its bottom on the bar's top
 * and its end on the bar's: the pill's end, or the classic +'s. It's never wider than the screen
 * less the bar's side margin each side, where a long name wraps, and its top stays 16 dp below the
 * status bar: past that, its rows scroll inside it. Taps on it don't reach what's behind it.
 *
 * It grows out of its bottom end corner, from 60% of its size, turning solid over the first quarter
 * of the way, its fill, edge and shadow together; then its rows fade in. Closing, it does the same
 * backwards. At 0, nothing of it is drawn or there to tap. [shown] is read as it's drawn, so
 * animating it doesn't recompose it.
 *
 * [modifier] is the panel's.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMenu(
    shown: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val open by remember(shown) { derivedStateOf { shown() > 0f } }
    if (!open) return
    val margin = when (AppBottomBar.style) {
        BottomBarStyle.PILL -> pillSideMargin(maxWidth)
        BottomBarStyle.CLASSIC -> FabEndMargin
    }
    val shape = MaterialTheme.shapes.medium
    val elevation = with(LocalDensity.current) { MessageElevation.toPx() }
    // It grows out of its corner by the +: its bottom right, or its bottom left right to left.
    val corner = when (LocalLayoutDirection.current) {
        LayoutDirection.Ltr -> TransformOrigin(1f, 1f)
        LayoutDirection.Rtl -> TransformOrigin(0f, 1f)
    }
    Column(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .zIndex(MenuZIndex)
            .navigationBarsPadding()
            .statusBarsPadding()
            .padding(start = margin, top = MenuTopMargin, end = margin, bottom = BarHeight)
            .then(modifier)
            .width(IntrinsicSize.Max)
            .graphicsLayer {
                val fraction = shown()
                val solid = (fraction / PanelSolidAt).coerceIn(0f, 1f)
                val scale = MenuStartScale + (1f - MenuStartScale) * fraction
                scaleX = scale
                scaleY = scale
                transformOrigin = corner
                alpha = solid
                shadowElevation = elevation * solid
                this.shape = shape
                clip = true
            }
            .background(MaterialTheme.colorScheme.surface)
            .border(FloatingBlockEdge, MaterialTheme.colorScheme.surfaceVariant, shape)
            .consumeClicks(rememberInteractionSource())
            .graphicsLayer { alpha = rowsAlpha(shown()) }
            .verticalScroll(rememberScrollState())
            .padding(vertical = MenuPadding),
        content = content,
    )
}

// How much of the menu's rows shows: nothing until its panel is solid.
private fun rowsAlpha(shown: Float) = ((shown - PanelSolidAt) / (1f - PanelSolidAt)).coerceIn(0f, 1f)

// The menu's size as it starts to grow, of its whole size; its room under the status bar; its room
// above its first row and under its last.
private const val MenuStartScale = 0.6f
private val MenuTopMargin = 16.dp
private val MenuPadding = 8.dp

/**
 * A way to add in [BottomBarMenu]: [icon] in [iconTint], then [name] in the text's color, 48 dp tall
 * at least, a button to TalkBack. A name too long for the menu wraps.
 */
@Composable
fun BottomBarMenuRow(
    @DrawableRes icon: Int,
    name: String,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NivyIcon(modifier = Modifier.size(24.dp), icon = icon, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Text(
            modifier = Modifier.weight(1f, fill = false),
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
}
