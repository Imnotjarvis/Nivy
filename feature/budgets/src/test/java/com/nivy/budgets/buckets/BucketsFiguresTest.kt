package com.nivy.budgets.buckets

import com.nivy.budgets.SampleSplit
import com.nivy.budgets.range.EarlierSalary
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.ui.component.LeftOutLine
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the Budget tab's buckets show of a month, on the sample: November 2026 seen on the 15th, a
 * salary of 2,000, 560 of bills, 300 invested, 400 set aside, 740 of spending money and 219.20 spent.
 */
class BucketsFiguresTest {
    private val month = SampleSplit

    // The sample on its last day, every day spent: 30 days of 10.
    private val lastDay = month.copy(spentByDay = List(30) { 10.0 }.toImmutableList())

    // The sample with 60 charged later on the 20th and 40 on the 25th.
    private val chargedLater = month.copy(
        chargedLaterByDay = List(15) {
            when (it) {
                4 -> 60.0
                9 -> 40.0
                else -> 0.0
            }
        }.toImmutableList(),
    )

    // The sample's buckets as they're saved: a fixed salary of 2,000 and 400 set aside.
    private val saved = BucketsDraft(salary = 2000.0, amount = 400.0, share = null)

    @Test
    fun `a day held reads the spending money left after it`() {
        // 740 less the 104 spent by the 9th.
        leftReading(month, 9).left shouldBe (636.0 plusOrMinus 0.001)
        leftReading(month, 9).day shouldBe LocalDate.of(2026, 11, 9)
        leftReading(month, 1) shouldBe LeftReading(LocalDate.of(2026, 11, 1), 740.0)
        // Today, the 15th: 219.20 spent.
        leftReading(month, 15).left shouldBe (520.8 plusOrMinus 0.001)
        leftReading(month, 15).day shouldBe LocalDate.of(2026, 11, 15)
    }

    @Test
    fun `the legend counts the days left in the current month`() {
        daysLegend(month) shouldBe DaysLegend.Left(15)
        daysLegend(lastDay) shouldBe DaysLegend.LastDay
        daysLegend(lastDay.copy(current = false)) shouldBe null
    }

    @Test
    fun `the chart shows once something is free and a day has gone`() {
        showsChart(month) shouldBe true
        showsChart(month.copy(spentByDay = persistentListOf())) shouldBe false
        showsChart(month.copy(setAside = 1140.0)) shouldBe false
    }

    @Test
    fun `the line starts from all that's free, less each day's spending`() {
        val left = leftAfterEachDay(month)
        left.size shouldBe 16
        left.first() shouldBe 740.0
        left[2] shouldBe (727.5 plusOrMinus Cent)
        left.last() shouldBe (520.80 plusOrMinus Cent)
    }

    @Test
    fun `the scale goes from 0 to all that's free`() {
        chartScale(month) shouldBe ChartScale(low = 0.0, high = 740.0)
    }

    @Test
    fun `the scale goes down to the line when it goes below 0`() {
        val over = month.copy(spentByDay = persistentListOf(500.0, 400.0))
        chartScale(over).low shouldBe (-160.0 plusOrMinus Cent)
    }

    @Test
    fun `what's charged later continues the line past today, to the last day with a charge`() {
        val left = leftAsChargesCome(chargedLater)

        // Today's 520.80, then the 16th to the 25th: 60 comes on the 20th and 40 on the 25th.
        left.size shouldBe 11
        left.first() shouldBe (520.80 plusOrMinus Cent)
        left[4] shouldBe (520.80 plusOrMinus Cent)
        left[5] shouldBe (460.80 plusOrMinus Cent)
        left.last() shouldBe (420.80 plusOrMinus Cent)
        left.last() shouldBe (chargedLater.left plusOrMinus Cent)
    }

    @Test
    fun `with nothing charged later, the line doesn't continue`() {
        leftAsChargesCome(month) shouldBe emptyList()
    }

    @Test
    fun `the scale goes down to the lighter line when it goes below 0`() {
        val charged = month.copy(chargedLaterByDay = List(15) { if (it == 0) 600.0 else 0.0 }.toImmutableList())
        chartScale(charged).low shouldBe (-79.20 plusOrMinus Cent)
    }

