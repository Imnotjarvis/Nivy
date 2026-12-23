package com.nivy.home

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import app.cash.paparazzi.DeviceConfig
import com.android.resources.ScreenOrientation
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.navigation.CategoriesScreen
import com.nivy.navigation.LoansScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.navigation.Screen
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.ceil

/**
 * Home's quick access, open: a panel 8 dp under the menu button, its start on the button's, 24 dp
 * from the screen's start edge, mirrored right to left. Its rows, each at least 48 dp tall and a
 * button to TalkBack: Search, Settings, Categories, Planned payments and Loans, which open their
 * screens. The menu is as wide as its widest row, but stops 24 dp from the end edge, where a long
 * name wraps; with more rows than fit, it stops 16 dp above the navigation bar and they scroll. It's
 * over the dim, which closes it at a tap, as Back does, and under the button, which isn't dimmed. The
 * button reads what a tap on it does, Quick access or Close, and does it; open or closed, TalkBack
 * can search from it. Measured on the panel's fill's pixels, and on the nodes as laid out, what they
 * read and what they do.
 */
@RunWith(TestParameterInjector::class)
class HomeMenuLayoutTest {
    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var nodes: List<Node> = emptyList()
    private var texts: List<Node> = emptyList()
    private val history = mutableListOf<List<Node>>()
    private var surface = 0
    private var cards = 0
    private var page = 0
    private val navigation = Navigation()
    private val asked = mutableListOf<Boolean>()
    private var whileDrawn: () -> Unit = {}

