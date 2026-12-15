package com.nivy.main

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
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewQuickAdd
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import java.util.UUID
import kotlin.math.ceil

/**
 * The add menu the + opens: a panel standing on the bar's top, 8 dp above the pill or the classic
 * +, its end on the bar's, the pill's end or the classic +'s, mirrored right to left. Its rows, each
 * 48 dp tall and a button to TalkBack: Expense, Income, Transfer and Planned payment, which open
 * their editor; then the quick adds under their heading, whose Edit is 48 dp tall too. A tap on a
 * quick add closes the menu and adds it; a long press, which TalkBack names Edit, closes it and
 * edits it. The menu is as wide as its widest row, but never wider than the screen less the bar's
 * margins, where a long name wraps and the amount stays whole; with more rows than fit, it stops
 * 16 dp below the status bar and they scroll. It's over the dim, which closes it at a tap, and
 * under the +, which shows as an x, closes it too, and isn't dimmed. Measured on the panel's fill's
 * pixels, and on the nodes as laid out, what they read and what they do.
 */
@RunWith(TestParameterInjector::class)
class AddMenuLayoutTest {
    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var nodes: List<Node> = emptyList()
    private var texts: List<Node> = emptyList()
    private val history = mutableListOf<List<Node>>()
    private var surface = 0
    private var grey = 0
    private var amountSize = 0f
    private val actions = mutableListOf<String>()
    private var whileDrawn: () -> Unit = {}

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

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the menu stands 8 dp above the bar, its end on the bar's`(
        @TestParameter style: BottomBarStyle,
        @TestParameter direction: LayoutDirection,
    ) {
        // given
        AppBottomBar.style = style

        // when
        val image = render(direction = direction)

        // then: the panel's edge is 1 dp outside its fill
        val fill = image.fill()
        val at = "$style, $direction"
        val screen = image.width / PxPerDp
        assertDp("$at: its bottom, from the screen's", BarHeight, dp(image.height - (fill.bottom + 1)) - Edge)
        val end = when (direction) {
            LayoutDirection.Ltr -> screen - dp(fill.right + 1) - Edge
            LayoutDirection.Rtl -> dp(fill.left) - Edge
        }
        assertDp("$at: its end, from the screen's", style.margin(), end)
    }

    @Test
    fun `its rows are the ways to add, then the quick adds under their heading, each 48 dp tall`() {
        // when
        render()

        // then
        val panel = panel().at
        val buttons = nodes.filter { it.role == Role.Button && it.at.top >= panel.top && it.at.bottom <= panel.bottom }
            .sortedBy { it.at.top }
        val names = WaysToAdd + Edit + QuickAdds.map { it.title!!.value }
        assertEquals("the menu's buttons", names.size, buttons.size)
        names.zip(buttons).forEach { (name, button) ->
            assertTrue("$name's row, top to bottom: ${button.text}", button.text.startsWith(name))
            assertDp("$name's height", RowHeight, button.at.height)
            assertTrue("$name: there to tap", SemanticsActions.OnClick in button.config)
        }
        buttons.filter { it.text != Edit }.forEach { row ->
            assertDp("${row.text}: its width, the menu's", panel.width, row.at.width)
        }
        val heading = texts.single { it.text == QuickAddHeading }.at
        val edit = buttons.single { it.text == Edit }.at
        assertTrue("the heading, after the ways to add", heading.top >= buttons[WaysToAdd.size - 1].at.bottom)
        assertDp("the heading's middle, Edit's", edit.top + edit.height / 2, heading.top + heading.height / 2)
        assertDp("Edit's end, from the menu's", EditEnd, panel.right - edit.right)
    }

    @Test
    fun `the ways to add open their editors`() {
        // given
        val did = mutableMapOf<String, List<String>>()
        whileDrawn = { WaysToAdd.forEach { name -> did[name] = doing { button(name).click() } } }

        // when
        render()

        // then
        val opened = listOf(BarAction.EXPENSE, BarAction.INCOME, BarAction.TRANSFER, BarAction.PLANNED)
        WaysToAdd.zip(opened).forEach { (name, action) ->
            assertEquals("a tap on $name", listOf(action), did[name])
        }
    }

    @Test
    fun `a tap on a quick add closes the menu and adds it, a long press closes it and edits it`() {
        // given
        val did = mutableMapOf<String, List<String>>()
        whileDrawn = {
            did[Tap] = doing { button("Coffee").click() }
            did[LongPress] = doing { button("Coffee").longClick() }
            did[Edit] = doing { button(Edit).click() }
        }

        // when
        render()

        // then
        assertEquals("a tap on Coffee", listOf(BarAction.CLOSE, "add Coffee"), did[Tap])
        assertEquals("a long press on it", listOf(BarAction.CLOSE, "edit Coffee"), did[LongPress])
        val longPress = button("Coffee").config[SemanticsActions.OnLongClick]
        assertEquals("what TalkBack names its long press", Edit, longPress.label)
        assertEquals("a tap on Edit", listOf(BarAction.CLOSE, BarAction.EDIT_QUICK_ADDS), did[Edit])
    }

    @Test
    fun `the dim closes the menu at a tap, under the +, which shows as an x and closes it too`() {
        // given
        val did = mutableMapOf<String, List<String>>()
        whileDrawn = {
            did[Plus] = doing { plus().click() }
            did[Dim] = doing { dim().click() }
        }

        // when
        val image = render()

        // then: the +'s fill as it is, the pill around it dimmed
        val plus = plus()
        val middle = px(plus.at.top + plus.at.height / 2)
        val button = image.getRGB(px(plus.at.right - PlusInset - PlusSize + InsideButton), middle)
        assertEquals("the +'s fill", grey.hex(), button.hex())
        val pill = image.getRGB(px(plus.at.left + InsideGap), middle)
        assertTrue("the pill beside it, dimmed: ${pill.hex()}", colorDistance(pill, surface.dimmed()) < Rounding)
        val read = plus.config[SemanticsProperties.ContentDescription]
        assertEquals("what TalkBack reads for the +", listOf(Close), read)
        assertEquals("a tap on the +", listOf(BarAction.CLOSE), did[Plus])
        assertEquals("a tap on the dim", listOf(BarAction.CLOSE), did[Dim])
    }

    @Test
    fun `with more quick adds than fit, the menu stops 16 dp below the status bar and they scroll`() {
        // given
        val many = (1..ManyQuickAdds).map { previewQuickAdd("Coffee $it", TransactionType.EXPENSE, Cash, 1.3, Bar) }
            .toPersistentList()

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
                    SampleBottomBar(expanded = true, quickAdds = many, baseData = BaseData)
                }
            }
        }

        // then: at first, the last ones are past its bottom
        val screen = frame!!.height / PxPerDp
        val first = history.first()
        val panel = first.panel().at
        assertDp("its top, from the status bar's", MenuTop, panel.top)
        assertDp("its bottom, from the screen's", BarHeight, screen - panel.bottom)
        val last = "Coffee $ManyQuickAdds"
        assertTrue("$last, out of sight at first", first.button(last).at.top > panel.bottom)

        // then: scrolled to its end, the last one is all there, above the menu's bottom padding
        val scrolled = history.last()
        val row = scrolled.button(last).at
        assertTrue("$last, scrolled to, under the menu's top", row.top >= scrolled.panel().at.top)
        assertDp("$last's bottom, scrolled to", panel.bottom - MenuPadding, row.bottom)
    }

    @Test
    fun `a long name wraps, the menu no wider than the screen less the bar's margins, the amount whole`(
        @TestParameter style: BottomBarStyle,
    ) {
        // given
        AppBottomBar.style = style
        val long = previewQuickAdd(LongName, TransactionType.EXPENSE, Bank, 1234.56, EatingOut)

        // when
        val image = render(quickAdds = persistentListOf(long))

        // then
        val at = "$style"
        val screen = image.width / PxPerDp
        val row = button(LongName).at
        assertDp("$at: the menu's start, its long row's", style.margin(), row.left)
        assertDp("$at: its end, from the screen's", style.margin(), screen - row.right)
        val name = texts.single { it.text == LongName }
        val amount = texts.single { it.text != LongName && it.at.top >= row.top && it.at.bottom <= row.bottom }
        val nameLayout = checkNotNull(name.layout)
        val amountLayout = checkNotNull(amount.layout)
        assertTrue("$at: the name wraps: ${nameLayout.lineCount} lines", nameLayout.lineCount > 1)
        assertEquals("$at: the amount's lines", 1, amountLayout.lineCount)
        assertTrue("$at: the amount isn't cut short", !amountLayout.isLineEllipsized(0))
        val amountWidth = amount.at.width * PxPerDp
        assertTrue(
            "$at: the amount is as wide as its text: $amountWidth px",
            amountWidth >= ceil(amountLayout.multiParagraph.intrinsics.maxIntrinsicWidth) - Pixel,
        )
        assertEquals("$at: the amount's size (sp)", amountSize, amountLayout.layoutInput.style.fontSize.value, 0f)
        assertDp("$at: the amount's end, the row's less its padding", row.right - RowEndPadding, amount.at.right)
        assertTrue("$at: the name, before the amount", name.at.right <= amount.at.left)
    }

    // Home's bar with its add menu open, holding [quickAdds], in [direction].
    private fun render(
        direction: LayoutDirection = LayoutDirection.Ltr,
        quickAdds: ImmutableList<QuickAdd> = QuickAdds,
    ): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                surface = MaterialTheme.colorScheme.surface.toArgb()
                grey = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                amountSize = MaterialTheme.typography.numberBodyLarge.fontSize.value
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        SampleBottomBar(
                            expanded = true,
                            quickAdds = quickAdds,
                            baseData = BaseData,
                            actions = { actions += it },
                        )
                    }
                }
            }
        }
        return frame!!
    }

    // The panel's fill: the bounds of the surface's pixels above the bar, where nothing else is it.
    private fun BufferedImage.fill(): Bounds {
        var bounds: Bounds? = null
        for (y in 0 until height - px(BarHeight - AboveBar)) {
            for (x in 0 until width) {
                if (getRGB(x, y) == surface) bounds = bounds?.plus(x, y) ?: Bounds(x, y, x, y)
            }
        }
        return checkNotNull(bounds) { "the panel's fill" }
    }

    // The bar's side margin in this style: the pill's, or the classic +'s.
    private fun BottomBarStyle.margin() = when (this) {
        BottomBarStyle.PILL -> PillMargin
        BottomBarStyle.CLASSIC -> ClassicMargin
    }

    private fun panel() = nodes.panel()

    private fun button(name: String) = nodes.button(name)

    private fun plus() = nodes.single { it.config.getOrNull(SemanticsProperties.TestTag) == PlusTag }

    // The dim: what takes taps all over the screen.
    private fun dim(): Node {
        val screen = frame!!.let { Placed(0.0, 0.0, it.width / PxPerDp, it.height / PxPerDp) }
        return nodes.single { SemanticsActions.OnClick in it.config && it.at.covers(screen) }
    }

    // What [act] has the bar and the menu do.
    private fun doing(act: () -> Unit): List<String> {
        actions.clear()
        act()
        return actions.toList()
    }

    // The menu's panel: the node that scrolls.
    private fun List<Node>.panel() = single { SemanticsProperties.VerticalScrollAxisRange in it.config }

    // The button whose text starts with [name].
    private fun List<Node>.button(name: String) = single { it.role == Role.Button && it.text.startsWith(name) }

    // A pixel under the dim the add menu lays over the screen.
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

    // A node as laid out, what it reads, what it does, and its text's layout if it has one: taken
    // as the frame is drawn, while there's a layout to ask.
    private class Node(node: SemanticsNode) {
        val at = placed(node)
        val config = node.config
        val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        val role = config.getOrNull(SemanticsProperties.Role)
        val layout: TextLayoutResult? = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            ?.let { get -> mutableListOf<TextLayoutResult>().also { get(it) }.firstOrNull() }

        fun click() = checkNotNull(config[SemanticsActions.OnClick].action)()

        fun longClick() = checkNotNull(config[SemanticsActions.OnLongClick].action)()
    }
}

