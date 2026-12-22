package com.nivy.piechart

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** What a tap on the donut reports, its ring 50 to 112 dp from its center. */
class PieChartTapTest : FingerTest() {
    // From the top: Rent down to 6 o'clock, Food on to 9 o'clock, then Bus and Gym, an eighth each.
    private val slices = listOf("Bus" to 1.0, "Rent" to 4.0, "Gifts" to 0.0, "Food" to 2.0, "Gym" to 1.0)
        .map { (item, amount) -> PieSlice(item, Color.Red, amount) }
        .toImmutableList()

    @Test
    fun `a tap reports the slice under it`() {
        // when
        val reported = tap(1 to 80, 90 to 55, 179 to 80, 181 to 80, 269 to 107, 292 to 80, 359 to 80)

        // then
        reported shouldBe listOf("Rent", "Rent", "Rent", "Food", "Food", "Bus", "Gym")
    }

    @Test
    fun `a tap in the hole or past the edge reports none`() {
        // when: at the center, inside the hole's edge, and in a corner of the square around the donut
        val reported = tap(0 to 0, 90 to 45, 45 to 120)

        // then
        reported shouldBe listOf(null, null, null)
    }

    // What the donut reports as each of [points] is tapped: degrees clockwise from its top, and dp
    // from its center.
    private fun tap(vararg points: Pair<Int, Int>): List<String?> {
        val reported = mutableListOf<String?>()
        touches({
            NivyPreview {
                Box(Modifier.testTag(Donut)) {
                    PieChart(slices = slices, selected = null, onSliceClick = { reported += it })
                }
            }
        }) {
            val donut = part(Donut)
            points.forEach { (degrees, dp) ->
                val angle = Math.toRadians(degrees - 90.0)
                val outward = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                touch(listOf(donut.center + outward * (dp * donut.height / DonutHeight)))
            }
        }
        return reported
    }

    private companion object {
        const val Donut = "donut"
        const val DonutHeight = 224
    }
}