    // Back, as the system's: a dispatcher of the test's own to press it on, as the one Paparazzi
    // hands the screen is a new one each time it's asked for.
    private val back = object : OnBackPressedDispatcherOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        override val onBackPressedDispatcher = OnBackPressedDispatcher()
    }

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        val owner = root!!.semanticsOwner
        nodes = owner.getAllSemanticsNodes(mergingEnabled = true).map(::Node)
        texts = owner.getAllSemanticsNodes(mergingEnabled = false)
            .filter { SemanticsProperties.Text in it.config }
            .map(::Node)
        history += nodes
        // Taps, while what's tapped is there to take them.
        whileDrawn()
    }

    @Test
    fun `the menu hangs 8 dp under the button, its start on the button's, 24 dp from the edge`(
        @TestParameter direction: LayoutDirection,
    ) {
        // when
        val image = render(direction = direction)

        // then: the panel's edge is 1 dp outside its fill
        val fill = image.fill()
        val screen = image.width / PxPerDp
        val button = button().at
        val (start, buttonStart) = when (direction) {
            LayoutDirection.Ltr -> dp(fill.left) - Edge to button.left
            LayoutDirection.Rtl -> screen - dp(fill.right + 1) - Edge to screen - button.right
        }
        assertDp("$direction: the button's start, from the screen's", PageMargin, buttonStart)
        assertDp("$direction: the menu's start, the button's", buttonStart, start)
        assertDp("$direction: the menu's top, under the button", PanelGap, dp(fill.top) - Edge - button.bottom)
    }

    @Test
    fun `its rows open Search, Settings, Categories, Planned payments and Loans, the menu as wide as the widest`() {
        // given
        val opened = mutableMapOf<String, Screen?>()
        whileDrawn = { Rows.forEach { name -> opened[name] = navigating { button(name).click() } } }

        // when
        render()

        // then
        val panel = panel().at
        val rows = rows(panel)
        assertEquals("the menu's rows, top to bottom", Rows, rows.map { it.text })
        assertDp("the first row's top, under the menu's", MenuPadding, rows.first().at.top - panel.top)
        rows.forEach { row ->
            assertTrue("${row.text}'s height: ${row.at.height} dp", row.at.height >= RowHeight - Tolerance)
            assertDp("${row.text}: its width, the menu's", panel.width, row.at.width)
        }
        val widest = Rows.maxOf { name -> checkNotNull(text(name).layout).width() }
        assertDp("the menu's width, its widest row's", RowRoom + widest, panel.width)
        assertEquals("$PlannedPayments's lines", 1, checkNotNull(text(PlannedPayments).layout).lineCount)
        val screens = listOf(SearchScreen, SettingsScreen, CategoriesScreen, PlannedPaymentsScreen, LoansScreen)
        Rows.zip(screens).forEach { (name, screen) ->
            assertEquals("a tap on $name", screen, opened[name])
        }
    }

    @Test
    fun `the button reads what a tap on it does, and does it, and TalkBack can search from it`(
        @TestParameter open: Boolean,
    ) {
        // given
        var tap: List<Boolean>? = null
        var searched: Screen? = null
        var search: String? = null
        whileDrawn = {
            tap = asking { button().click() }
            val action = button().config[SemanticsActions.CustomActions].single()
            search = action.label
            searched = navigating { action.action() }
        }

        // when
        val image = render(expanded = open)

        // then: on the page, in the cards' color; over the menu, in the menu's
        val button = button()
        val at = if (open) "open" else "closed"
        val read = button.config[SemanticsProperties.ContentDescription]
        assertEquals("$at: what TalkBack reads for the button", listOf(if (open) Close else QuickAccess), read)
        assertEquals("$at: the button's role", Role.Button, button.role)
        assertEquals("$at: a tap on it", listOf(!open), tap)
        assertEquals("$at: TalkBack's action on it", SearchTransactions, search)
        assertEquals("$at: what that action opens", SearchScreen, searched)
        val fill = image.getRGB(px(button.at.middle), px(button.at.top + InsideButton))
        assertEquals("$at: the button's fill", (if (open) surface else cards).hex(), fill.hex())
    }

    @Test
    fun `the dim and Back close the menu, under the button, which isn't dimmed`() {
        // given
        val did = mutableMapOf<String, List<Boolean>>()
        whileDrawn = {
            did[Dim] = asking { dim().click() }
            did[Back] = asking { back.onBackPressedDispatcher.onBackPressed() }
        }

        // when
        val image = render()

        // then: the button's fill as it is, the page beside it dimmed
        val button = button().at
        val fill = image.getRGB(px(button.middle), px(button.top + InsideButton))
        assertEquals("the button's fill, the menu's", surface.hex(), fill.hex())
        val beside = image.getRGB(px(button.right + Beside), px(button.top + button.height / 2))
        assertTrue("the page beside it, dimmed: ${beside.hex()}", colorDistance(beside, page.dimmed()) < Rounding)
        assertEquals("a tap on the dim", listOf(false), did[Dim])
        assertEquals("Back", listOf(false), did[Back])
    }

    @Test
    fun `on a screen too short for it, the menu stops 16 dp above the navigation bar and its rows scroll`() {
        // given
        paparazzi.unsafeUpdateConfig(deviceConfig = ShortPhone)

        // when: scrolled to its end once it's drawn
        paparazzi.gif(start = 0, end = ScrollMillis, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT) {
                val view = LocalView.current as RootForTest
                root = view
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    val scroll = view.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
                        .single { SemanticsActions.ScrollBy in it.config }
                    val range = scroll.config[SemanticsProperties.VerticalScrollAxisRange]
                    checkNotNull(scroll.config[SemanticsActions.ScrollBy].action)(0f, range.maxValue())
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    MoreMenu(expanded = true, setExpanded = {})
                }
            }
        }

        // then: at first, the last row is past its bottom
        val screen = frame!!.height / PxPerDp
        val first = history.first()
        val panel = first.panel().at
        assertDp("its top, under the button", ButtonTop + ButtonSize + PanelGap, panel.top)
        assertDp("its bottom, from the screen's", PanelBottom, screen - panel.bottom)
        assertTrue("$Loans, out of sight at first", first.button(Loans).at.top > panel.bottom)

        // then: scrolled to its end, the last row is all there, above the menu's bottom padding
        val scrolled = history.last()
        val row = scrolled.button(Loans).at
        assertTrue("$Loans, scrolled to, under the menu's top", row.top >= scrolled.panel().at.top)
        assertDp("$Loans' bottom, scrolled to", panel.bottom - MenuPadding, row.bottom)
    }

    @Test
    fun `with large text, the menu stops 24 dp from the end edge, where a long name wraps`(
        @TestParameter direction: LayoutDirection,
    ) {
        // given
        paparazzi.unsafeUpdateConfig(deviceConfig = LargeText)

        // when
        val image = render(direction = direction)

        // then
        val screen = image.width / PxPerDp
        val panel = panel().at
        val (start, end) = when (direction) {
            LayoutDirection.Ltr -> panel.left to screen - panel.right
            LayoutDirection.Rtl -> screen - panel.right to panel.left
        }
        assertDp("$direction: its start, from the screen's", PageMargin, start)
        assertDp("$direction: its end, from the screen's", PageMargin, end)
        val lines = checkNotNull(text(PlannedPayments).layout).lineCount
        assertTrue("$direction: $PlannedPayments wraps: $lines lines", lines > 1)
        rows(panel).forEach { row ->
            assertTrue("$direction: ${row.text}'s height: ${row.at.height} dp", row.at.height >= RowHeight - Tolerance)
            assertDp("$direction: ${row.text}: its width, the menu's", panel.width, row.at.width)
        }
    }

    // Home's quick access, open unless [expanded] is false, in [direction]: the menu's button and,
    // open, the dim and the panel, over the page.
    private fun render(expanded: Boolean = true, direction: LayoutDirection = LayoutDirection.Ltr): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                surface = MaterialTheme.colorScheme.surface.toArgb()
                cards = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                page = MaterialTheme.colorScheme.background.toArgb()
                NavigationRoot(navigation) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides direction,
                        LocalOnBackPressedDispatcherOwner provides back,
                    ) {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            MoreMenu(expanded = expanded, setExpanded = { asked += it })
                        }
                    }
                }
            }
        }
        return frame!!
    }

    // The panel's fill: the bounds of the surface's pixels under the button, where nothing else is it.
    private fun BufferedImage.fill(): Bounds {
        var bounds: Bounds? = null
        for (y in px(ButtonTop + ButtonSize + UnderButton) until height) {
            for (x in 0 until width) {
                if (getRGB(x, y) == surface) bounds = bounds?.plus(x, y) ?: Bounds(x, y, x, y)
            }
        }
        return checkNotNull(bounds) { "the panel's fill" }
    }

    private fun panel() = nodes.panel()

    private fun button(name: String) = nodes.button(name)

    // The menu's button.
    private fun button() = nodes.single { it.config.getOrNull(SemanticsProperties.TestTag) == ButtonTag }

    // The menu's rows, top to bottom: the buttons in its [panel].
    private fun rows(panel: Placed) = nodes.filter { it.role == Role.Button && it.at.top >= panel.top }
        .filter { it.at.bottom <= panel.bottom + Tolerance }
        .sortedBy { it.at.top }

    // The text that reads [text], as laid out.
    private fun text(text: String) = texts.single { it.text == text }

    // The dim: what takes taps all over the screen.
    private fun dim(): Node {
        val screen = frame!!.let { Placed(0.0, 0.0, it.width / PxPerDp, it.height / PxPerDp) }
        return nodes.single { SemanticsActions.OnClick in it.config && it.at.covers(screen) }
    }

    // What [act] asks of the menu: to open, or to close.
    private fun asking(act: () -> Unit): List<Boolean> {
        asked.clear()
        act()
        return asked.toList()
    }

    // The screen [act] opens.
    private fun navigating(act: () -> Unit): Screen? {
        act()
        return navigation.currentScreen
    }

    // The menu's panel: the node that scrolls.
    private fun List<Node>.panel() = single { SemanticsProperties.VerticalScrollAxisRange in it.config }

    // The button whose text is [name].
    private fun List<Node>.button(name: String) = single { it.role == Role.Button && it.text == name }

    // The width of a text's line, in dp, as a row makes room for it: whole pixels.
    private fun TextLayoutResult.width() = ceil(multiParagraph.intrinsics.maxIntrinsicWidth) / PxPerDp

    // A pixel under the dim the menu lays over the screen.
    private fun Int.dimmed(): Int =
        listOf(16, 8, 0).fold(0) { color, shift ->
            color or (((this shr shift and 0xFF) * (1 - CoveredDimAlpha)).toInt() shl shift)
        }

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private fun Placed.covers(other: Placed) =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Tolerance)

    private fun px(dp: Double) = (dp * PxPerDp).toInt()

    private fun dp(px: Int) = px / PxPerDp

    // Pixels' bounds, inclusive.
    private class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        fun plus(x: Int, y: Int) = Bounds(minOf(left, x), minOf(top, y), maxOf(right, x), maxOf(bottom, y))
    }

    // A node's place on the screen and its size, in dp, as laid out.
    private class Placed(val left: Double, val top: Double, val width: Double, val height: Double) {
        val right get() = left + width
        val bottom get() = top + height
        val middle get() = left + width / 2
    }

    // A node as laid out, what it reads, what it does, and its text's layout if it has one: taken
    // as the frame is drawn, while there's a layout to ask.
    private class Node(node: SemanticsNode) {
        val at = Placed(
            left = node.positionInRoot.x / PxPerDp,
            top = node.positionInRoot.y / PxPerDp,
            width = node.size.width / PxPerDp,
            height = node.size.height / PxPerDp,
        )
        val config = node.config
        val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        val role = config.getOrNull(SemanticsProperties.Role)
        val layout: TextLayoutResult? = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            ?.let { get -> mutableListOf<TextLayoutResult>().also { get(it) }.firstOrNull() }

        fun click() = checkNotNull(config[SemanticsActions.OnClick].action)()
    }
}