    @Test
    fun `what's charged later is said under the headline before the month starts, under the chart after`() {
        val notStarted = month.copy(
            current = false,
            spentByDay = persistentListOf(),
            chargedLaterByDay = List(30) { if (it == 2) 100.0 else 0.0 }.toImmutableList(),
        )
        chargedBeforeItStarts(notStarted) shouldBe 100.0
        chargedLaterOnChart(notStarted) shouldBe null
        chargedBeforeItStarts(chargedLater) shouldBe null
        chargedLaterOnChart(chargedLater) shouldBe 100.0
        // Nothing charged later, nothing said.
        chargedBeforeItStarts(month) shouldBe null
        chargedLaterOnChart(month) shouldBe null
        chargedBeforeItStarts(notStarted.copy(chargedLaterByDay = List(30) { 0.0 }.toImmutableList())) shouldBe null
    }

    @Test
    fun `a day ends across the chart as far as the month has gone`() {
        dayEnd(month, 0) shouldBe 0f
        dayEnd(month, 15) shouldBe 0.5f
        dayEnd(month, 30) shouldBe 1f
    }

    @Test
    fun `ahead of an even pace, the note says by how much`() {
        val note = paceNote(month) as PaceNote.Ahead
        note.amount shouldBe (150.80 plusOrMinus Cent)
    }

    @Test
    fun `behind an even pace, the note says by how much`() {
        val note = paceNote(month.copy(spentByDay = persistentListOf(300.0, 200.0))) as PaceNote.Behind
        // 240 left, 691.33 at an even pace after 2 days of 30.
        note.amount shouldBe (450.67 plusOrMinus Cent)
    }

    @Test
    fun `over what's free, the note says what comes out of what's set aside`() {
        paceNote(month.copy(spentByDay = persistentListOf(900.0))) shouldBe PaceNote.FromSetAside(160.0)
        paceNote(month.copy(spentByDay = persistentListOf(1500.0))) shouldBe PaceNote.FromSetAside(400.0)
    }

    @Test
    fun `over what's free with nothing set aside, the note says how far behind`() {
        val note = paceNote(month.copy(setAside = 0.0, spentByDay = persistentListOf(1500.0)))
        note shouldBe PaceNote.Behind(1500.0 - 1140.0 + 1140.0 * 29 / 30)
    }

    @Test
    fun `once the month is finished, the note says what it didn't spend, or how far it went over`() {
        // given the sample with every day gone, 300 spent of its 740, and then 1,020 spent
        val finished = lastDay.copy(current = false)
        val over = finished.copy(spentByDay = List(30) { 34.0 }.toImmutableList())

        // then: no pace any more, and how far it went over even with something set aside
        paceNote(finished) shouldBe PaceNote.NotSpent(440.0)
        (paceNote(over) as PaceNote.Over).amount shouldBe (280.0 plusOrMinus Cent)
    }

    @Test
    fun `on its last day, the running month still tells its pace`() {
        paceNote(lastDay) shouldBe PaceNote.Ahead(440.0)
    }

    @Test
    fun `while days are left, the tiles show what's left a day`() {
        val tiles = tileFigures(month)!!
        tiles.ongoing shouldBe true
        tiles.perDay shouldBe (34.72 plusOrMinus Cent)
        tiles.perDayDays shouldBe 15
        tiles.spent shouldBe (219.20 plusOrMinus Cent)
        tiles.spentShare!! shouldBe (0.2962 plusOrMinus 0.0001)
        tiles.putAway shouldBe 700.0
    }

    @Test
    fun `on the last day, the tiles show what was spent a day`() {
        val tiles = tileFigures(lastDay)!!
        tiles.ongoing shouldBe false
        tiles.perDay shouldBe (10.0 plusOrMinus Cent)
        tiles.perDayDays shouldBe 30
    }

    @Test
    fun `nothing free, the tiles give no share of it`() {
        tileFigures(month.copy(setAside = 1140.0))!!.spentShare shouldBe null
    }

    @Test
    fun `the tiles say what was spent a day on average, over the days gone, today with them`() {
        // 219.20 over the 15 days to today
        tileFigures(month)!!.spentADay shouldBe (14.61 plusOrMinus HalfCent)
        tileFigures(month)!!.daysGone shouldBe 15
        // on the last day, 300 over all 30
        tileFigures(lastDay)!!.spentADay shouldBe (10.0 plusOrMinus Tiny)
        tileFigures(lastDay)!!.daysGone shouldBe 30
    }

