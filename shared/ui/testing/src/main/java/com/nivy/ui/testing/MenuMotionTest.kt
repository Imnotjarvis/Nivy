package com.nivy.ui.testing

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import java.awt.image.BufferedImage
import kotlin.math.IEEErem
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A test of what moves as a menu opens, in 200 ms, and closes, in 150, with the dim: what it [measure]s on
 * each frame is checked by [openAndClose].
 */
abstract class MenuMotionTest<Measured> {
    private class Frame<Measured>(val page: Int, val asAtFirst: Boolean, val measured: Measured)

    private val frames = mutableListOf<Frame<Measured>>()
    private var first: BufferedImage? = null
    private lateinit var root: RootForTest

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        val before = first ?: image.also { first = it }
        val page = image.getRGB(Corner, Corner)
        val asAtFirst = page == before.getRGB(Corner, Corner) && image.same(before)
        frames += Frame(page, asAtFirst, measure(image, root))
    }

    /** What's to check of this frame, [image], what there is to tap on it in [root]. */
    protected abstract fun measure(image: BufferedImage, root: RootForTest): Measured

    /**
     * Opens [menu], laid out [direction] over a page of a color of its own, once the first frame is drawn,
     * and closes it once it has long been open. Then [check]s, every 20 ms, what was measured, by how much of
     * the way open the menu is, from 0 to 1, and by what was measured once it was open. Before it opens and
     * once it's closed, that's 0, and the screen is as it was.
     */
    protected fun openAndClose(
        direction: LayoutDirection,
        menu: @Composable BoxWithConstraintsScope.(expanded: Boolean) -> Unit,
        check: (at: String, measured: Measured, shown: Float, open: Measured) -> Unit,
    ) {
        record(direction, menu)

        val opening = frames.indexOfFirst { it.page != frames.first().page }
        assertTrue("the page dims as the menu opens", opening > 0)
        val open = frames.after(opening, OpenMillis)
        fun check(at: String, frame: Frame<Measured>, shown: Float) = check(at, frame.measured, shown, open.measured)
        fun checkClosed(at: String, frame: Frame<Measured>) {
            assertTrue("$at: the screen as it was", frame.asAtFirst)
            check(at, frame, 0f)
        }
        checkClosed("before the tap", frames[opening - 1])
        for (millis in FrameMillis..OpenMillis step FrameMillis) {
            val shown = FastOutSlowInEasing.transform(millis / OpeningMillis)
            check("opening, $millis ms in", frames.after(opening, millis), shown)
        }
        val closing = frames.indices.first { it > opening + OpenMillis / FrameMillis && frames[it].page != open.page }
        for (millis in FrameMillis until CloseMillis step FrameMillis) {
            val shown = 1 - FastOutSlowInEasing.transform(millis / ClosingMillis)
            check("closing, $millis ms in", frames.after(closing, millis), shown)
        }
        checkClosed("closed", frames.after(closing, CloseMillis))
    }

    private fun record(
        direction: LayoutDirection,
        menu: @Composable BoxWithConstraintsScope.(expanded: Boolean) -> Unit,
    ) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview {
                root = LocalView.current as RootForTest
                var expanded by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    withFrameNanos {}
                    expanded = true
                    repeat(OpenFrames) { withFrameNanos {} }
                    expanded = false
                }
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().background(Page))
                        menu(expanded)
                    }
                }
            }
        }
    }

    private companion object {
        // 20 ms a frame; the menu's 200 ms open and 150 ms closed, on a frame's end, open for 300 ms between,
        // all within the time.
        const val Fps = 50
        const val FrameMillis = 1000 / Fps
        const val Duration = 800L
        const val OpenMillis = 200
        const val CloseMillis = 160
        const val OpeningMillis = 200f
        const val ClosingMillis = 150f
        const val OpenFrames = 15

        // The page's color, darker than the menu, and where it's read, in px: far from the menu and its button.
        val Page = Color(0xFF2C5BD0)
        const val Corner = 2
    }
}

/**
 * A test that the button tagged [button] turns with the menu it opens, and back as that closes
 * ([assertTurns]). The button is as wide as it's tall, at the end of what takes its taps, and its icon looks the
 * same each [sameEach] degrees. How far it has turned is read off its icon: the way the ink round its
 * middle spreads, each pixel weighed by how far it is from the button's fill.
 */
abstract class MenuButtonTurnTest(private val button: String, private val sameEach: Double) : MenuMotionTest<Double>() {
    /** Checks that the button of [menu] turns by [degrees], clockwise, as it opens, and back as it closes. */
    protected fun assertTurns(
        degrees: Float,
        direction: LayoutDirection,
        menu: @Composable BoxWithConstraintsScope.(expanded: Boolean) -> Unit,
    ) = openAndClose(direction, menu) { at, drawn, shown, _ ->
        val turn = degrees * shown
        val off = (drawn - turn).IEEErem(sameEach)
        assertEquals("$at: the button's turn, $drawn°, from $turn° (degrees)", 0.0, off, Tolerance)
    }

    override fun measure(image: BufferedImage, root: RootForTest): Double {
        val node = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            .single { it.config.getOrNull(SemanticsProperties.TestTag) == button }
        val place = node.boundsInRoot
        val half = place.height / 2
        val middleX = when (node.layoutInfo.layoutDirection) {
            LayoutDirection.Ltr -> place.right - half
            LayoutDirection.Rtl -> place.left + half
        }.toInt()
        val middleY = place.center.y.toInt()
        val fill = image.getRGB(middleX, middleY - (FillRoom * PxPerDp).toInt())
        val room = (InkRoom * PxPerDp).toInt()
        val alike = FullTurn / sameEach
        var along = 0.0
        var across = 0.0
        for (y in -room..room) {
            for (x in -room..room) {
                val far = x * x + y * y
                if (far > room * room) continue
                val ink = far * colorDistance(image.getRGB(middleX + x, middleY + y), fill)
                val angle = atan2(y.toDouble(), x.toDouble())
                along += ink * cos(alike * angle)
                across += ink * sin(alike * angle)
            }
        }
        return Math.toDegrees(atan2(across, along)) / alike
    }

    private companion object {
        const val FullTurn = 360.0

        // In dp from the button's middle: within what only the icon's middle is, as the other two of a menu's
        // three lines start 6 dp away, however they've turned; where only the fill is, inside the button's edge.
        const val InkRoom = 5.0
        const val FillRoom = 16.0

        // In degrees.
        const val Tolerance = 1.0
    }
}