// The menu's rows, top to bottom; what the button reads, closed and open, and TalkBack's action on
// it; the button's tag.
private const val PlannedPayments = "Planned payments"
private const val Loans = "Loans"
private val Rows = listOf("Search", "Settings", "Categories", PlannedPayments, Loans)
private const val QuickAccess = "Quick access"
private const val Close = "Close"
private const val SearchTransactions = "Search transactions"
private const val ButtonTag = "home_more_menu_button"

// What's done: the dim tapped, Back pressed.
private const val Dim = "dim"
private const val Back = "Back"

// In dp: the page's room from the screen's sides, the button's and the menu's; the button's top and
// size; the menu's top under the button, its edge, and its bottom above the navigation bar; a row's
// height, and its room besides its name: 16 dp before its icon, the icon's 24, 12 between and 24
// after; the menu's padding above its first row and under its last.
private const val PageMargin = 24.0
private const val ButtonTop = 20.0
private const val ButtonSize = 48.0
private const val PanelGap = 8.0
private const val Edge = 1.0
private const val PanelBottom = 16.0
private const val RowHeight = 48.0
private const val RowRoom = 76.0
private const val MenuPadding = 8.0

// In dp: how far under the button the panel's fill is looked for, clear of it; where the button's
// fill is looked at, in its middle, clear of its lines however they've turned; where the page is,
// past the button's end.
private const val UnderButton = 2.0
private const val InsideButton = 10.0
private const val Beside = 4.0

// A pixel's rounding under the dim, as a channels' sum; the room on a node's dp, as layout rounds it.
private const val Rounding = 6
private const val Tolerance = 0.5

// Frames to scroll the menu by, 20 ms apart, the scroll well over.
private const val Fps = 50
private const val ScrollMillis = 1000L

// On its side and 240 dp tall, the menu's rows past its bottom; and 360 dp wide, with text twice its
// size, at the Pixel 6 Pro's density, 3.5 pixels a dp.
private val ShortPhone = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = 840, orientation = ScreenOrientation.LANDSCAPE)
private val LargeText = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260, fontScale = 2f)
