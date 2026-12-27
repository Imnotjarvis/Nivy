package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.rememberInteractionSource

// The message over the bottom bar, in a file of its own: TabsBottomBar.kt holds the bar, its tabs
// and its +, BottomBarMenu.kt the menu its + opens.

// How far over the phone's navigation bar the message is, the same on every page: above the bar in either
// style, and clear of a page's main action, which grows with large text. Then how far over the keyboard, or
// over what a page has of its own at its foot ([PageFoot]).
private val AboveBar = 92.dp
private val JustOver = 12.dp

// Its shadow, which the menus' panels and the box of Insights' question have too.
val MessageElevation = 8.dp

/**
 * A short message over [TabsBottomBar], as wide as the screen's blocks, a little above the bar, with
 * [action] at its end, as Undo: the theme's text color, with the page's on it, so it stands out from
 * what scrolls under it. A page without the bar has it in the same place, clear of its main action,
 * and with the keyboard open it's a little above the keyboard. On a page with something of its own at its
 * [foot], which goes up with the keyboard, it's a little above that. It's as tall as its [text] needs: a
 * long name goes on more lines. It fades in as it turns [visible], TalkBack reading it out, and out after;
 * while it shows, taps on it don't reach what's behind.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMessage(
    visible: Boolean,
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    foot: PageFoot? = null,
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
            .windowInsetsPadding(messageInsets(foot?.height))
            .padding(horizontal = BlockMargin)
            .fillMaxWidth()
            .heightIn(min = MessageHeight)
            .shadow(MessageElevation, shape)
            .background(MaterialTheme.colorScheme.onSurface, shape)
            .consumeClicks(rememberInteractionSource())
            .padding(start = BlockMargin, end = MessageInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier
                .weight(1f)
                // Over and under a long one; one of a line or two leaves more by itself.
                .padding(vertical = MessageInset)
                .semantics { liveRegion = LiveRegionMode.Polite },
            text = text,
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

// What the message keeps clear of, on a page with a [foot] as tall as that, or with none.
@Composable
private fun messageInsets(foot: Dp?): WindowInsets = if (foot != null) {
    WindowInsets.navigationBars.union(WindowInsets.ime).add(WindowInsets(bottom = foot + JustOver))
} else {
    WindowInsets.navigationBars.add(WindowInsets(bottom = AboveBar))
        .union(WindowInsets.ime.add(WindowInsets(bottom = JustOver)))
}

// The message is a little lower than the bar; its action sits this far in from its end.
private val MessageHeight = 56.dp
private val MessageInset = 8.dp
