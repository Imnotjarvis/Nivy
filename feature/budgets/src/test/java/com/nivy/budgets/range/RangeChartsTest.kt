package com.nivy.budgets.range

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.bucketColor
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.MediumBlack
import com.nivy.design.system.colors.MediumWhite
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.BarLook
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.time.LocalDate

/**
 * How a range's bars are placed and named: the month or year a part is, how high the bars go, their
 * greys, how each part's bar looks and which keys name what they draw, and how the buckets so far
 * stand on their baseline.
 */
class RangeChartsTest {
    @After
    fun tearDown() {
        ColorMode.minimal = false
        ColorMode.dark = false
    }

    @Test
    fun `a part is the month its first day belongs to, by the day months start on`() {
        // Months from the 1st: a part cut to start on the 20th is still its month.
        partPoint(part(LocalDate.of(2026, 9, 20)), ChartStep.Month, startDayOfMonth = 1) shouldBe
            LocalDate.of(2026, 9, 1)
        // Months from the 10th: the 10th starts October's, the 5th is still September's.
        partPoint(part(LocalDate.of(2026, 10, 10)), ChartStep.Month, startDayOfMonth = 10) shouldBe
            LocalDate.of(2026, 10, 1)
        partPoint(part(LocalDate.of(2026, 10, 5)), ChartStep.Month, startDayOfMonth = 10) shouldBe
            LocalDate.of(2026, 9, 1)
        // A start day past a month's end is its last day, as the months are counted.
        partPoint(part(LocalDate.of(2026, 2, 28)), ChartStep.Month, startDayOfMonth = 31) shouldBe
            LocalDate.of(2026, 2, 1)
    }

    @Test
    fun `a year's part is the year of its first month`() {
        partPoint(part(LocalDate.of(2024, 3, 15)), ChartStep.Year, startDayOfMonth = 1) shouldBe
            LocalDate.of(2024, 1, 1)
        // January 5th, with months from the 10th, is December's: the year before.
        partPoint(part(LocalDate.of(2024, 1, 5)), ChartStep.Year, startDayOfMonth = 10) shouldBe
            LocalDate.of(2023, 1, 1)
    }

    @Test
    fun `in minimal colors the four buckets are four greys, each standing out from the panels`() {
        ColorMode.minimal = true
        for ((dark, panel) in listOf(false to MediumWhite, true to MediumBlack)) {
            ColorMode.dark = dark
            val colors = Bucket.entries.map { bucketColor(it) }

            colors.shouldBeUnique()
            colors.forEach { contrast(it, panel) shouldBeGreaterThanOrEqual GraphicsContrast }
        }
    }

    @Test
    fun `with the salary hidden, the bars are of what went out alone`() {
        SalaryBar(salary = 2_000.0, stack = listOf(560.0, 300.0, 400.0, 219.2)).outOnly() shouldBe
            SalaryBar(salary = 0.0, stack = listOf(560.0, 300.0, 0.0, 219.2))
        SoFarBar(invested = 300.0, setAside = 400.0, notSpent = -180.0).investedOnly() shouldBe
            SoFarBar(invested = 300.0, setAside = 0.0, notSpent = 0.0)
    }

    @Test
    fun `the buckets so far stand on the bottom while none went below zero`() {
        // given June and July of the mock-ups' sample, and a month still to come
        val scale = soFarScale(listOf(SoFarBar(300.0, 420.0, 180.0), SoFarBar(600.0, 830.0, 100.0), null), Tall, Sliver)

        // then: the tallest, 1,530, reaches a little under the top
        scale.baseline shouldBe Tall
        (1_530 * scale.perAmount) shouldBeLessThan Tall
        (1_530 * scale.perAmount) shouldBeGreaterThan Tall * 0.9f
    }

    @Test
    fun `below zero, the baseline rises for the deepest to hang under it`() {
        // given July 500 below zero
        val scale = soFarScale(listOf(SoFarBar(300.0, 420.0, 180.0), SoFarBar(600.0, 830.0, -500.0)), Tall, Sliver)

        // then: what's above zero fits over the baseline, the 500 under it
        scale.baseline shouldBeLessThan Tall
        (1_430 * scale.perAmount) shouldBeLessThan scale.baseline
        (500 * scale.perAmount) shouldBeLessThan Tall - scale.baseline
    }

    @Test
    fun `however little went below zero, a sliver of it has room under the baseline`() {
        // when
        val scale = soFarScale(listOf(SoFarBar(3_000.0, 4_000.0, -1.0)), Tall, Sliver)

        // then
        (Tall - scale.baseline) shouldBe (Sliver plusOrMinus 0.01f)
        (7_000 * scale.perAmount) shouldBeLessThan scale.baseline
    }

    @Test
    fun `a stacked part with something in it is a sliver at least, one with nothing has none`() {
        stackHeights(listOf(100.0, 0.0, 0.5), perAmount = 0.5f, least = Sliver, room = Tall) shouldBe
            listOf(50f, 0f, Sliver)
    }

    @Test
    fun `slivers that would lift a bar past the top come off its tallest part`() {
        // 150 and two slivers, in 155
        stackHeights(listOf(300.0, 1.0, 1.0), perAmount = 0.5f, least = Sliver, room = 155f) shouldBe
            listOf(147f, Sliver, Sliver)
    }

    @Test
    fun `a whole part is filled`() {
        // when
        val look = WholeMonth.look

        // then
        look shouldBe BarLook.Whole
    }

