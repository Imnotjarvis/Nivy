package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource

// The message over the bottom bar, in a file of its own: TabsBottomBar.kt holds the bar, its tabs,
// its menu and its +.

// Above the bar, the message.
private val BarGap = 12.dp

// Its shadow, which the island has too.
internal val MessageElevation = 8.dp

/**
 * A short message over [TabsBottomBar], as wide as the screen's blocks, a little above the bar,
 * with [action] at its end, as Undo: the theme's text color, with the
 * page's on it, so it stands out from what scrolls under it. It fades in as it turns [visible] and
 * out after; while it shows, taps on it don't reach what's behind. As [hiddenFraction] hides the
 * bar, it slides down with it, as far, keeping its gap, but not into the navigation bar, where Undo
 * would be under the system's buttons: there it stops.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMessage(
    visible: Boolean,
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    hiddenFraction: () -> Float = { 0f },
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
    val distance = hidingDistance()
    val lowest = distance - WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Row(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .zIndex(MenuZIndex)
            .graphicsLayer {
                alpha = shown
                translationY = minOf(distance * hiddenFraction(), lowest)
            }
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
