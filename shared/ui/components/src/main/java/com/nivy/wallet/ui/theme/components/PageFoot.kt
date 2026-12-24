package com.nivy.wallet.ui.theme.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * What a page has of its own at its foot, over the phone's navigation bar and going up with the keyboard,
 * as Insights has the box its question is typed in: the message over the page ([BottomBarMessage]) stands
 * just over it. Its [height] is how far its top is over the navigation bar, or over the keyboard; null on a
 * page with nothing there, as most are.
 */
@Stable
class PageFoot {
    var height: Dp? by mutableStateOf(null)
        internal set
}

/**
 * Makes this what the page has at its [foot], [above] the navigation bar or the keyboard by as much as the
 * page keeps it, for as long as it's there.
 */
fun Modifier.pageFoot(foot: PageFoot, above: Dp = 0.dp): Modifier = this then PageFootElement(foot, above)

private data class PageFootElement(
    private val foot: PageFoot,
    private val above: Dp,
) : ModifierNodeElement<PageFootNode>() {
    override fun create() = PageFootNode(foot, above)

    // Measured again after, the node tells the foot its height itself.
    override fun update(node: PageFootNode) {
        if (node.foot !== foot) node.foot.height = null
        node.foot = foot
        node.above = above
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageFoot"
        properties["foot"] = foot
        properties["above"] = above
    }
}

private class PageFootNode(var foot: PageFoot, var above: Dp) : Modifier.Node(), LayoutAwareModifierNode {
    override fun onRemeasured(size: IntSize) {
        foot.height = above + with(requireDensity()) { size.height.toDp() }
    }

    override fun onDetach() {
        foot.height = null
    }
}
