package com.nivy.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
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
import java.awt.image.BufferedImage

class PillOverPageTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var background = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the page stays whole beside the pill, and fades across the screen under the navigation bar`() {
        listOf(Theme.LIGHT, Theme.DARK).forEach { theme ->
            val image = render(theme) { Box(Modifier.fillMaxSize().background(Page)) }
            val top = image.height - px(NavigationBar + BarHeight)
            val full = colorDistance(Page.toArgb(), background)
            val beside = image.height - px(NavigationBar + PillBottom) - px(PillHeight / 2)
            val outside = (PhonePillMargin * PxPerDp).toInt() - px(2)
            // The gradient can round one level each way per channel across a row.
            (top until image.height).forEach { y ->
                val difference = colorDistance(image.getRGB(1, y), image.getRGB(outside, y))
                assertTrue("$theme: no shadow beside the pill, at $y", difference <= 3)
            }
            listOf(1, image.width - 2).forEach { x ->
                fun remaining(y: Int) = colorDistance(image.getRGB(x, y), background)
                val above = remaining(top - 1)
                val middle = remaining(beside)
                val navigation = remaining(image.height - px(NavigationBar))
                val bottom = remaining(image.height - 1)
                assertEquals("$theme: unchanged above the bar", full, above)
                assertEquals("$theme: unchanged beside the pill", full, middle)
                assertTrue("$theme: gradual fade over navigation", navigation in (bottom + 1) until full)
                assertTrue("$theme: page still visible under navigation", bottom in 1 until full / 2)
            }
        }
    }

    @Test
    fun `the pill is the surface inside a 1 dp edge, apart from a card of its grey behind it`() {
        listOf(Theme.LIGHT, Theme.DARK).forEach { theme ->
            // when
            val image = render(theme) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(CardHeight.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }

            // then
            val bottom = image.height - px(NavigationBar)
            // Measure the straight edges across the middle and between the two middle tabs.
            val middle = bottom - px(PillBottom + PillHeight / 2)
            val betweenTabs = image.width / 2 - px(31)
            val xs = (0 until image.width).filter { image.getRGB(it, middle) == surface }
            val ys = (bottom - px(BarHeight) until bottom).filter { image.getRGB(betweenTabs, it) == surface }
            assertDp("$theme: the pill's fill's start", PhonePillMargin + Edge, dp(xs.first()))
            assertDp("$theme: its end, from the screen's", PhonePillMargin + Edge, dp(image.width - (xs.last() + 1)))
            assertDp("$theme: top above navigation", PillBottom + PillHeight - Edge, dp(bottom - ys.first()))
            assertDp("$theme: bottom above navigation", PillBottom + Edge, dp(bottom - (ys.last() + 1)))
        }
    }

    // Home's bar over [behind], the page.
    private fun render(theme: Theme, behind: @Composable BoxScope.() -> Unit): BufferedImage {
        paparazzi.snapshot {
            WithNavigationBar(NavigationBar.dp, statusBar = StatusBar.dp) {
                NivyPreview(theme = theme) {
                    surface = MaterialTheme.colorScheme.surface.toArgb()
                    background = MaterialTheme.colorScheme.background.toArgb()
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize(), content = behind)
                        SampleBottomBar()
                    }
                }
            }
        }
        return frame!!
    }

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Tolerance)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    private fun dp(px: Int) = px / PxPerDp
}

// A page of a color of its own, far from the theme's; a block of the cards' grey, taller than the bar.
private val Page = Color(0xFF2C5BD0)
private const val CardHeight = 120

private const val BarHeight = 80
private const val PillHeight = 59
private const val PillBottom = 4
private const val NavigationBar = 24
private const val StatusBar = 32

// The pill's edge, around its fill, in dp.
private const val Edge = 1.0

// Room on a measured edge, in dp, for a pixel's blend.
private const val Tolerance = 0.5
