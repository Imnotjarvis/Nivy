package com.nivy.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nivy.transactions.insights.LentSample
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where a finger holds a day on the next days' strip, on a 411 dp phone and on one 360 dp wide. */
class NextDaysStripTest : FingerTest() {
    override var phone = phoneAt2x()
    private val held = mutableListOf<Int?>()

    @Test
    fun `a finger holds the cell it's on, and the end cells a little past their outer edges too`() {
        val last = NextDaysCount - 1
        val days = listOf(0, 1, 14, last - 1, last)

        listOf(phoneAt2x(), NarrowPhone).forEach { phone ->
            // given
            this.phone = phone
            held.clear()

            // when: on both edges of a cell and its middle, then 5 dp past each end, at two pixels a dp
            touches(strip) {
                val strip = part("next_days_strip")
                val gap = 2 * 2f
                val cell = (strip.width - gap * last) / NextDaysCount
                val onCells = days.flatMap { day ->
                    val left = strip.left + day * (cell + gap)
                    listOf(left, left + cell / 2, left + cell)
                }
                val pastEnds = listOf(strip.left - 5 * 2f, strip.right + 5 * 2f)
                (onCells + pastEnds).forEach { touch(listOf(Offset(it, strip.center.y))) }
            }

            // then
            held.filterNotNull() shouldBe days.flatMap { listOf(it, it, it) } + listOf(0, last)
        }
    }

    private val strip = @Composable {
        NivyPreview {
            Box(Modifier.padding(32.dp)) { DayStrip(daysAhead(LentSample.KeptAbove), onHold = { held += it }) }
        }
    }
}