    @Test
    fun `a share on its own is written to a tenth of a percent`() {
        // the sample's 219.20 of 740.00: 29.6%
        shareTenths(tileFigures(month)!!.spentShare!!) shouldBe 296
        shareTenths(0.0) shouldBe 0
        shareTenths(0.00049) shouldBe 0
        shareTenths(0.0005) shouldBe 1
        shareTenths(1.0) shouldBe 1000
    }

    @Test
    fun `a month that hasn't started has no tiles`() {
        tileFigures(month.copy(spentByDay = persistentListOf())) shouldBe null
    }

    @Test
    fun `what's left a day is said under the amount only while no tile says it`() {
        // given the month before it starts, and as it runs
        val notStarted = month.copy(current = false, spentByDay = persistentListOf())

        // then before it starts, the 740 for each of its 30 days; then the tile says it, and on
        // the last day there's nothing left a day
        leftADayUnderLeft(notStarted)!! shouldBe (24.67 plusOrMinus HalfCent)
        leftADayUnderLeft(month) shouldBe null
        leftADayUnderLeft(lastDay) shouldBe null
    }

    @Test
    fun `the steps are the buckets in the order they come out of the salary`() {
        splitSteps(month).map { it.bucket } shouldBe listOf(
            Bucket.Bills,
            Bucket.Investments,
            Bucket.SetAside,
            Bucket.SpendingMoney,
        )
        splitSteps(month).map { it.amount } shouldBe listOf(560.0, 300.0, 400.0, 740.0)
    }

    @Test
    fun `a month whose salary is its income waits for it while none has come in, without figures to tell`() {
        val waiting = month.copy(salary = 0.0, fromIncome = true)

        awaitsIncome(waiting) shouldBe true
        tileFigures(waiting) shouldBe null
        awaitsIncome(month.copy(fromIncome = true)) shouldBe false
        awaitsIncome(month) shouldBe false
    }

    @Test
    fun `a month over with no income came in doesn't wait for it, and has no figures to tell either`() {
        val over = lastDay.copy(salary = 0.0, fromIncome = true, current = false)

        noIncome(over) shouldBe true
        awaitsIncome(over) shouldBe false
        tileFigures(over) shouldBe null
        // Running, on its last day, or still to come, it waits.
        awaitsIncome(over.copy(current = true)) shouldBe true
        awaitsIncome(over.copy(spentByDay = persistentListOf())) shouldBe true
        noIncome(month.copy(fromIncome = true)) shouldBe false
    }

    @Test
    fun `before its income comes in, the split is planned from the salary before it, with nothing over`() {
        // given: November waits for its income, a fifth of it set aside; October's salary was 2,000
        val waiting = month.copy(salary = 0.0, setAside = 0.0, fromIncome = true)

        // when
        val shown = splitShown(waiting, EarlierSalary(October, 2000.0), setAsideShare = 0.2)

        // then: the split October's salary makes, 520.80 left of 740.00, the shares written as ever
        val plan = shown as SplitShown.Planned
        plan.from shouldBe EarlierSalary(October, 2000.0)
        plan.split.salary shouldBe 2000.0
        plan.split.setAside shouldBe (400.0 plusOrMinus Tiny)
        plan.split.free shouldBe (740.0 plusOrMinus Tiny)
        plan.split.left shouldBe (520.8 plusOrMinus Tiny)
        splitSteps(plan.split).map { it.tenths } shouldBe listOf(280, 150, 200, 370)
    }

    @Test
    fun `planned with an amount set aside rather than a share, the split keeps the amount`() {
        val waiting = month.copy(salary = 0.0, fromIncome = true)

        val plan = splitShown(waiting, EarlierSalary(October, 2500.0), setAsideShare = null) as SplitShown.Planned

        plan.split.salary shouldBe 2500.0
        plan.split.setAside shouldBe 400.0
    }

    @Test
    fun `before its income comes in, with no salary before it, the split folds to a note`() {
        val waiting = month.copy(salary = 0.0, setAside = 0.0, fromIncome = true)

        splitShown(waiting, earlier = null, setAsideShare = 0.2) shouldBe SplitShown.Folded
    }

