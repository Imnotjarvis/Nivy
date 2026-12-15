package com.nivy.main

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.ui.testing.PxPerDp

/** A node's place on the screen and its size, in dp, as laid out: whole, even where the screen's edge cuts it. */
internal class Placed(val left: Double, val top: Double, val width: Double, val height: Double) {
    val right get() = left + width
    val bottom get() = top + height
    val middle get() = left + width / 2
}

/** Where [node] is laid out. */
internal fun placed(node: SemanticsNode) = Placed(
    left = node.positionInRoot.x / PxPerDp,
    top = node.positionInRoot.y / PxPerDp,
    width = node.size.width / PxPerDp,
    height = node.size.height / PxPerDp,
)

/** The nodes tagged on the screen, by their tags, as laid out. */
internal fun RootForTest.tagged(): Map<String, Placed> =
    semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.let { tag -> tag to placed(node) }
    }.toMap()

/** The +'s tag, on its slot. */
internal const val PlusTag = "fab_add"
