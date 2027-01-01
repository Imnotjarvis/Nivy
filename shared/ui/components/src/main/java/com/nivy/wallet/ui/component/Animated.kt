package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.design.system.motion.appearTween
import com.nivy.design.utils.thenIf

/**
 * [content], fading in as its item is added, fading out as it's removed and sliding to its new place
 * when what's above it changes, unless it never [moves]. In a column, as the list lays out an item's
 * own children: a spacer and what's under it move as one.
 */
@Composable
fun LazyItemScope.Animated(modifier: Modifier = Modifier, moves: Boolean = true, content: @Composable () -> Unit) {
    Column(
        modifier.thenIf(moves) {
            animateItem(fadeInSpec = appearTween(), placementSpec = appearTween(), fadeOutSpec = appearTween())
        }
    ) {
        content()
    }
}
