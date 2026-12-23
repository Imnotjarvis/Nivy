package com.nivy.wallet.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.nivy.ui.R
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a tap does where a total splits into parts: on its donut, a ring 50 to 112 dp from its center, and
 * on its rows.
 */
class SharesPanelTapTest : FingerTest() {
    private var picked by mutableStateOf<PickedPart?>(null)

    // The parts' names.
    private val picks = mutableListOf<String?>()
    private val opened = mutableListOf<String>()

    @Test
    fun `a tap on a slice picks its part`() {
        // given: from the top, Rent down to 6 o'clock, Food on to 9 o'clock, then Bus and Unspecified, an eighth each
        val points = listOf(1 to 80, 90 to 55, 179 to 80, 181 to 80, 269 to 107, 292 to 80, 359 to 80)

        // when: on each, with nothing picked
        onPanel { points.forEach { touch(listOf(onDonut(it))).also { picked = null } } }

        // then
        picks shouldBe listOf("Rent", "Rent", "Rent", "Food", "Food", "Bus", "Unspecified")
    }

    @Test
    fun `a tap on the slice picked, in the hole or past the edge lets go of it`() {
        // given: on Food, at the center, inside the hole's edge, and in a corner of the square around the donut
        val points = listOf(225 to 80, 0 to 0, 90 to 45, 45 to 120)

        // when: on each, with Food picked
        onPanel { points.forEach { touch(listOf(onDonut(it.also { picked = pickOf("Food") }))) } }

        // then
        picks shouldBe listOf(null, null, null, null)
    }

    @Test
    fun `the part picked comes first, and each row still opens its own part`() {
        // given
        picked = pickOf("Bus")

        // when
        val names = Parts.map { it.name }
        lateinit var fromTop: List<String>
        lateinit var selected: List<String>
        onPanel {
            fromTop = names.sortedBy { part(it).top }
            selected = names.filter { isSelected(it) }
            names.forEach { touch(listOf(part(it).center)) }
        }

        // then
        fromTop shouldBe listOf("Bus", "Rent", "Food", "Unspecified")
        selected shouldBe listOf("Bus")
        opened shouldBe names
    }

    @Test
    fun `Show all lets go of the part picked`() {
        // given
        picked = pickOf("Bus")

        // when
        onPanel { touch(listOf(part("Show all").center)) }

        // then
        picks shouldBe listOf(null)
        picked shouldBe null
    }

    // The panel, once it's at rest, touched as [finger] says.
    private fun onPanel(finger: suspend Finger.() -> Unit) = touches({
        NivyPreview {
            SharesPanel(
                title = "Where it went",
                legend = "4 categories",
                parts = Parts,
                total = 8.0,
                currency = "EUR",
                most = R.string.shares_took_the_most,
                picked = picked,
                onPick = {
                    picks += it?.let { (id) -> Parts.single { part -> part.id == id }.name }
                    picked = it
                },
                onOpen = { opened += Parts[it].name },
            )
        }
    }, finger)

    private fun pickOf(name: String) = PickedPart(Parts.single { it.name == name }.id)

    // A point of the donut: degrees clockwise from its top, and dp from its center.
    private fun onDonut(point: Pair<Int, Int>): Offset {
        val (degrees, dp) = point
        val donut = part("pie_chart")
        val angle = Math.toRadians(degrees - 90.0)
        return donut.center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (dp * donut.height / DonutHeight)
    }

    private companion object {
        val Parts = persistentListOf(
            SharePart(UUID.randomUUID(), "Rent", Color.Red, 4.0),
            SharePart(UUID.randomUUID(), "Food", Color.Blue, 2.0),
            SharePart(UUID.randomUUID(), "Bus", Color.Green, 1.0),
            SharePart(id = null, "Unspecified", Color.Gray, 1.0),
        )
        const val DonutHeight = 224
    }
}