// The ways to add, top to bottom; the quick adds' heading and its Edit; what the + reads as an x.
private val WaysToAdd = listOf("Expense", "Income", "Transfer", "Planned payment")
private const val QuickAddHeading = "Quick add"
private const val Edit = "Edit"
private const val Close = "Close"

// What's done, besides Edit's tap: a quick add tapped and long pressed, the + and the dim tapped.
private const val Tap = "tap"
private const val LongPress = "long press"
private const val Plus = "+"
private const val Dim = "dim"

// In dp: the bar's height, the menu's bottom from the screen's; the room above it where the panel
// is looked for, clear of the pill's and the classic +'s tops, 8 dp above; the panel's edge; a
// row's height, and its end padding; Edit's end from the menu's, its text 16 dp in as the amounts'
// under it; the menu's padding above its first row and under its last, and its top under the
// status bar; the bar's side margins: the pill's, and the classic +'s.
private const val BarHeight = 80.0
private const val AboveBar = 6.0
private const val Edge = 1.0
private const val RowHeight = 48.0
private const val RowEndPadding = 16.0
private const val EditEnd = 12.0
private const val MenuPadding = 8.0
private const val MenuTop = 16.0
private const val PillMargin = 25.0
private const val ClassicMargin = 16.0

// In dp: the + in the pill, 56 dp and 4 dp from its slot's end; where its fill is looked at, inside
// its start, clear of the x; where the pill's is, in the gap between the tabs and the +.
private const val PlusSize = 56.0
private const val PlusInset = 4.0
private const val InsideButton = 6.0
private const val InsideGap = 4.0