    @Test
    fun `once its income comes in, or with a fixed salary, the split is the month's own`() {
        splitShown(month.copy(fromIncome = true), EarlierSalary(October, 2500.0), setAsideShare = 0.2) shouldBe
            SplitShown.Own
        splitShown(month, earlier = null, setAsideShare = null) shouldBe SplitShown.Own
    }

    @Test
    fun `a month over with no income came in shows what went out of it, not a plan, nothing below zero`() {
        val over = lastDay.copy(salary = 0.0, setAside = 0.0, fromIncome = true, current = false)

        splitShown(over, EarlierSalary(October, 2000.0), setAsideShare = 0.2) shouldBe SplitShown.NoIncome
        // The bills, what was invested and set aside, and what was spent: 30 days of 10.
        wentOut(over) shouldBe listOf(
            Bucket.Bills to 560.0,
            Bucket.Investments to 300.0,
            Bucket.SetAside to 0.0,
            Bucket.SpendingMoney to 300.0,
        )
    }

    @Test
    fun `with no salary come in yet, the steps keep their amounts but have no share`() {
        val steps = splitSteps(month.copy(salary = 0.0, fromIncome = true))

        steps.map { it.share } shouldBe listOf(null, null, null, null)
        steps.map { it.amount } shouldBe listOf(560.0, 300.0, 400.0, -1260.0)
    }

    @Test
    fun `the steps' shares, as written, come to 100_0 percent`() {
        // The sample: 28, 15, 20 and 37 percent, whole tenths already.
        splitSteps(month).map { it.tenths } shouldBe listOf(280, 150, 200, 370)

        // Three thirds of the salary and nothing free: each rounds to 33.3, the first is written 33.4.
        val thirds = month.copy(
            salary = 3_000.0,
            bills = Bills(paid = 1_000.0, due = persistentListOf()),
            investments = month.investments.copy(moved = 1_000.0, planned = 0.0),
            setAside = 1_000.0,
        )
        splitSteps(thirds).map { it.amount } shouldBe listOf(1_000.0, 1_000.0, 1_000.0, 0.0)
        splitSteps(thirds).map { it.tenths } shouldBe listOf(334, 333, 333, 0)
    }

    @Test
    fun `with more taken than the salary, the steps still come to 100_0 with the spending money below zero`() {
        // 560 of bills, 300 invested and 1,500 set aside of 2,000: 360 less than nothing to spend.
        val steps = splitSteps(month.copy(setAside = 1_500.0))

        steps.map { it.tenths } shouldBe listOf(280, 150, 750, -180)
        steps.sumOf { it.tenths!! } shouldBe 1000
    }

    @Test
    fun `with no salary come in yet, the steps have nothing written for a share`() {
        val steps = splitSteps(month.copy(salary = 0.0, fromIncome = true))

        steps.map { it.tenths } shouldBe listOf(null, null, null, null)
    }

    @Test
    fun `a step bigger than what's left of the salary leaves the spending money below zero`() {
        val steps = splitSteps(month.copy(setAside = 1500.0))
        steps[3].amount shouldBe -360.0
    }

    @Test
    fun `the bills' note says what's still due, or that all is paid`() {
        billsNote(month) shouldBe BillsNote.StillDue(95.0)
        billsNote(month.copy(bills = Bills(paid = 465.0, due = persistentListOf()))) shouldBe BillsNote.AllPaid
        billsNote(month.copy(bills = Bills(paid = 0.0, due = persistentListOf()))) shouldBe BillsNote.NoPlanned
    }

    @Test
    fun `the investments' note says what's still to move, or where it went`() {
        investmentsNote(month) shouldBe InvestmentsNote.MovedTo("Broker")
        investmentsNote(month.copy(investments = Investments(300.0, 100.0, persistentListOf("Broker")))) shouldBe
            InvestmentsNote.StillToMove(100.0)
        investmentsNote(month.copy(investments = Investments(300.0, 0.0, persistentListOf("Broker", "Fund")))) shouldBe
            InvestmentsNote.MovedToMany(2)
        investmentsNote(month.copy(investments = Investments(0.0, 0.0, persistentListOf()))) shouldBe
            InvestmentsNote.NothingMoved
    }

    @Test
    fun `with as much back out of investments as went in, nothing moved`() {
        // The accounts it went into are still named, but nothing stayed in them.
        investmentsNote(month.copy(investments = Investments(0.0, 0.0, persistentListOf("Broker")))) shouldBe
            InvestmentsNote.NothingMoved
    }

