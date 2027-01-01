package com.nivy.transactions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.nivy.design.system.colors.expenseRed
import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.transactions.insights.LentSample.planned
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeInRange
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

/** The red bar along a day below zero, in what's scheduled on an account. */
class RedBarTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `it runs along the day's start, from its name to its last payment, however long their names`() {
        // given
        val name = "Savings for the new house, the garden and the car"
        val day = ahead(10.0, listOf(planned(dec(10), name, -80.0), planned(dec(10), name, -40.0)))

        LayoutDirection.entries.forEach { direction ->
            // when
            paparazzi.snapshot {
                NivyPreview(timeProvider = Asked) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) { ScheduledDays(day) }
                }
            }

            // then: no longer than the words are, less than a line over and under them
            withClue(direction) {
                val middle = px(2)
                val start = if (direction == LayoutDirection.Ltr) middle else frame.width - middle
                val bar = rows(start..start) { colorDistance(it, Red) < Same }.runs()
                val page = frame.getRGB(middle, frame.height - 1)
                val words = rows(px(8)..frame.width - px(8)) { colorDistance(it, page) > Same }
                bar shouldHaveSize 1
                words.first() - bar.single().first shouldBeInRange 0..px(8)
                bar.single().last - words.last() shouldBeInRange 0..px(8)
            }
        }
    }

    // The rows of the frame with a pixel that [matches] in these [columns].
    private fun rows(columns: IntRange, matches: (Int) -> Boolean): List<Int> =
        (0 until frame.height).filter { y -> columns.any { x -> matches(frame.getRGB(x, y)) } }

    private fun px(dp: Int) = (dp * PxPerDp).roundToInt()

    private companion object {
        val Red = expenseRed(Color.White).toArgb()
        const val Same = 30
    }
}
