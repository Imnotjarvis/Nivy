package com.nivy.balance.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.nivy.balance.BalanceSample
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveSize
import org.junit.Rule
import org.junit.Test

/** Day by day's panel as a finger goes along it: what's read takes the legend's place, and the chart stays put. */
class DayHeldTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Test
    fun `the panel is as tall with no day held, one gone by or one planned, with a forecast and without`() {
        val detail = checkNotNull(BalanceSample.State.detail)
        listOf(822 to 1f, 720 to 1f, 720 to 1.3f).forEach { (width, textSize) ->
            listOf(detail, detail.copy(outlook = null)).forEach { shown ->
                // when
                val heights = listOf(null, 0, 8, 17, 29).map { held -> height(width, textSize, shown, held) }

                // then
                withClue("$width pixels wide, text $textSize times as large: $heights") {
                    heights.distinct() shouldHaveSize 1
                }
            }
        }
    }

    // In pixels.
    private fun height(width: Int, textSize: Float, detail: MonthDetail, held: Int?): Int {
        var height = 0
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = width).copy(fontScale = textSize))
        paparazzi.snapshot {
            NivyPreview(timeProvider = BalanceSample.November9) {
                Box(Modifier.onSizeChanged { height = it.height }) {
                    DayByDayPanel(detail, currency = "EUR", held = held)
                }
            }
        }
        return height
    }
}
