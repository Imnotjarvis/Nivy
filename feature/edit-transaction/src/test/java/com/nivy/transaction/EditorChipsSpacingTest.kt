package com.nivy.transaction

import androidx.compose.foundation.ExperimentalFoundationApi
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldHaveSize
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime
import java.util.UUID

/**
 * The editor's chips stand 8 dp apart along a row, also where a chip the transaction doesn't have
 * lies between two of them. Measured on a screen wide enough to hold its chips on one row, each of
 * them filled, so each is one run of something other than the page along the row through their
 * middle.
 */
@OptIn(ExperimentalFoundationApi::class)
class EditorChipsSpacingTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `chips on a row stand 8 dp apart, also across one the transaction doesn't have`() {
        // given: no due date between the tags and the date, no rate between the card and "left out"
        val state = SampleExpense.copy(creditCards = persistentListOf(SampleVisa), leftOut = true)
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = WideWidth))

        // when
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
                UI(
                    // An existing transaction: a new one opens the amount panel at once.
                    screen = EditTransactionScreen(initialTransactionId = UUID(0, 1), type = state.transactionType),
                    state = state,
                    onEvent = {},
                )
            }
        }

        // then: the category, the tags, the date, the card and "left out"
        val chips = frames.last().chips()
        chips shouldHaveSize 5
        val gaps = chips.zipWithNext { chip, next -> next.first - chip.last - 1 }
        assertTrue("each chip stands 8 dp from the one before it: $gaps px", gaps.all { it in Gap - Blur..Gap + Blur })
    }

    // The chips along the row through the middle of the first row of chips: the first rows down the
    // frame that hold five runs as wide as a chip.
    private fun BufferedImage.chips(): List<IntRange> {
        val page = getRGB(2, 2)
        val rows = (0 until height).filter { wideRuns(it, page).size >= 5 }
        val top = rows.first()
        val bottom = rows.takeWhile { it - top == rows.indexOf(it) }.last()
        return wideRuns((top + bottom) / 2, page)
    }

    // The runs along row [y] of anything but the [page]'s color, as wide as a chip at least.
    private fun BufferedImage.wideRuns(y: Int, page: Int): List<IntRange> {
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (x in 0..width) {
            val drawn = x < width && getRGB(x, y) != page
            if (drawn && start < 0) start = x
            if (!drawn && start >= 0) {
                if (x - start >= MinChipWidth) runs += start until x
                start = -1
            }
        }
        return runs
    }
}

// A screen 900 dp wide, in px at 3.5 a dp: room for the five chips on one row.
private const val WideWidth = 3150

// 8 dp, and how far a chip's rounded end may blur it.
private const val Gap = 28
private const val Blur = 2

// A chip is wider than 40 dp.
private const val MinChipWidth = 140

/** November 7, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
