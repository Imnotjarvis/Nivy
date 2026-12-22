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
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * What scrolls under a page's foot fades into the page's own color, so where nothing's under it the
 * fade can't be seen: not as a band lighter than the page, as one into the sheets' color is in dark.
 * Measured on every pixel, over an empty page and over one of another color.
 */
@RunWith(TestParameterInjector::class)
class PageFadesTest {
    private var frame: BufferedImage? = null
    private var page = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    enum class Fade {
        UnderMainAction,
        AtTheFoot,
    }

    @Test
    fun `over an empty page the fade can't be seen`(
        @TestParameter fade: Fade,
        @TestParameter("LIGHT", "DARK") theme: Theme,
    ) {
        // when
        val image = render(fade, theme, behind = null)

        // then
        val furthest = image.pixels().maxOf { colorDistance(it, page) }
        assertTrue("$theme, $fade: a pixel is $furthest from the page's color", furthest <= Rounding)
    }

    @Test
    fun `what's under the fade is gone at the screen's foot`(
        @TestParameter fade: Fade,
        @TestParameter("LIGHT", "DARK") theme: Theme,
    ) {
        // when
        val image = render(fade, theme, behind = Behind)

        // then
        val foot = colorDistance(image.getRGB(image.width / 2, image.height - 1), page)
        val untouched = colorDistance(image.getRGB(image.width / 2, 0), Behind.toArgb())
        assertTrue("$theme, $fade: the foot is $foot from the page's color", foot <= Shown)
        assertTrue("$theme, $fade: the top is $untouched from what's there", untouched <= Rounding)
    }

    private fun render(fade: Fade, theme: Theme, behind: Color?): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = theme) {
                val background = MaterialTheme.colorScheme.background
                page = background.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize().background(behind ?: background)) {
                    Drawn(fade)
                }
            }
        }
        return frame!!
    }

    @Composable
    private fun BoxWithConstraintsScope.Drawn(fade: Fade) = when (fade) {
        // As tall as its button, which would be in the way.
        Fade.UnderMainAction -> MainActionBar(bottomInset = 0.dp) { Spacer(Modifier.height(48.dp)) }
        Fade.AtTheFoot -> GradientCutBottom()
    }

    private fun BufferedImage.pixels(): Sequence<Int> =
        getRGB(0, 0, width, height, null, 0, width).asSequence()

    private companion object {
        // Far from the page's color in both themes.
        val Behind = Color(0xFF2C5BD0)

        // A gradient can round one level each way per channel.
        const val Rounding = 3

        // The last row of a gradient isn't quite its end: a level or two a channel.
        const val Shown = 9
    }
}
