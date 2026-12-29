package com.nivy.wallet.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.horizontalSwipeListener
import com.nivy.wallet.utils.rememberSwipeListenerState
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The phone's ticks under a finger on a chart: along a line of points, 30 dp from one to the next, and
 * across bars of six months.
 */
class ChartTicksTest : FingerTest() {
    private val held = mutableListOf<Int?>()
    private val picked = mutableListOf<Int>()

    @Test
    fun `along a line, each point the finger moves to ticks, and the one it's put down on doesn't`() {
        // when
        touch({ Line(points = 11) }) { listOf(part(Chart).at(0.2f), part(Chart).at(0.6f)) }

        // then
        held.distinct() shouldBe listOf(2, 3, 4, 5, 6, null)
        felt shouldBe ticks(4)
    }

    @Test
    fun `back along a line, the same points tick again`() {
        // when
        touch({ Line(points = 11) }) { listOf(0.2f, 0.5f, 0.2f).map { part(Chart).at(it) } }

        // then
        felt shouldBe ticks(6)
    }

    @Test
    fun `a press on a line holds its point in silence`() {
        // when
        touch({ Line(points = 11) }) { listOf(part(Chart).at(0.5f)) }

        // then
        held shouldBe listOf(5, null)
        felt shouldBe emptyList()
    }

    @Test
    fun `a page scrolled from its line is silent`() {
        // given
        val scroll = ScrollState(initial = 0)

        // when
        touch({
            Column(Modifier.verticalScroll(scroll)) {
                Line(points = 11)
                Spacer(Modifier.height(2_000.dp))
            }
        }) { listOf(part(Chart).at(across = 0.5f, down = 0.9f), part(Chart).at(across = 0.6f, down = 0.1f)) }

        // then
        scroll.value shouldBeGreaterThan 0
        held shouldBe listOf(5, null)
        felt shouldBe emptyList()
    }

    @Test
    fun `points too close to tell apart tick only at a new mark`() {
        // when: from the 20th of 200 points to the 140th, with a mark every 50
        touch({ Line(points = 201, mark = { it / 50 }) }) { listOf(part(Chart).at(0.1f), part(Chart).at(0.7f)) }

        // then: past 50 and 100
        felt shouldBe ticks(2)
    }

    @Test
    fun `points not evenly apart are held where they are on the chart, inside what takes the finger`() {
        // given: the chart is from 20 dp to 220 of the 300
        val places = listOf(0f, 0.25f, 0.75f)

        // when: from past its start to past its end
        touch({ Line(places, before = 20.dp, after = 80.dp) }) {
            listOf(0f, 0.95f).map { part(Chart).at(it) }
        }

        // then
        held.distinct() shouldBe listOf(0, 1, 2, null)
        felt shouldBe ticks(2)
    }

    @Test
    fun `points a finger can't tell apart are each held on its way`() {
        // when: ten of them within 3 dp
        touch({ Line(places = List(10) { 0.5f + it * 0.001f }) }) { listOf(0.3f, 0.7f).map { part(Chart).at(it) } }

        // then
        held.distinct() shouldBe List(10) { it } + null
        felt shouldBe ticks(9)
    }

    @Test
    fun `with no point to hold, a swipe behind the chart still doesn't get the finger's move`() {
        // given
        var swipes = 0

        // when: on the chart, then under it
        touches({
            Column(
                Modifier.horizontalSwipeListener(150, rememberSwipeListenerState(), onSwipeLeft = { swipes++ })
            ) {
                Line(places = emptyList())
                Spacer(Modifier.size(300.dp).testTag("under"))
            }
        }) {
            touch(listOf(0.9f, 0.1f).map { part(Chart).at(it) })
            swipes shouldBe 0
            touch(listOf(0.9f, 0.1f).map { part("under").at(it) })
        }

        // then
        swipes shouldBe 1
        held.distinct() shouldBe listOf(null)
        felt shouldBe emptyList()
    }

    @Test
    fun `across bars, each month the finger moves to ticks`() {
        // when: from the middle of the second to the middle of the fifth
        touch({ Bars() }) { listOf(1, 4).map { part(BarsChart).at((it + 0.5f) / Months) } }

        // then
        picked.distinct() shouldBe listOf(1, 2, 3, 4)
        felt shouldBe ticks(3)
    }

    @Test
    fun `a tap picks a month in silence`() {
        // when
        touch({ Bars() }) { listOf(part(BarsChart).at(3.5f / Months)) }

        // then
        picked shouldBe listOf(3)
        felt shouldBe emptyList()
    }

    @Composable
    private fun Line(points: Int, mark: (Int) -> Int = { it }) {
        Box(
            Modifier
                .size(width = 300.dp, height = 160.dp)
                .testTag(Chart)
                .holdPoints(points, 0 until points, LocalHapticFeedback.current, mark) { held += it }
        )
    }

    @Composable
    private fun Line(places: List<Float>, before: Dp = 0.dp, after: Dp = 0.dp) {
        Box(
            Modifier
                .size(width = 300.dp, height = 160.dp)
                .testTag(Chart)
                .holdPoints(places, LocalHapticFeedback.current, before, after) { held += it }
        )
    }

    @Composable
    private fun Bars() = NivyPreview {
        PairedBars(
            income = List(Months) { 2_400.0 },
            expenses = List(Months) { 1_800.0 },
            selected = null,
            onSelect = { picked += it },
        )
    }

    private fun ticks(count: Int) = List(count) { HapticFeedbackType.SegmentFrequentTick }

    private companion object {
        const val Chart = "chart"
        const val BarsChart = "income_expense_chart"
        const val Months = 6
    }
}
