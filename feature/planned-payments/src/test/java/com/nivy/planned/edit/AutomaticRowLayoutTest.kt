package com.nivy.planned.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime
import java.util.Locale

/**
 * The Add automatically block lines up with the schedule's above it, as the editor stacks them:
 * its icon's middle under the schedule's, its title starting where Planned start at does.
 * Measured on the blocks as they're drawn.
 */
class AutomaticRowLayoutTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the automatic row's icon and title line up with the schedule's above it`() {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    RecurringRule(
                        startDate = LocalDateTime.of(2026, 12, 15, 9, 0),
                        intervalN = 1,
                        intervalType = IntervalType.MONTH,
                        oneTime = false,
                        endDate = null,
                        onShowRecurringRuleModal = {},
                    )
                    Spacer(Modifier.height(12.dp))
                    AutomaticRow(automatic = true, onAutomaticChange = {})
                }
            }
        }
        val image = frame!!
        val blocks = image.blocks()
        assertEquals("blocks", 2, blocks.size)
        val (schedule, automatic) = blocks.map { image.lineUp(it) }

        // 1 dp, the Pixel 6 Pro's 3.5 pixels: two letters, or two drawings, don't start alike in
        // their boxes (Planned's P is drawn 2 px after Add's A).
        assertEquals("icon's middle (px)", schedule.iconMiddle, automatic.iconMiddle, 3.5)
        assertEquals("title's first column (px)", schedule.textStart.toDouble(), automatic.textStart.toDouble(), 3.5)
    }
}

/** Where a block's drawing starts: the middle of its icon, and the first column of its text. */
private data class LineUp(val iconMiddle: Double, val textStart: Int)

// The blocks, top to bottom, as ranges of rows: where the frame's middle column isn't the page.
private fun BufferedImage.blocks(): List<IntRange> {
    val page = getRGB(0, 0)
    val rows = (0 until height).filter { y -> getRGB(width / 2, y) != page }
    return rows.fold(mutableListOf()) { blocks, y ->
        val last = blocks.lastOrNull()
        if (last != null && last.last == y - 1) blocks[blocks.lastIndex] = last.first..y else blocks += y..y
        blocks
    }
}

// The block's ink, dark on its light background: from the left, the icon's columns, then a gap,
// then the text's.
private fun BufferedImage.lineUp(rows: IntRange): LineUp {
    val inked = (0 until width).filter { x -> rows.any { y -> luminance(getRGB(x, y)) < INK } }
    val iconColumns = 1 + inked.zipWithNext().takeWhile { (a, b) -> b == a + 1 }.size
    return LineUp(
        iconMiddle = (inked.first() + inked[iconColumns - 1]) / 2.0,
        textStart = inked[iconColumns],
    )
}

private fun luminance(argb: Int): Double {
    val red = argb shr 16 and 0xFF
    val green = argb shr 8 and 0xFF
    val blue = argb and 0xFF
    return 0.299 * red + 0.587 * green + 0.114 * blue
}

// Darker than this is ink: the light theme's text and icons are near black, its blocks near white.
private const val INK = 110
