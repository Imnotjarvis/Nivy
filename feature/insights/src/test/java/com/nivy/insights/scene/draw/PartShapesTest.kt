package com.nivy.insights.scene.draw

import com.nivy.insights.answer.savedAmount
import com.nivy.insights.scene.NextMonth
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.insights.scene.ScenePart.Course
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the charts of a panel are drawn by: a bridge's steps, a course's lines and its months, a hundred's squares. */
class PartShapesTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun amount(label: String, value: Double) = Bridge.Amount(label, savedAmount(value, "EUR"))

    private fun course(now: Double?, tried: Double?, once: Course.Once? = null, months: Int = 12) = Course(
        adds = "Saved",
        first = NextMonth,
        months = months,
        now = now?.let { Course.Line("As now", it) },
        tried = tried?.let { Course.Line("With a cap", it) },
        once = once,
    )

    @Test
    fun `each step starts where the one before it ended, and the last is the whole difference`() {
        // given
        val bridge = Bridge(
            from = amount("October", 1_000.0),
            changes = listOf(amount("Rent", 50.0), amount("Food", -80.0)),
            to = amount("November", 970.0),
        )

        // then
        bridge.steps().map { Triple(it.label, it.from, it.to) } shouldContainExactly listOf(
            Triple("Rent", 0.0, 50.0),
            Triple("Food", 50.0, -30.0),
            Triple("November", 0.0, -30.0),
        )
    }

    @Test
    fun `a change has its sign, and none where it comes to nothing`() {
        shownChange(144.0, "EUR") shouldBe "+144.00\u00A0EUR"
        shownChange(-1.7, "EUR") shouldBe "-1.70\u00A0EUR"
        shownChange(-0.001, "EUR") shouldBe "0.00\u00A0EUR"
    }

    @Test
    fun `what's tried goes against things as now, with what happens once from its month on`() {
        // given: 100 a month as now, 150 with the cap, and a trip of 200 in the third month
        val lines = course(now = 100.0, tried = 150.0, Course.Once("Trip", 3, -200.0), months = 4).lines()

        // then
        lines.mainName shouldBe "With a cap"
        lines.main shouldContainExactly listOf(0.0, 150.0, 300.0, 250.0, 400.0)
        lines.nowName shouldBe "As now"
        lines.asNow shouldBe listOf(0.0, 100.0, 200.0, 300.0, 400.0)
        lines.more shouldBe 0.0
    }

    @Test
    fun `with nothing tried, what happens once goes against things as now, and things as now go alone`() {
        val trip = course(now = 100.0, tried = null, Course.Once("Trip", 2, -150.0), months = 3).lines()
        trip.mainName shouldBe "Trip"
        trip.main shouldContainExactly listOf(0.0, 100.0, 50.0, 150.0)
        trip.asNow shouldBe listOf(0.0, 100.0, 200.0, 300.0)
        trip.more shouldBe -150.0

        val alone = course(now = 100.0, tried = null, months = 3).lines()
        alone.mainName shouldBe "As now"
        alone.nowName.shouldBeNull()
        alone.more.shouldBeNull()
    }

    @Test
    fun `what happens now is where its line starts, and nothing is always in the chart's height`() {
        // given: 200 out now, and 200 in
        val cost = course(now = null, tried = 50.0, Course.Once("Laptop", 0, -200.0), months = 3).lines()
        val gain = course(now = null, tried = 50.0, Course.Once("Bonus", 0, 200.0), months = 3).lines()

        // then
        cost.main shouldContainExactly listOf(-200.0, -150.0, -100.0, -50.0)
        cost.low to cost.high shouldBe (-200.0 to 0.0)
        gain.main shouldContainExactly listOf(200.0, 250.0, 300.0, 350.0)
        gain.low to gain.high shouldBe (0.0 to 350.0)
    }

    @Test
    fun `lines that stay at nothing still have a height to be drawn on`() {
        val lines = course(now = 0.0, tried = 0.0).lines()
        lines.low shouldBe 0.0
        lines.high shouldBeGreaterThan lines.low
    }

    @Test
    fun `the last month is always named, those before it as far apart as they have room`() {
        namedMonths(months = 12, every = 3) shouldContainExactly listOf(3, 6, 9, 12)
        // the 12th would be nearer to the last than the others are to each other
        namedMonths(months = 14, every = 6) shouldContainExactly listOf(6, 14)

        namedEvery(months = 5) { true } shouldBe 1
        namedEvery(months = 12) { true } shouldBe 3
        namedEvery(months = 24) { true } shouldBe 6
        namedEvery(months = 12) { it >= 5 } shouldBe 6
        // with room for the last alone
        namedEvery(months = 3) { false } shouldBe 3
    }

    @Test
    fun `parts of a hundred come to what their shares do`() {
        // thirds: one of them has the one more
        ofHundred(List(3) { 1.0 / 3 }).sum() shouldBe 100
        ofHundred(listOf(0.367, 0.208, 0.163, 0.262)) shouldContainExactly listOf(37, 21, 16, 26)
        // some of it left over, and one too small for a square
        ofHundred(listOf(0.5, 0.001)) shouldContainExactly listOf(50, 0)
        ofHundred(listOf(0.0, 0.0)) shouldContainExactly listOf(0, 0)
    }
}