// A pixel's rounding under the dim, as a channels' sum; the room on a node's dp, as layout rounds it,
// and on its px, as dp turn back into them.
private const val Rounding = 6
private const val Tolerance = 0.5
private const val Pixel = 0.01

// More quick adds than fit between the bar and the status bar; frames to scroll them by, 20 ms
// apart, the scroll well over.
private const val ManyQuickAdds = 20
private const val Fps = 50
private const val ScrollMillis = 1000L

// A name far longer than the menu is wide.
private const val LongName = "Groceries for the whole family at the farmers' market by the river"

private val Bank = previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 1))
private val Cash = previewAccount("Cash", Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 2))
private val Savings = previewAccount("Savings", Palette.Purple1, icon = "safe", currency = "EUR", id = UUID(0, 3))
private val Transport = previewCategory("Transport", Palette.Blue, "transport", id = UUID(0, 11))
private val Bar = previewCategory("Bar", Palette.Orange3, "coffee", id = UUID(0, 12))
private val EatingOut = previewCategory("Eating out", Palette.Red3, "restaurant", id = UUID(0, 13))
private val Salary = previewCategory("Salary", Palette.Green2, "work", id = UUID(0, 14))

private val BaseData = AppBaseData(
    baseCurrency = "EUR",
    accounts = persistentListOf(Bank, Cash, Savings),
    categories = persistentListOf(Transport, Bar, EatingOut, Salary),
)

// Expenses with an amount and without, income and a transfer.
private val QuickAdds = persistentListOf(
    previewQuickAdd("Metro", TransactionType.EXPENSE, Bank, 2.2, Transport),
    previewQuickAdd("Coffee", TransactionType.EXPENSE, Cash, 1.3, Bar),
    previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, null, EatingOut),
    previewQuickAdd("Tips", TransactionType.INCOME, Cash, 20.0, Salary),
    previewQuickAdd("To savings", TransactionType.TRANSFER, Bank, 50.0, null, toAccount = Savings),
)
