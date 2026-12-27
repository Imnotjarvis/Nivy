package com.nivy.reports.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** The net worth's chart over a year on a narrow phone, with its amounts and without them. */
class NetWorthHiddenRoomTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `hiding amounts leaves the chart as tall as it is, in the largest text too`() {
        // given: the bubble's lines wrap in the largest text, those with an amount only while it shows
        val usual = height(textSize = 1f, hidden = false)
        val largest = height(textSize = 2f, hidden = false)
        largest shouldBeGreaterThan usual

        // then
        height(textSize = 1f, hidden = true) shouldBe usual
        height(textSize = 2f, hidden = true) shouldBe largest
    }

    // The panel's height while July 2026 is picked, in pixels.
    private fun height(textSize: Float, hidden: Boolean): Int {
        var height = 0
        val detail = TrendsSample.Detail.copy(outlook = null)
        AmountPrivacy.hidden = hidden
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 2_400).copy(fontScale = textSize))
        paparazzi.snapshot {
            NivyPreview(timeProvider = TrendsSample.November9) {
                Box(Modifier.onSizeChanged { height = it.height }) {
                    NetWorthPanel(detail, selected = 7, currency = "EUR", onSelect = {})
                }
            }
        }
        return height
    }
}
