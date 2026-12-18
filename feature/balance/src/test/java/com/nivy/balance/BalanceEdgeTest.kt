package com.nivy.balance

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

class BalanceEdgeTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `cards scroll behind both bars and the ends of the page stay clear`() {
        draw(0)
        assertFalse("At the top", hasContent(0))

        // The day-by-day and daily spending charts cross the two edges here.
        draw(780)
        assertTrue("Behind the status bar", hasContent(0))
        assertTrue("Behind the gesture bar", hasContent(frame.height - 1))

        draw(100_000)
        assertFalse("At the bottom", hasContent(frame.height - 1))
    }

    private fun draw(scroll: Int) {
        paparazzi.snapshot {
            WithNavigationBar(24.dp, statusBar = 32.dp) {
                NivyPreview(timeProvider = BalanceSample.November9) {
                    val offset = with(LocalDensity.current) { scroll.dp.roundToPx() }
                    UI(state = BalanceSample.State, scrollState = rememberScrollState(offset))
                }
            }
        }
    }

    private fun hasContent(y: Int) = (0 until frame.width).any { frame.getRGB(it, y) != frame.getRGB(0, y) }
}
