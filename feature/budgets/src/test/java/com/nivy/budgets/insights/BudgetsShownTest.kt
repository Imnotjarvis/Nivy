package com.nivy.budgets.insights

import com.nivy.budgets.SampleRange
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SummerAwayRange
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.ChartScale
import com.nivy.budgets.buckets.PaceNote
import com.nivy.budgets.buckets.salaryLeftOut
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.PartTime
import com.nivy.budgets.range.RangePart
import com.nivy.budgets.sampleRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.ui.component.BarLook
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * What each panel the Budgets tab lends an answer shows, from the tab's own figures: the sample's June
 * to November 2026, seen on November 15th, a salary of 2,000 a month with 400 set aside, and its
 * November alone.
 */
class BudgetsShownTest {
    @Test
    fun `the buckets held are what each month ended with, and what each bucket holds since the first`() {
        // when
        val shown = bucketsHeldShown(SampleRange, "EUR", startDayOfMonth = 1).shouldNotBeNull()

        // then
        shown.currency shouldBe "EUR"
        shown.since shouldBe YearMonth.of(2026, 6)
        shown.times.years shouldBe false
        shown.times.parts shouldBe JuneToNovember
        val bars = shown.soFar.bars.map { it.shouldNotBeNull() }
        bars.map { it.invested } shouldRead listOf(300.0, 600.0, 1_000.0, 1_300.0, 1_500.0, 1_800.0)
        bars.map { it.setAside } shouldRead listOf(400.0, 800.0, 1_200.0, 1_600.0, 2_000.0, 2_400.0)
        // 52.90 kept, 59.40 over, 211.80 kept, 96.00 over, 186.50 kept, and November's 520.80 left so far.
        bars.map { it.notSpent } shouldRead listOf(52.90, -6.50, 205.30, 109.30, 295.80, 816.60)
        shown.soFar.invested shouldRead 1_800.0
        shown.soFar.investedAMonth.shouldNotBeNull() shouldRead 300.0
        shown.soFar.setAside shouldRead 2_400.0
        shown.soFar.leftNow.shouldNotBeNull() shouldRead 520.80
        shown.soFar.total shouldRead 5_016.60
    }

    @Test
    fun `the salary's bars stack each month's buckets, and a row a bucket adds them up`() {
        // when
        val shown = salaryBarsShown(SampleRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false).shouldNotBeNull()
        val went = shown.went

        // then
        shown.currency shouldBe "EUR"
        shown.times.parts shouldBe JuneToNovember
        went.bars.map { it.salary } shouldBe List(6) { 2_000.0 }
        went.salary shouldRead 12_000.0
        // Bills, invested, set aside and spent, as they come out of the salary.
        went.bars.first().stack shouldRead listOf(505.0, 300.0, 400.0, 742.10)
        went.bars.last().stack shouldRead listOf(560.0, 300.0, 400.0, 219.20)
        went.buckets.map { it.bucket } shouldBe
            listOf(Bucket.Bills, Bucket.Investments, Bucket.SetAside, Bucket.SpendingMoney)
        went.buckets.map { it.amount } shouldRead listOf(3_107.0, 1_800.0, 2_400.0, 3_876.40)
        // Over the six months, and what was spent over the five and a half gone.
        went.buckets.map { it.aMonth.shouldNotBeNull() } shouldRead listOf(517.83, 300.0, 400.0, 704.80)
        went.buckets.map { it.tenths } shouldBe listOf(259, 150, 200, 323)
        went.notSpent.amount shouldRead 816.60
        went.notSpent.tenths shouldBe 68
        val notOver = went.notSpent.notOver.shouldNotBeNull()
        notOver.amount shouldRead 520.80
        notOver.toCome shouldBe false
        went.leftOut shouldBe LeftOut()
    }

    @Test
    fun `after a summer away, more was spent than there was, and what isn't spent is below zero`() {
        // when
        val held = bucketsHeldShown(SummerAwayRange, "EUR", startDayOfMonth = 1).shouldNotBeNull()
        val bars = salaryBarsShown(SummerAwayRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false)
            .shouldNotBeNull()

        // then: 400 more in July and 600 more in August
        held.soFar.bars.map { it.shouldNotBeNull().notSpent } shouldRead
            listOf(52.90, -406.50, -794.70, -890.70, -704.20, -183.40)
        held.soFar.notSpent shouldRead -183.40
        held.soFar.total shouldRead 4_016.60
        bars.went.notSpent.amount shouldRead -183.40
        // November's 520.80 isn't part of it: there's nothing not spent to be part of.
        bars.went.notSpent.notOver.shouldBeNull()
    }

