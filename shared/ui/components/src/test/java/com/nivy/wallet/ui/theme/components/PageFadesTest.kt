package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * A page that scrolls off the screen fades into its own color: at the bottom, under the pill bar or a
 * main action, as far and as much as at the top, under the status bar. So where nothing's under a
 * fade it can't be seen: not as a band a shade off the page, as one into the sheets' color is in
 * light. Measured on every pixel, on a phone with its bars, over an empty page and over one of
 * another color.
 */
@RunWith(TestParameterInjector::class)
class PageFadesTest {
    private var frame: BufferedImage? = null
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    enum class Fade {
        UnderPill,
        UnderMainAction,
        AtTheFoot,
    }

    @Test
    fun `a page fades out as far at the bottom as at the top`(
        @TestParameter("UnderPill", "UnderMainAction") fade: Fade,
        @TestParameter("LIGHT", "DARK") theme: Theme,
    ) {
        // when
        val image = render(fade, theme, behind = Behind)

        // then
        image.sides().forEach { x ->
            val top = image.fromTop(x)
            val apart = top.zip(image.fromBottom(x)).maxOf { (down, up) -> colorDistance(down, up) }
            assertTrue("$theme, $fade, at $x: the ends are $apart apart", apart <= Rounding)
            assertEquals("$theme, $fade, at $x: the fade, in dp", PastStatusBar, fadeHeight(top), LastOfFade)
        }
    }

    @Test
    fun `with three buttons, taller than the status bar, the bottom's fade goes as far past them`(
        @TestParameter("UnderPill", "UnderMainAction") fade: Fade,
        @TestParameter("LIGHT", "DARK") theme: Theme,
    ) {
        // when
        val image = render(fade, theme, behind = Behind, navigationBar = ThreeButtons)

        // then
        image.sides().forEach { x ->
            val top = fadeHeight(image.fromTop(x))
            val bottom = fadeHeight(image.fromBottom(x))
            assertEquals("$theme, $fade, at $x: the top's, in dp", PastStatusBar, top, LastOfFade)
            assertEquals("$theme, $fade, at $x: the bottom's, in dp", PastThreeButtons, bottom, LastOfFade)
        }
    }

    @Test
    fun `over an empty page the fade can't be seen`(
        @TestParameter fade: Fade,
        @TestParameter("LIGHT", "DARK") theme: Theme,
    ) {
        // when
        val image = render(fade, theme, behind = null)

        // then
        // The pill shows: beside it, up to its margin, there's only the fade.
        val beside = if (fade == Fade.UnderPill) (PillMargin * PxPerDp).toInt() else image.width
        val furthest = image.getRGB(0, 0, beside, image.height, null, 0, beside).maxOf { colorDistance(it, page) }
        assertTrue("$theme, $fade: a pixel is $furthest from the page's color", furthest <= Rounding)
    }

    @Test
    fun `what's under the foot's fade is gone at the screen's foot`(@TestParameter("LIGHT", "DARK") theme: Theme) {
        // when
        val image = render(Fade.AtTheFoot, theme, behind = Behind)

        // then
        val foot = colorDistance(image.getRGB(image.width / 2, image.height - 1), page)
        val untouched = colorDistance(image.getRGB(image.width / 2, image.height / 2), Behind.toArgb())
        assertTrue("$theme: the foot is $foot from the page's color", foot <= Shown)
        assertTrue("$theme: the middle is $untouched from what's there", untouched <= Rounding)
    }

    private fun render(fade: Fade, theme: Theme, behind: Color?, navigationBar: Int = Gestures): BufferedImage {
        paparazzi.snapshot {
            WithNavigationBar(navigationBar.dp, statusBar = StatusBar.dp) {
                NivyPreview(theme = theme) {
                    val background = MaterialTheme.colorScheme.background
                    page = background.toArgb()
                    BoxWithConstraints(Modifier.fillMaxSize().background(behind ?: background)) {
                        Drawn(fade, navigationBar)
                    }
                }
            }
        }
        return frame!!
    }

    @Composable
    private fun BoxWithConstraintsScope.Drawn(fade: Fade, navigationBar: Int) = when (fade) {
        Fade.UnderPill -> TabsBottomBar(tabs = {})
        // As tall as its button, which would be in the way.
        Fade.UnderMainAction -> MainActionBar(bottomInset = navigationBar.dp) { Spacer(Modifier.height(48.dp)) }
        Fade.AtTheFoot -> GradientCutBottom()
    }

    // The screen's first and last columns: the fades go from side to side, clear of the pill.
    private fun BufferedImage.sides() = listOf(0, width - 1)

    // Half the screen at [x], from its top edge down, and from its bottom edge up.
    private fun BufferedImage.fromTop(x: Int): List<Int> = List(height / 2) { getRGB(x, it) }

    private fun BufferedImage.fromBottom(x: Int): List<Int> = List(height / 2) { getRGB(x, height - 1 - it) }

    // How far from the edge the page shows whole, in dp.
    private fun fadeHeight(fromEdge: List<Int>): Double =
        fromEdge.indexOfFirst { colorDistance(it, Behind.toArgb()) <= Rounding } / PxPerDp

    private companion object {
        // Far from the page's color in both themes.
        val Behind = Color(0xFF2C5BD0)

        // A gradient can round one level each way per channel.
        const val Rounding = 3

        // The last row of a gradient isn't quite its end: a level or two a channel.
        const val Shown = 9

        // The phone's bars, in dp: the navigation bar with gestures, and with its three buttons.
        const val StatusBar = 32
        const val Gestures = 24
        const val ThreeButtons = 48

        // How far the fades go, in dp: 1.4 times the bar they go past. The page shows whole a little
        // before, as the last of a fade rounds to nothing.
        const val PastStatusBar = 44.8
        const val PastThreeButtons = 67.2
        const val LastOfFade = 1.5

        // The room beside the 282 dp pill on a screen of 411 dp, in dp.
        const val PillMargin = 64
    }
}
