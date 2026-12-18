package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.HeaderSide
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertMainScreenHeader
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * Home's header: its menu button where the tabs' headers have theirs, but at the row's start; the
 * month at the row's end, 24 dp from the screen's edge, centered on the button. Both scroll away.
 */
@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
class HomeHeaderLayoutTest {
    private var frame: BufferedImage? = null
    private var root: RootForTest? = null
    private var menuTop: Double? = null
    private var month: Bounds? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        val nodes = root?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = true)
        menuTop = nodes
            ?.singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "home_more_menu_button" }
            ?.let { it.positionInRoot.y / PxPerDp }
        month = nodes
            ?.singleOrNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == Month } == true }
            ?.let { node ->
                Bounds(
                    left = node.positionInRoot.x / PxPerDp,
                    top = node.positionInRoot.y / PxPerDp,
                    right = (node.positionInRoot.x + node.size.width) / PxPerDp,
                    bottom = (node.positionInRoot.y + node.size.height) / PxPerDp,
                )
            }
    }

    @Test
    fun `the menu button lines up with the tabs' buttons, at the row's start`() {
        // when
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    MoreMenu(expanded = false, setExpanded = {})
                }
            }
        }

        // then
        frame!!.assertMainScreenHeader(hasTitle = false, buttonSide = HeaderSide.Start)
    }

    @Test
    fun `the month sits at the row's end, centered on the button`() {
        // when
        val image = home()

        // then
        val chip = checkNotNull(month) { "the month" }
        val screen = image.width / PxPerDp
        assertEquals("the month's room to the end edge (dp)", PageMargin, screen - chip.right, Tolerance)
        assertEquals("the month's middle, the button's (dp)", ButtonMiddle, (chip.top + chip.bottom) / 2, Tolerance)
        assertTrue("the month, clear of the button: ${chip.left} dp", chip.left >= PageMargin + ButtonSize)
    }

    @Test
    fun `the menu and month follow the list together and leave the screen`() {
        home()
        val button = checkNotNull(menuTop)
        val chip = checkNotNull(month).top

        home(offset = (12 * PxPerDp).toInt())
        assertEquals(button - 12, checkNotNull(menuTop), Tolerance)
        assertEquals(chip - 12, checkNotNull(month).top, Tolerance)

        home(index = 1)
        assertTrue(menuTop == null && month == null)
    }

    private fun home(index: Int = 0, offset: Int = 0): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
                root = LocalView.current as RootForTest
                HomeUi(
                    uiState = ScrollableHome,
                    onEvent = {},
                    listState = rememberLazyListState(index, offset),
                )
            }
        }
        return frame!!
    }

    // A node's edges, in dp from the screen's top and left.
    private class Bounds(val left: Double, val top: Double, val right: Double, val bottom: Double)
}

// January 24, 2023, noon: the sample's month is this one, which the month shows by its name,
// without its ×.
private val Today = FixedTimeProvider(LocalDateTime.of(2023, 1, 24, 12, 0))
private const val Month = "January"

// In dp: the page's room from the screen's sides; the header's top and its button's size, so the
// middle of its row; within half a dp, as layout rounds it.
private const val PageMargin = 24.0
private const val HeaderTop = 20.0
private const val ButtonSize = 48.0
private const val ButtonMiddle = HeaderTop + ButtonSize / 2
private const val Tolerance = 0.5
