package com.nivy.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.HeaderSide
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertPageHeader
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime

/**
 * Home's header: its menu button where the tabs' headers have theirs, but at the row's start; the
 * month at the row's end, 24 dp from the screen's edge, centered on the button. Both scroll away.
 * And the eye that hides the amounts, under the month: a button of the same size at the same edge,
 * centered on the balance and its name.
 */
class HomeHeaderLayoutTest {
    private var frame: BufferedImage? = null
    private var root: RootForTest? = null
    private var menuTop: Double? = null
    private var month: Bounds? = null
    private var back: Bounds? = null
    private var balanceName: Bounds? = null
    private var balance: Bounds? = null
    private var eye: Bounds? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        val nodes = root?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = true).orEmpty()
        menuTop = nodes.bounds { it.getOrNull(SemanticsProperties.TestTag) == "home_more_menu_button" }?.top
        month = nodes.bounds { it.reads(Month) || it.reads(Days) }
        back = nodes.bounds { "This month" in it.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        balanceName = nodes.bounds { it.reads("Active balance") }
        balance = nodes.bounds { it.getOrNull(SemanticsProperties.TestTag) == "home_balance" }
        eye = nodes.bounds { "Hide amounts" in it.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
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
        frame!!.assertPageHeader(hasTitle = false, buttonSide = HeaderSide.Start)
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
    fun `days of two years go on onto a second line, and the × that goes back to this month keeps its room`() {
        // when
        home(state = ScrollableHome.copy(period = TenYears))

        // then
        val chip = checkNotNull(month) { "the days" }
        val back = checkNotNull(back) { "the ×" }
        assertEquals("the days' height (dp)", TwoLines, chip.bottom - chip.top, Tolerance)
        assertEquals("the days' top, the button's (dp)", checkNotNull(menuTop), chip.top, Tolerance)
        assertEquals("the ×'s width (dp)", CrossWidth, back.right - back.left, Tolerance)
        assertEquals("the ×'s end, the days' (dp)", chip.right, back.right, Tolerance)
        assertTrue("the days, clear of the button: ${chip.left} dp", chip.left >= PageMargin + ButtonSize)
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

    @Test
    fun `the eye sits at the end edge, centered on the balance and its name, 12 dp clear of it`() {
        // when: the balance takes all the room it has, its code on the next line
        val image = home(state = ScrollableHome.copy(balance = BigDecimal("1234567.89")))

        // then
        val eye = checkNotNull(eye) { "the eye" }
        val balance = checkNotNull(balance) { "the balance" }
        val screen = image.width / PxPerDp
        assertEquals("the eye's width (dp)", ButtonSize, eye.right - eye.left, Tolerance)
        assertEquals("the eye's height (dp)", ButtonSize, eye.bottom - eye.top, Tolerance)
        assertEquals("the eye's room to the end edge (dp)", PageMargin, screen - eye.right, Tolerance)
        assertEquals("the balance's room to the start edge (dp)", PageMargin, balance.left, Tolerance)
        assertEquals("the balance's room to the eye (dp)", EyeGap, eye.left - balance.right, Tolerance)
        assertEquals(
            "the eye's middle, the balance and its name's (dp)",
            (checkNotNull(balanceName) { "the balance's name" }.top + balance.bottom) / 2,
            (eye.top + eye.bottom) / 2,
            Tolerance,
        )
    }

    private fun home(index: Int = 0, offset: Int = 0, state: HomeState = ScrollableHome): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
                root = LocalView.current as RootForTest
                HomeUi(
                    uiState = state,
                    onEvent = {},
                    listState = rememberLazyListState(index, offset),
                )
            }
        }
        return frame!!
    }

    // Where the one node that [matches] is, or null when none does.
    private fun List<SemanticsNode>.bounds(matches: (SemanticsConfiguration) -> Boolean): Bounds? =
        singleOrNull { matches(it.config) }?.let { node ->
            Bounds(
                left = node.positionInRoot.x / PxPerDp,
                top = node.positionInRoot.y / PxPerDp,
                right = (node.positionInRoot.x + node.size.width) / PxPerDp,
                bottom = (node.positionInRoot.y + node.size.height) / PxPerDp,
            )
        }

    private fun SemanticsConfiguration.reads(text: String): Boolean =
        getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }

    // A node's edges, in dp from the screen's top and left.
    private class Bounds(val left: Double, val top: Double, val right: Double, val bottom: Double)
}

// January 24, 2023, noon: the sample's month is this one, which the month shows by its name,
// without its ×.
private val Today = FixedTimeProvider(LocalDateTime.of(2023, 1, 24, 12, 0))
private const val Month = "January"

// Ten years, by their days, each kept on a line, the first with the dash.
private val TenYears = TimePeriod(
    fromToRange = FromToTimeRange(
        from = Instant.parse("2017-01-01T00:00:00Z"),
        to = Instant.parse("2026-12-31T23:59:59Z"),
    )
)
private const val Days = "Jan\u00A01, 2017\u00A0- Dec\u00A031, 2026"

// In dp: the page's room from the screen's sides; the header's top and its button's size, so the
// middle of its row; the eye's room after the balance; a button on two lines, and the × in one; within
// half a dp, as layout rounds it.
private const val PageMargin = 24.0
private const val HeaderTop = 20.0
private const val ButtonSize = 48.0
private const val ButtonMiddle = HeaderTop + ButtonSize / 2
private const val EyeGap = 12.0
private const val TwoLines = 72.0
private const val CrossWidth = 56.0
private const val Tolerance = 0.5