    @Test
    fun `past three years a bar is a year, the first since its first month`() {
        // given: from March 2022 on, 57 months
        val range = sampleRange(from = LocalDate.of(2022, 3, 1), to = LocalDate.of(2026, 11, 30))

        // when
        val held = bucketsHeldShown(range, "EUR", startDayOfMonth = 1).shouldNotBeNull()
        val bars = salaryBarsShown(range, "EUR", startDayOfMonth = 1, salaryFromIncome = false).shouldNotBeNull()

        // then: ten months of 2022, and 2026 still running
        held.since shouldBe YearMonth.of(2022, 3)
        held.times shouldBe bars.times
        bars.times.years shouldBe true
        bars.times.parts shouldBe listOf(
            PartTime(YearMonth.of(2022, 1), BarLook.PartOf),
            PartTime(YearMonth.of(2023, 1)),
            PartTime(YearMonth.of(2024, 1)),
            PartTime(YearMonth.of(2025, 1)),
            PartTime(YearMonth.of(2026, 1), BarLook.NotFinishedYet, running = true),
        )
        bars.went.bars.map { it.salary } shouldBe listOf(20_000.0, 24_000.0, 24_000.0, 24_000.0, 22_000.0)
        held.soFar.bars.map { it.shouldNotBeNull().setAside } shouldRead
            listOf(4_000.0, 8_800.0, 13_600.0, 18_400.0, 22_800.0)
    }

    @Test
    fun `what the statistics left out goes with the salary's bars, its income while the salary is taken from it`() {
        // given
        val leftOut = LeftOut(spending = 90.0, income = 300.0, bills = 120.0, invested = 500.0, withdrawn = 80.0)
        val range = SampleRange.copy(leftOut = leftOut)

        // when
        val fixed = salaryBarsShown(range, "EUR", startDayOfMonth = 1, salaryFromIncome = false).shouldNotBeNull()
        val fromIncome = salaryBarsShown(range, "EUR", startDayOfMonth = 1, salaryFromIncome = true).shouldNotBeNull()

        // then
        fixed.went.leftOut shouldBe LeftOut(bills = 120.0, invested = 500.0, withdrawn = 80.0)
        fromIncome.went.leftOut shouldBe
            LeftOut(income = 300.0, bills = 120.0, invested = 500.0, withdrawn = 80.0)
        salaryLeftOut(fixed.went.leftOut, fromIncome = true).map { it.amount } shouldBe listOf(120.0, 500.0, 80.0)
        salaryLeftOut(fromIncome.went.leftOut, fromIncome = true).map { it.amount } shouldBe
            listOf(300.0, 120.0, 500.0, 80.0)
    }

    @Test
    fun `without a salary in any month there's nothing to show of the months, with one in one of them there is`() {
        // given
        val none = months { it.copy(salary = 0.0, setAside = 0.0) }
        val november = months { if (it.running) it else it.copy(salary = 0.0, setAside = 0.0) }

        // then
        bucketsHeldShown(none, "EUR", startDayOfMonth = 1).shouldBeNull()
        salaryBarsShown(none, "EUR", startDayOfMonth = 1, salaryFromIncome = true).shouldBeNull()
        bucketsHeldShown(november, "EUR", startDayOfMonth = 1).shouldNotBeNull()
        salaryBarsShown(november, "EUR", startDayOfMonth = 1, salaryFromIncome = true).shouldNotBeNull()
    }

    @Test
    fun `buckets that hold nothing have nothing to show, though the salary went somewhere`() {
        // given: every month's salary all gone in bills
        val range = months { it.copy(bills = 2_000.0, investments = 0.0, setAside = 0.0, spent = 0.0) }

        // then
        bucketsHeldShown(range, "EUR", startDayOfMonth = 1).shouldBeNull()
        salaryBarsShown(range, "EUR", startDayOfMonth = 1, salaryFromIncome = false).shouldNotBeNull()
    }

    @Test
    fun `buckets that come to nothing together are shown, as each holds something`() {
        // given: 100 invested a month, and 100 spent beyond what there was
        val range = months { it.copy(bills = 1_900.0, investments = 100.0, setAside = 0.0, spent = 100.0) }

        // when
        val shown = bucketsHeldShown(range, "EUR", startDayOfMonth = 1).shouldNotBeNull()

        // then
        shown.soFar.invested shouldRead 600.0
        shown.soFar.notSpent shouldRead -600.0
        shown.soFar.total shouldRead 0.0
    }

