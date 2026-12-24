package com.nivy.insights.scene.draw

import com.nivy.insights.answer.savedAmount
import com.nivy.insights.scene.ScenePart.Flow.Stream
import io.kotest.matchers.collections.shouldBeSortedWith
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where the bars, the streams and the labels of a flow go: in points here, 8 to a bar and a gap, 272 tall. */
class FlowPlanTest {
    private fun stream(label: String, amount: Double, vararg parts: Stream) =
        Stream(label, savedAmount(amount, "EUR"), parts = parts.toList())

    // 1,000 in: 800 spent, on rent and on food, and 200 left.
    private val income = stream(
        "Income",
        1_000.0,
        stream("Spent", 800.0, stream("Rent", 500.0), stream("Food", 300.0)),
        stream("Left", 200.0),
    )

    // Each stream's label 60 wide and 32 tall.
    private fun planned(whole: Stream, width: Float): FlowPlan? =
        flowPlan(whole, width, Sizes, whole.inOrder.map { LabelSize(width = 60f, height = 32f) })

    private fun FlowPlan.node(label: String): FlowNode = nodes.single { it.stream.label == label }

    @Test
    fun `a stream is as tall as its amount all the way, and what comes in goes out`() {
        // when
        val plan = planned(income, width = 340f).shouldNotBeNull()

        // then: 256 points, 272 less two gaps, for the 1,000
        plan.height shouldBe 272f
        plan.nodes.map { it.stream.label } shouldContainExactly listOf("Income", "Spent", "Rent", "Food", "Left")
        plan.node("Income").height shouldBe (256f plusOrMinus Hair)
        plan.node("Spent").height shouldBe (204.8f plusOrMinus Hair)
        plan.ribbons.filter { it.startX == Sizes.node }.map { it.height }.sum() shouldBe (256f plusOrMinus Hair)
        plan.ribbons.filter { it.stream.label == "Rent" }.map { it.height }.distinct() shouldContainExactly
            listOf(plan.node("Rent").height)
    }

    @Test
    fun `the ends are a gap apart at least, their labels too, however little they are`() {
        // given: two of next to nothing, and one of nothing
        val whole = stream(
            "Spent",
            1_000.0,
            stream("Rent", 998.0),
            stream("Coffee", 1.5),
            stream("Gum", 0.5),
            stream("Gifts", 0.0),
        )

        // when
        val plan = planned(whole, width = 340f).shouldNotBeNull()

        // then
        val ends = plan.nodes.drop(1)
        ends.zipWithNext { above, below -> below.labelTop - (above.labelTop + 32f) }.forEach {
            it shouldBeGreaterThanOrEqual Sizes.gap - Hair
        }
        ends.shouldBeSortedWith(compareBy { it.top })
        (ends.last().labelTop + 32f) shouldBeLessThanOrEqual plan.height + Hair
    }

    @Test
    fun `the whole's label is beside its bar, or over it all where the streams have no room beside it`() {
        // beside: the bars at 0, at the end of the label, and by the ends' labels
        planned(income, width = 340f).shouldNotBeNull().run {
            nodes.map { it.x }.distinct() shouldContainExactly listOf(0f, 84f, 264f)
            node("Income").labelX shouldBe 16f
            node("Income").labelTop shouldBeGreaterThanOrEqual node("Income").top
        }

        // over it all, everything else as much lower
        planned(income, width = 220f).shouldNotBeNull().run {
            node("Income").labelX shouldBe 0f
            node("Income").labelTop shouldBe 0f
            node("Rent").top shouldBe (40f plusOrMinus Hair)
            height shouldBe (312f plusOrMinus Hair)
            // the middle's label ends a gap before the ends
            node("Spent").labelX + 60f shouldBeLessThanOrEqual node("Rent").x - Sizes.gap
        }

        // no room for a stream to be seen
        planned(income, width = 190f).shouldBeNull()
    }

    @Test
    fun `a stream straight to its end sweeps past what splits on once, and is level by it between two`() {
        // one splits on, over the one that goes straight
        planned(income, width = 340f).shouldNotBeNull().ribbons.single { it.stream.label == "Left" }.run {
            levelX shouldBe endX
        }

        // between two that do
        val between = stream(
            "Income",
            1_000.0,
            stream("Home", 400.0, stream("Rent", 300.0), stream("Power", 100.0)),
            stream("Left", 200.0),
            stream("Life", 400.0, stream("Food", 300.0), stream("Fun", 100.0)),
        )
        planned(between, width = 340f).shouldNotBeNull().run {
            ribbons.single { it.stream.label == "Left" }.levelX shouldBe node("Home").x
        }
    }

    private companion object {
        val Sizes = FlowSizes(node = 8f, gap = 8f, height = 272f, least = 32f)

        // What adding Floats up may be off by.
        const val Hair = 0.01f
    }
}