    @Test
    fun `From spending money is titled when something was spent or budgets follow`() {
        val unspent = month.copy(spentByDay = persistentListOf(0.0), whereItWent = persistentListOf())

        showsSpendingSection(month, budgets = false) shouldBe true
        showsSpendingSection(unspent, budgets = true) shouldBe true
        showsSpendingSection(unspent, budgets = false) shouldBe false
    }

    @Test
    fun `where it went shows, titled, when all that was spent was left out of the statistics`() {
        val allLeftOut = month.copy(
            spentByDay = persistentListOf(0.0),
            whereItWent = persistentListOf(),
            leftOut = LeftOut(spending = 10_000.0),
        )

        showsWhereItWent(allLeftOut) shouldBe true
        showsSpendingSection(allLeftOut, budgets = false) shouldBe true
        showsWhereItWent(allLeftOut.copy(leftOut = LeftOut(income = 10_000.0))) shouldBe false
    }

    @Test
    fun `where it went says the spending by choice left out, and nothing else`() {
        val leftOut = LeftOut(spending = 10_000.0, bills = 300.0, income = 2_000.0, invested = 500.0, withdrawn = 80.0)

        whereItWentLeftOut(leftOut) shouldBe listOf(LeftOutLine(R.string.left_out_amount, 10_000.0))
        whereItWentLeftOut(LeftOut(income = 2_000.0)) shouldBe emptyList()
        whereItWentLeftOut(LeftOut(bills = 300.0)) shouldBe emptyList()
    }

    @Test
    fun `where it went doesn't show for bills left out alone`() {
        val billsLeftOut = month.copy(
            spentByDay = persistentListOf(0.0),
            whereItWent = persistentListOf(),
            leftOut = LeftOut(bills = 300.0),
        )

        showsWhereItWent(billsLeftOut) shouldBe false
    }

    @Test
    fun `the salary's split says the income left out only while the salary is the month's income`() {
        val leftOut = LeftOut(spending = 10_000.0, bills = 300.0, income = 2_000.0, invested = 500.0, withdrawn = 80.0)

        salaryLeftOut(leftOut, fromIncome = true) shouldBe listOf(
            LeftOutLine(R.string.left_out_income_amount, 2_000.0),
            LeftOutLine(R.string.left_out_bills_amount, 300.0),
            LeftOutLine(R.string.left_out_invested_amount, 500.0),
            LeftOutLine(R.string.left_out_withdrawn_amount, 80.0),
        )
        salaryLeftOut(leftOut, fromIncome = false) shouldBe listOf(
            LeftOutLine(R.string.left_out_bills_amount, 300.0),
            LeftOutLine(R.string.left_out_invested_amount, 500.0),
            LeftOutLine(R.string.left_out_withdrawn_amount, 80.0),
        )
        salaryLeftOut(LeftOut(spending = 10_000.0), fromIncome = true) shouldBe emptyList()
    }

    @Test
    fun `where it went shows each category's share of what was spent`() {
        whereItWent(month).map { it.name } shouldBe listOf("Groceries", "Eating out", "Leisure", "Transport")
        whereItWent(month).first().share shouldBe (0.54 plusOrMinus 0.01)
    }

    @Test
    fun `past the five biggest categories, the rest goes in one row`() {
        val categories = listOf(50.0, 40.0, 30.0, 20.0, 10.0, 6.0, 4.0).mapIndexed { index, amount ->
            CategorySpend(name = if (index == 1) null else "Category $index", amount = amount)
        }
        val split = month.copy(
            spentByDay = persistentListOf(160.0),
            whereItWent = categories.toImmutableList(),
        )

        val rows = whereItWent(split)

        rows.size shouldBe 6
        rows[1].name shouldBe null
        // 6.25 percent, written 6.2: the two tenths left over go to the first rows that lost as much.
        rows.last() shouldBe SpendRow(name = null, amount = 10.0, share = 10.0 / 160.0, rest = true, tenths = 62)
        rows.map { it.tenths } shouldBe listOf(313, 250, 188, 125, 62, 62)
    }

