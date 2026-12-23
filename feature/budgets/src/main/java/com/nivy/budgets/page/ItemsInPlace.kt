package com.nivy.budgets.page

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.appearTween

/**
 * This list, each item it's given a part of its own that draws [change]: one that stays as the content
 * changes, but at another place, goes there as the parts over it change, one picture into the other, rather
 * than sliding across them. One that comes or goes with the content does so where it is. Within the same
 * content each fades in and out, and the others slide to their new places. None of it moves unless it [moves].
 */
internal fun LazyListScope.inPlace(change: ChangingContent<*>, moves: Boolean): LazyListScope {
    val list = this
    return object : LazyListScope by list {
        override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) =
            list.item(key, contentType) { InPlace(change, moving(change, moves)) { content() } }

        override fun items(
            count: Int,
            key: ((index: Int) -> Any)?,
            contentType: (index: Int) -> Any?,
            itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
        ) = list.items(count, key, contentType) { index ->
            InPlace(change, moving(change, moves)) { itemContent(index) }
        }
    }
}

// One that comes with other content fades in as a part of the change.
private fun LazyItemScope.moving(change: ChangingContent<*>, moves: Boolean): Modifier = when {
    !moves -> Modifier
    change.changing -> Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = appearTween())
    else -> Modifier.animateItem(appearTween(), appearTween(), appearTween())
}
