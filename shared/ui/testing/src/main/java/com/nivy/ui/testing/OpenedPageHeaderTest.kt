package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Rule

/**
 * A test that a page opened from another has its header where every page has it ([assertHeader]), as
 * the page lays it out: [assertPageHeader] measures one as it's drawn.
 */
abstract class OpenedPageHeaderTest {
    private lateinit var root: RootForTest
    private var arrow: Rect? = null
    private var title: Rect? = null

    @get:Rule
    val paparazzi = measuringPaparazzi {
        val nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        arrow = nodes.singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "toolbar_back" }?.place()
        title = nodes.firstOrNull { SemanticsProperties.Heading in it.config }?.place()
    }

    /**
     * Asserts that [page] has the arrow that leaves it 24 dp from its start and 20 dp below the status
     * bar, which isn't drawn here, 48 dp across; and, unless the page has its name elsewhere
     * ([hasTitle]), as an account's has on its color, its title 16 dp after the arrow and centered on it.
     */
    protected fun assertHeader(hasTitle: Boolean = true, page: @Composable () -> Unit) {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            page()
        }

        assertEquals("the arrow (dp)", Arrow, arrow)
        if (hasTitle) {
            val name = checkNotNull(title) { "the title" }
            assertEquals("the title's start (dp)", TitleStart, name.left)
            assertEquals("the title's middle (dp)", Arrow.center.y, name.center.y, HalfPixel)
        }
    }

    // Where it is, in dp.
    private fun SemanticsNode.place() = Rect(positionInRoot / PxPerDp.toFloat(), size.toSize() / PxPerDp.toFloat())

    private companion object {
        // In dp: the arrow, and the title's start 16 after it.
        val Arrow = Rect(left = 24f, top = 20f, right = 72f, bottom = 68f)
        const val TitleStart = 88f

        // An odd number of pixels can't be centered on an even one.
        const val HalfPixel = 0.15f
    }
}