    @Test
    fun `where it went's shares, as written, come to 100_0 percent`() {
        // The sample: 54.01, 28.42, 10.95 and 6.62 percent.
        whereItWent(month).map { it.tenths } shouldBe listOf(540, 284, 110, 66)

        // Three categories that took as much as each other.
        val thirds = month.copy(
            spentByDay = persistentListOf(90.0),
            whereItWent = List(3) { CategorySpend(name = "Category $it", amount = 30.0) }.toImmutableList(),
        )
        whereItWent(thirds).map { it.tenths } shouldBe listOf(334, 333, 333)
    }

    @Test
    fun `the split's bar shows the buckets in order, and what the spending money left comes to a day`() {
        val bar = splitBar(month, saved)!!

        bar.parts.keys.toList() shouldBe Bucket.entries
        bar.parts.values.toList() shouldBe listOf(560.0, 300.0, 400.0, 740.0)
        bar.whole shouldBe 2000.0
        bar.savedEnd shouldBe (0.63 plusOrMinus Tiny)
        // 740 less the 219.20 spent, over the 15 days left.
        bar.aDay!! shouldBe (34.72 plusOrMinus HalfCent)
        bar.daysLeft shouldBe 15
    }

    @Test
    fun `with more set aside, the bar says what's left a day now and what it was`() {
        val bar = splitBar(month, saved.copy(amount = 500.0))!!

        bar.parts.getValue(Bucket.SetAside) shouldBe 500.0
        bar.parts.getValue(Bucket.SpendingMoney) shouldBe 640.0
        // The mark stays where the saved set aside ends.
        bar.savedEnd shouldBe (0.63 plusOrMinus Tiny)
        bar.aDay!! shouldBe (28.05 plusOrMinus HalfCent)
        bar.wasADay!! shouldBe (34.72 plusOrMinus HalfCent)
    }

    @Test
    fun `what a card charges later is taken off what's left a day once`() {
        val bar = splitBar(chargedLater, saved.copy(amount = 450.0))!!

        // 690 free, less the 219.20 spent so far and the 100 charged later, over 15 days.
        bar.aDay!! shouldBe ((690.0 - 219.20 - 100.0) / 15 plusOrMinus Tiny)
        bar.wasADay!! shouldBe ((740.0 - 219.20 - 100.0) / 15 plusOrMinus Tiny)
    }

    @Test
    fun `with nothing edited, the bar doesn't say what it was`() {
        splitBar(month, saved)!!.wasADay shouldBe null
        // Set as a share, the same 400.
        splitBar(month, BucketsDraft(salary = 2000.0, amount = 400.0, share = 0.2))!!.wasADay shouldBe null
        // Less than half a cent a day apart reads the same.
        splitBar(month, saved.copy(amount = 400.05))!!.wasADay shouldBe null
    }

    @Test
    fun `on the last day or in a past month, the bar says nothing a day`() {
        splitBar(lastDay, saved)!!.aDay shouldBe null
        splitBar(lastDay, saved.copy(amount = 500.0))!!.wasADay shouldBe null
        splitBar(lastDay.copy(current = false), saved)!!.aDay shouldBe null
    }

    @Test
    fun `on the running month's last day, the bar says what's left today, and what it was`() {
        // 740 less the 300 spent
        splitBar(lastDay, saved)!!.leftToday!! shouldBe (440.0 plusOrMinus Tiny)
        splitBar(lastDay, saved)!!.wasLeftToday shouldBe null
        // 100 more set aside
        val edited = splitBar(lastDay, saved.copy(amount = 500.0))!!
        edited.leftToday!! shouldBe (340.0 plusOrMinus Tiny)
        edited.wasLeftToday!! shouldBe (440.0 plusOrMinus Tiny)
        // A month over has no today, and a running one with days left says what's left a day.
        splitBar(lastDay.copy(current = false), saved)!!.leftToday shouldBe null
        splitBar(month, saved)!!.leftToday shouldBe null
    }

    @Test
    fun `without a salary, there's no bar`() {
        splitBar(month, saved.copy(salary = 0.0)) shouldBe null
        splitBar(month, saved.copy(fromIncome = true, income = 0.0)) shouldBe null
    }

    @Test
    fun `set aside past what's left, the bar still shows everything, the spending money nothing`() {
        val bar = splitBar(month, saved.copy(amount = 1500.0))!!

        bar.parts.getValue(Bucket.SpendingMoney) shouldBe 0.0
        bar.whole shouldBe 2360.0
        bar.parts.values.sum() shouldBe bar.whole
        bar.savedEnd shouldBe (1260.0 / 2360.0 plusOrMinus Tiny)
        // Everything saved past the salary: the mark stays on the bar.
        splitBar(month.copy(setAside = 3000.0), saved)!!.savedEnd shouldBe 1.0
    }

