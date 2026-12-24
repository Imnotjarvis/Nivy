package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.sqrt

/**
 * The pill's 46 dp + sits 6.5 dp inside its top, bottom and end. Its corners follow the pill's,
 * less the inset, down to 4 dp. Its 62 by 59 dp slot takes taps. On the classic bar the + is
 * 48 dp, 16 dp from the screen's end and 8 dp from its bottom, with the settings' corner radius, or a
 * circle where that's more than half its size.
 * Both stay in place as the add menu opens, over the dim, only turning into an x. Measured on
 * the dark theme, where
 * the x's grey stands well apart from the dimmed bar around it, on the +'s outline, each row's
 * first and last pixel nearer the button's fill than what's around it, as the + and the x inside it
 * differ; and on its slot's node, as laid out.
 */
@RunWith(TestParameterInjector::class)
class AddButtonLayoutTest {
    /**
     * A corner radius a user can pick, [setting], and what the +'s corners are then: nested in the
     * pill, [pill]; on the classic bar, [classic].
     */
    enum class Radius(val setting: Dp, val pill: Dp, val classic: Dp) {
        Small(8.dp, 4.dp, 8.dp),
        Phone(16.dp, 9.5.dp, 16.dp),
        Round(32.dp, 23.dp, 24.dp),
    }

    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var slot: Placed? = null
    private var tapSlot = false
    private var surface = 0
    private var grey = 0
    private val actions = mutableListOf<String>()

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        val node = root!!.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .single { it.config.getOrNull(SemanticsProperties.TestTag) == PlusTag }
        slot = placed(node)
        // Tapped while it's there to take it.
        if (tapSlot) checkNotNull(node.config[SemanticsActions.OnClick].action)()
    }

    @After
    fun reset() {
        AppBottomBar.style = BottomBarStyle.PILL
        AppCornerRadius.setting = null
    }

    @Test
    fun `the + keeps its place, size and corners as the add menu opens`(@TestParameter style: BottomBarStyle) {
        // given
        AppBottomBar.style = style
        val closed = plus(render(expanded = false), expanded = false)

        // when
        val open = plus(render(expanded = true), expanded = true)

        // then
        val plus = plusOf(style)
        assertPx("$style: the +'s height (px)", plus.size, closed.size)
        assertPx("$style: its width (px)", plus.size, closed.width())
        assertEquals("$style: bottom (px)", plus.bottom * PxPerDp, closed.bottomRoom().toDouble(), Edge)
        assertEquals("$style: its room to the end (px)", plus.end * PxPerDp, closed.endRoom().toDouble(), Edge)
        assertEquals("$style: rows of the button", closed.size, open.size)
        closed.zip(open).forEachIndexed { row, (before, after) ->
            val at = "$style, row $row"
            assertEquals("$at: the button's top (px)", before.y.toDouble(), after.y.toDouble(), Tolerance)
            assertEquals("$at: its left edge (px)", before.first.toDouble(), after.first.toDouble(), Tolerance)
            assertEquals("$at: its right edge (px)", before.last.toDouble(), after.last.toDouble(), Tolerance)
        }
    }

    @Test
    fun `the +'s corners are the settings' radius, less the inset in the pill`(
        @TestParameter style: BottomBarStyle,
        @TestParameter radius: Radius,
    ) {
        // given
        AppBottomBar.style = style
        AppCornerRadius.setting = radius.setting

        // when
        val closed = plus(render(expanded = false), expanded = false)
        val open = plus(render(expanded = true), expanded = true)

        // then
        val corner = if (style == BottomBarStyle.PILL) radius.pill else radius.classic
        val expected = cornerInset(corner)
        val at = "$style, ${radius.setting}"
        assertEquals("$at, closed: the +'s corner, halfway down (px)", expected, closed.startInset(corner), Corner)
        assertEquals("$at, open: the x's corner, halfway down (px)", expected, open.startInset(corner), Corner)
    }

    @Test
    fun `a tap anywhere in the +'s slot takes it`(@TestParameter style: BottomBarStyle) {
        // given
        AppBottomBar.style = style
        tapSlot = true

        // when
        render(expanded = false)

        // then
        val expected = slotOf(style)
        val placed = slot!!
        val image = frame!!
        assertDp("$style: the slot's width", expected.width, placed.width)
        assertDp("$style: its height", expected.height, placed.height)
        assertDp("$style: its room to the end", expected.end, image.width / PxPerDp - placed.right)
        assertDp("$style: its room to the bottom", expected.bottom, image.height / PxPerDp - placed.bottom)
        assertEquals("$style: what a tap on the slot does", listOf(BarAction.OPEN), actions)
    }

    private fun render(expanded: Boolean): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.DARK) {
                root = LocalView.current as RootForTest
                surface = MaterialTheme.colorScheme.surface.toArgb()
                grey = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(expanded = expanded, actions = { actions += it })
                }
            }
        }
        return frame!!
    }

    // The button in the bottom end corner, each row's first and last pixel nearer its fill than
    // what's around it, or halfway, whichever way its color rounds: the accent on the bar's surface,
    // or open, the grey over the dim.
    private fun plus(image: BufferedImage, expanded: Boolean): List<Row> {
        val fill = if (expanded) grey else Nivy.toArgb()
        val around = if (expanded) surface.dimmed() else surface
        val near = colorDistance(fill, around) / 2 + Rounded
        val button = checkNotNull(slot)
        val xs = (button.left * PxPerDp).toInt() until (button.right * PxPerDp).toInt()
        return (image.height - px(Band) until image.height).mapNotNull { y ->
            val inRow = xs.filter { x -> colorDistance(image.getRGB(x, y), fill) < near }
            if (inRow.isEmpty()) null else Row(y, inRow.first()..inRow.last())
        }
    }

    // A pixel under the dim the add menu lays over the screen.
    private fun Int.dimmed(): Int =
        listOf(16, 8, 0).fold(0) { color, shift ->
            color or (((this shr shift and 0xFF) * (1 - CoveredDimAlpha)).toInt() shl shift)
        }

    private fun assertPx(message: String, dp: Int, actual: Int) =
        assertEquals(message, px(dp).toDouble(), actual.toDouble(), Edge)

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Rounding)

    private fun List<Row>.width() = maxOf { it.last } + 1 - minOf { it.first }

    private fun List<Row>.bottomRoom() = frame!!.height - (last().y + 1)

    private fun List<Row>.endRoom() = frame!!.width - (maxOf { it.last } + 1)

    // How far in from its straight side a corner of [radius] is, halfway down its curve: a
    // quarter circle's x at half its height, R(1 - cos 30°).
    private fun cornerInset(radius: Dp): Double {
        val r = radius.value * PxPerDp
        return r - sqrt(r * r - (r / 2) * (r / 2))
    }

    private fun List<Row>.startInset(radius: Dp): Double {
        val row = this[(radius.value * PxPerDp / 2).toInt()]
        return (row.first - minOf { it.first }).toDouble()
    }

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    private class Row(val y: Int, range: IntRange) {
        val first = range.first
        val last = range.last
    }

    // The + in a style, in dp: its size, and its room to the screen's end and bottom.
    private class Plus(val size: Int, val end: Double, val bottom: Double)

    private fun plusOf(style: BottomBarStyle) = when (style) {
        BottomBarStyle.PILL -> Plus(size = 46, end = PhonePillMargin + 6.5, bottom = 10.5)
        BottomBarStyle.CLASSIC -> Plus(size = 48, end = 16.0, bottom = 8.0)
    }

    // The +'s slot in a style, in dp: its size, and its room to the screen's end and bottom.
    private class Slot(val width: Double, val height: Double, val end: Double, val bottom: Double)

    // On the pill, the 9.5 dp gap after the tabs, the button and the 6.5 dp to the pill's end, as tall
    // as the pill; on the classic bar, the button alone.
    private fun slotOf(style: BottomBarStyle) = when (style) {
        BottomBarStyle.PILL -> Slot(width = 62.0, height = 59.0, end = PhonePillMargin, bottom = 4.0)
        BottomBarStyle.CLASSIC -> Slot(width = 48.0, height = 48.0, end = 16.0, bottom = 8.0)
    }
}

// From 4 dp above the classic button's top to the screen's bottom, covering both styles.
private const val Band = 60

// How far rounding takes a pixel half covered by the button from halfway between the two colors.
private const val Rounded = 3

// The room on an edge between two frames, on an edge measured against its dp, on a curve, and on a
// node's dp, as layout rounds it.
private const val Tolerance = 1.0
private const val Edge = 1.5
private const val Corner = 1.5
private const val Rounding = 0.5