    @Test
    fun `a part that isn't finished yet is light-filled, running or still to come`() {
        // given the running month, on a day and on its last, the range's cut of it, and a month to come
        val parts = listOf(
            monthPart(elapsed = 0.5, running = true),
            monthPart(elapsed = 1.0, running = true),
            monthPart(months = 0.5, elapsed = 0.25, running = true, cut = true),
            MonthToCome,
        )

        // when
        val looks = parts.map { it.look }

        // then
        looks shouldBe List(parts.size) { BarLook.NotFinishedYet }
    }

    @Test
    fun `a part that's finished but that the range has only part of is outlined`() {
        // when
        val look = CutMonthOver.look

        // then
        look shouldBe BarLook.PartOf
    }

    @Test
    fun `a chart's keys are the looks its bars take besides filled, the one not finished yet first`() {
        // given a month cut and finished, a whole one and the running one
        val parts = listOf(CutMonthOver, WholeMonth, RunningMonth)

        // when
        val keys = partLookKeys(parts.map { it.look }) { true }

        // then
        keys shouldBe listOf(BarLook.NotFinishedYet, BarLook.PartOf)
    }

    @Test
    fun `a chart whose bars are all whole has no keys`() {
        // when
        val keys = partLookKeys(listOf(WholeMonth, WholeMonth).map { it.look }) { true }

        // then
        keys.shouldBeEmpty()
    }

    @Test
    fun `a part the chart draws no bar for adds no key`() {
        // given a whole month, then the running one and one to come, which spent nothing yet
        val parts = listOf(WholeMonth, RunningMonth, MonthToCome)

        // when
        val keys = partLookKeys(parts.map { it.look }) { it == 0 }

        // then
        keys.shouldBeEmpty()
    }

    @Test
    fun `a so-far bar is drawn while it holds something, above zero or under it`() {
        // given what a part's buckets hold: nothing yet, something invested, something set aside, and
        // what isn't spent above zero and under it
        val bars = listOf(
            SoFarBar(invested = 0.0, setAside = 0.0, notSpent = 0.0),
            SoFarBar(invested = 300.0, setAside = 0.0, notSpent = 0.0),
            SoFarBar(invested = 0.0, setAside = 400.0, notSpent = 0.0),
            SoFarBar(invested = 0.0, setAside = 0.0, notSpent = 120.0),
            SoFarBar(invested = 0.0, setAside = 0.0, notSpent = -50.0),
        )

        // when
        val drawn = bars.map { it.drawn }

        // then
        drawn shouldBe listOf(false, true, true, true, true)
    }

    @Test
    fun `the spending money's legend names what was spent, then what went over`() {
        // given what three months had, and what they spent: within it, past it, and nothing yet
        val had = listOf(900.0, 900.0, 900.0)
        val spent = listOf(700.0, 1_100.0, 0.0)

        // when
        val series = spendingSeries(had, spent)

        // then
        series shouldBe listOf(SpendingSeries.Spent, SpendingSeries.Over)
    }

    @Test
    fun `the spending money's legend names only what its bars draw`() {
        // given what three months had
        val had = listOf(900.0, 900.0, 900.0)

        // when: each within it, one spending all of it; or each past it
        val within = spendingSeries(had, listOf(700.0, 900.0, 0.0))
        val over = spendingSeries(had, listOf(1_100.0, 950.0, 0.0))

        // then
        within shouldBe listOf(SpendingSeries.Spent)
        over shouldBe listOf(SpendingSeries.Over)
    }

    @Test
    fun `a month that spent nothing has no bar, so the legend names neither`() {
        // given a month to come, and one whose bills took more than its salary
        val had = listOf(900.0, -200.0)

        // when
        val series = spendingSeries(had, listOf(0.0, 0.0))

        // then
        series.shouldBeEmpty()
    }

    @Test
    fun `a part's salary bar stacks its buckets in the order they come out of the salary`() {
        // given
        val part = WholeMonth.copy(bills = 505.0, investments = 300.0, setAside = 400.0, spent = 742.1)

        // when
        val stack = part.salaryStack()

        // then: bills, investments, set aside, then what was spent
        stack shouldBe listOf(505.0, 300.0, 400.0, 742.1)
    }

    private companion object {
        const val GraphicsContrast = 3.0

        // A chart's height and the least a part with something in it takes, a gap above it included.
        const val Tall = 168f
        const val Sliver = 4f

        fun part(first: LocalDate) = RangePart(
            first = first,
            last = first,
            months = 0.1,
            elapsed = 0.1,
            whole = false,
            salary = 0.0,
            bills = 0.0,
            investments = 0.0,
            setAside = 0.0,
            spent = 0.0,
        )

        // October as the range has it: [months] of it, [elapsed] of those gone.
        fun monthPart(
            months: Double = 1.0,
            elapsed: Double = 1.0,
            whole: Boolean = false,
            running: Boolean = false,
            cut: Boolean = false,
        ) = part(LocalDate.of(2026, 10, 1)).copy(
            months = months,
            elapsed = elapsed,
            whole = whole,
            running = running,
            cut = cut,
        )

        val WholeMonth = monthPart(whole = true)
        val RunningMonth = monthPart(elapsed = 0.5, running = true)
        val MonthToCome = monthPart(elapsed = 0.0)

        // Its first half, finished: a range that ends on the 15th.
        val CutMonthOver = monthPart(months = 0.5, elapsed = 0.5, cut = true)

        fun contrast(a: Color, b: Color): Double {
            val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (light + Lift) / (dark + Lift).toDouble()
        }

        const val Lift = 0.05f
    }
}