    @Test
    fun `set aside past what's left, the salary ends before the bar does, and the spending money below zero`() {
        val bar = splitBar(month, saved.copy(amount = 1500.0))!!

        bar.salaryEnd shouldBe (2000.0 / 2360.0 plusOrMinus Tiny)
        // 360 more than the salary, and the 219.20 spent.
        bar.belowZero!! shouldBe (579.20 plusOrMinus Tiny)
        bar.edited shouldBe true
    }

    @Test
    fun `within the salary, it ends with the bar, and nothing is below zero`() {
        val bar = splitBar(month, saved.copy(amount = 500.0))!!

        bar.salaryEnd shouldBe 1.0
        bar.belowZero shouldBe null
    }

    @Test
    fun `spent past what's free as saved, the spending money is below zero with nothing edited`() {
        val bar = splitBar(month.copy(spentByDay = List(15) { 60.0 }.toImmutableList()), saved)!!

        // 740 free, 900 spent.
        bar.belowZero!! shouldBe (160.0 plusOrMinus Tiny)
        bar.edited shouldBe false
        bar.salaryEnd shouldBe 1.0
    }

    @Test
    fun `a changed salary moves what's left a day and where the saved set aside ends`() {
        val bar = splitBar(month, saved.copy(salary = 2500.0))!!

        bar.whole shouldBe 2500.0
        bar.savedEnd shouldBe (1260.0 / 2500.0 plusOrMinus Tiny)
        bar.aDay!! shouldBe ((1240.0 - 219.20) / 15 plusOrMinus Tiny)
        bar.wasADay!! shouldBe (34.72 plusOrMinus HalfCent)
    }

    @Test
    fun `the Salary split's bar splits the salary as its rows do`() {
        val bar = splitBarParts(month)

        bar.parts.keys.toList() shouldBe Bucket.entries
        bar.parts.values.toList() shouldBe listOf(560.0, 300.0, 400.0, 740.0)
        bar.whole shouldBe 2000.0
        bar.salaryEnd shouldBe 1.0
    }

    @Test
    fun `with more taken than the salary, the spending money is nothing on the bar, and the salary ends first`() {
        val bar = barParts(salary = 1000.0, bills = 560.0, investments = 300.0, setAside = 400.0)

        bar.parts.getValue(Bucket.SpendingMoney) shouldBe 0.0
        bar.whole shouldBe 1260.0
        bar.salaryEnd shouldBe (1000.0 / 1260.0 plusOrMinus Tiny)
        // Nothing at all: no salary to end anywhere but at the end.
        barParts(salary = 0.0, bills = 0.0, investments = 0.0, setAside = 0.0).salaryEnd shouldBe 1.0
    }

    @Test
    fun `each line the salary's split leaves out is a row named for what's left out`() {
        leftOutRowName(LeftOutLine(R.string.left_out_income_amount, 10_000.0)) shouldBe R.string.buckets_income_left_out
        leftOutRowName(LeftOutLine(R.string.left_out_bills_amount, 120.0)) shouldBe R.string.buckets_bills_left_out
        leftOutRowName(LeftOutLine(R.string.left_out_invested_amount, 500.0)) shouldBe
            R.string.buckets_invested_left_out
        leftOutRowName(LeftOutLine(R.string.left_out_withdrawn_amount, 80.0)) shouldBe
            R.string.buckets_withdrawn_left_out
        leftOutRowName(LeftOutLine(R.string.left_out_amount, 50.0)) shouldBe R.string.left_out
    }

    @Test
    fun `a salary from income takes the month's income`() {
        val bar = splitBar(month, saved.copy(fromIncome = true, income = 2400.0))!!

        bar.whole shouldBe 2400.0
        bar.parts.getValue(Bucket.SpendingMoney) shouldBe 1140.0
        bar.aDay!! shouldBe ((1140.0 - 219.20) / 15 plusOrMinus Tiny)
    }
}

private const val Cent = 0.01
private val October: YearMonth = YearMonth.of(2026, 10)
private const val HalfCent = 0.005
private const val Tiny = 1e-9
