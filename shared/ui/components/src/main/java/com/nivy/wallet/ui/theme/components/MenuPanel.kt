package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.design.system.glass.glassOverlay
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.blockTouches
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.thenIf

// The panel a menu opens in, and its rows, in a file of their own: the add menu the main screen's +
// opens (BottomBarMenu.kt) and Home's quick access are the same panel, each placed its own way.

/**
 * A menu's panel in [corner] of the box it's in, [shown] from 0, closed, to 1, open, and placed
 * there by [modifier], its room from the box's edges: rows ([MenuRow]) on the surface's color,
 * inside the floating blocks' edge, with the message's shadow and the blocks' corners. It's as wide
 * as its widest row, but no wider than its room, where a long name wraps; taller than its room, its
 * rows scroll inside it. Taps on it don't reach what's behind it.
 *
 * It grows out of [corner], mirrored right to left, from 60% of its size, turning solid over the
 * first quarter of the way, its fill, edge and shadow together; then its rows fade in. Closing, no
 * longer [open], it does the same backwards and takes no touches, as a dialog: the second of two
 * quick taps would do its row's action again. At 0, nothing of it is drawn or there to tap. [shown]
 * is read as it's drawn, so animating it doesn't recompose it.
 */
@Composable
fun BoxScope.MenuPanel(
    shown: () -> Float,
    open: Boolean,
    corner: Alignment,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Under glass it blurs the screen under it, which draws it over everything else (glassOverlay).
    val drawn by remember(shown) { derivedStateOf { shown() > 0f } }
    if (!drawn) return
    val shape = MaterialTheme.shapes.medium
    val elevation = with(LocalDensity.current) { MessageElevation.toPx() }
    val origin = growthOrigin(corner, LocalLayoutDirection.current)
    Column(
        modifier = Modifier
            .align(corner)
            .then(modifier)
            .width(IntrinsicSize.Max)
            .glassOverlay(MenuZIndex)
            .graphicsLayer {
                val fraction = shown()
                val solid = (fraction / PanelSolidAt).coerceIn(0f, 1f)
                val scale = MenuStartScale + (1f - MenuStartScale) * fraction
                scaleX = scale
                scaleY = scale
                transformOrigin = origin
                alpha = solid
                shadowElevation = elevation * solid
                this.shape = shape
                clip = true
            }
            .glassPane(MaterialTheme.colorScheme.surface, shape, moving = { shown() })
            .outline(FloatingBlockEdge, MaterialTheme.colorScheme.surfaceVariant, shape)
            .thenIf(!open) { blockTouches() }
            .consumeClicks(rememberInteractionSource())
            .graphicsLayer { alpha = rowsAlpha(shown()) }
            .verticalScroll(rememberScrollState())
            .padding(vertical = MenuPadding),
        content = content,
    )
}

/**
 * Where a panel in [corner] of its box grows from, laid out [direction]: that corner of its own, as
 * fractions of its width and height. The bottom end is the bottom right, or the bottom left right
 * to left.
 */
internal fun growthOrigin(corner: Alignment, direction: LayoutDirection): TransformOrigin {
    val at = corner.align(IntSize.Zero, IntSize(2, 2), direction)
    return TransformOrigin(at.x / 2f, at.y / 2f)
}

// How much of the menu's rows shows: nothing until its panel is solid.
private fun rowsAlpha(shown: Float) = ((shown - PanelSolidAt) / (1f - PanelSolidAt)).coerceIn(0f, 1f)

// The menu's size as it starts to grow, of its whole size; its room above its first row and under
// its last.
private const val MenuStartScale = 0.6f
private val MenuPadding = 8.dp

/**
 * A row of a [MenuPanel], a way to add or a place to go: [icon] in [iconTint], then [name] in the
 * text's color, 48 dp tall at least, a button to TalkBack. A name too long for the menu wraps.
 */
@Composable
fun MenuRow(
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
        NivyIcon(modifier = Modifier.size(24.dp), icon = icon, size = IconSize.Large, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Text(
            modifier = Modifier.weight(1f, fill = false),
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
}