    @Test
    fun `the spending money left is the month's own, day by day, against its even pace`() {
        // when
        val shown = spendingLeftShown(SampleSplit, "EUR").shouldNotBeNull()

        // then: 219.20 spent of the 740 the other buckets leave of 2,000, half the month gone
        shown.currency shouldBe "EUR"
        shown.left shouldRead 520.80
        shown.free shouldRead 740.0
        shown.byDay.firstDay shouldBe LocalDate.of(2026, 11, 1)
        shown.byDay.days shouldBe 30
        shown.byDay.current shouldBe true
        shown.byDay.left shouldRead listOf(
            740.0, 740.0, 727.50, 727.50, 696.30, 687.40, 687.40, 642.40,
            636.0, 636.0, 613.70, 613.70, 575.10, 565.30, 565.30, 520.80,
        )
        shown.byDay.scale shouldBe ChartScale(low = 0.0, high = 740.0)
        shown.byDay.later shouldBe emptyList()
        shown.pace.shouldBeInstanceOf<PaceNote.Ahead>().amount shouldRead 150.80
        shown.chargedLater.shouldBeNull()
    }

    @Test
    fun `what a card charges later in the month is off what's left, and goes on past today's line`() {
        // given: 150 charged on November 20th and 100 on the 25th
        val split = SampleSplit.copy(chargedLaterByDay = chargedLater(5 to 150.0, 10 to 100.0))

        // when
        val shown = spendingLeftShown(split, "EUR").shouldNotBeNull()

        // then: 370 is what an even pace has left by now
        shown.left shouldRead 270.80
        shown.chargedLater.shouldNotBeNull() shouldRead 250.0
        shown.byDay.left.last() shouldRead 520.80
        shown.byDay.later shouldRead List(5) { 520.80 } + List(5) { 370.80 } + 270.80
        shown.pace.shouldBeInstanceOf<PaceNote.Behind>().amount shouldRead 99.20
    }

    @Test
    fun `past all that was free, what's left is below zero and comes out of what's set aside`() {
        // given: 820.80 more spent on the 1st, 1,040.00 of the 740.00
        val spent = SampleSplit.spentByDay.mapIndexed { day, amount -> if (day == 0) amount + 820.80 else amount }

        // when
        val shown = spendingLeftShown(SampleSplit.copy(spentByDay = spent.toImmutableList()), "EUR").shouldNotBeNull()

        // then
        shown.left shouldRead -300.0
        shown.byDay.scale.low shouldRead -300.0
        shown.pace.shouldBeInstanceOf<PaceNote.FromSetAside>().amount shouldRead 300.0
    }

    @Test
    fun `without a salary, before the month starts, or with nothing left for it, there's no spending money to show`() {
        // given
        val awaiting = SampleSplit.copy(salary = 0.0, setAside = 0.0, fromIncome = true)
        val notStarted = SampleSplit.copy(spentByDay = persistentListOf(), current = false)
        val allInBills = SampleSplit.copy(bills = Bills(paid = 1_300.0, due = persistentListOf()))

        // then
        listOf(awaiting, notStarted, allInBills).forEach { spendingLeftShown(it, "EUR").shouldBeNull() }
    }

    // The sample's months, each as [change] makes it.
    private fun months(change: (RangePart) -> RangePart): BudgetRange {
        val changed = SampleRange.parts.map(change).toImmutableList()
        return SampleRange.copy(parts = changed, months = changed)
    }

    // What's charged on each day after November 15th, the days counted from it: nothing but [charges].
    private fun chargedLater(vararg charges: Pair<Int, Double>) =
        List(15) { charges.toMap()[it + 1] ?: 0.0 }.toImmutableList()

    private infix fun Double.shouldRead(expected: Double) {
        this shouldBe (expected plusOrMinus HalfACent)
    }

    // Each amount as it's written, to the cent.
    private infix fun List<Double>.shouldRead(expected: List<Double>) {
        size shouldBe expected.size
        zip(expected).forEach { (amount, written) -> amount shouldRead written }
    }

    private companion object {
        const val HalfACent = 0.005

        val JuneToNovember = (6..10).map { PartTime(YearMonth.of(2026, it)) } +
            PartTime(YearMonth.of(2026, 11), BarLook.NotFinishedYet, running = true)
    }
}
