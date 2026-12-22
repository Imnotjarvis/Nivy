package com.nivy.reports.trends

import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The phone's ticks as the target is dragged across a month ahead, seen face on. */
class TrendsAheadTicksTest : FingerTest() {
    private val outlook = checkNotNull(TrendsSample.Detail.outlook)

    @Test
    fun `the target ticks as it passes the month's low, middle and high, not at every amount`() {
        // given
        val targets = mutableListOf<Double>()

        // when: from one end of the line to the other
        touch({
            NivyPreview(timeProvider = TrendsSample.November9) {
                FaceChart(
                    month = outlook.spread.first(),
                    band = outlook.months.first(),
                    target = outlook.months.first().likely,
                    targetLabel = "",
                    snap = { it },
                    onBack = {},
                    onTarget = { targets += it },
                    modifier = Modifier.testTag(Chart),
                )
            }
        }) { listOf(part(Chart).at(0.01f), part(Chart).at(0.99f)) }

        // then
        targets shouldBe targets.sorted()
        felt shouldBe List(3) { HapticFeedbackType.SegmentFrequentTick }
    }

    private companion object {
        const val Chart = "chart"
    }
}
