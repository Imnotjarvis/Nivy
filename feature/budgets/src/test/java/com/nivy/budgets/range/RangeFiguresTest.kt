package com.nivy.budgets.range

import com.nivy.budgets.buckets.Bucket
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.split.CategorySpend
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * June to November 2026 seen on November 15th, a salary of 2,000 with 400 set aside: five months
 * over, two of them over their spending money, and November half gone.
 */
class RangeFiguresTest {
    @Test
    fun `what was kept counts the months that are over, and how many stayed within`() {
        // when
        val kept = kept(SixMonths)!!

        // then: 52.90 - 59.40 + 211.80 - 96.00 + 186.50, of the 3,953 the five had
        kept.amount shouldBe (295.80 plusOrMinus Cent)
        kept.of shouldBe (3_953.0 plusOrMinus Cent)
        kept.parts shouldBe 5
        kept.within shouldBe 3
    }

    @Test
    fun `the months that went over are those over their spending money once whole`() {
        // given November, running, over what it had: not whole, so not named yet
        val novemberOver = SixMonths.parts.last().copy(spent = 2_000.0)

        // when
        val over = wentOver(range(SixMonths.parts.dropLast(1) + novemberOver))

        // then: July, 59.40 over, and September, 96.00 over
        over.map { it.first } shouldBe listOf(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 1))
        wentOver(range(listOf(November))) shouldBe emptyList()
    }

    @Test
    fun `nothing is kept or gone over before a month is whole`() {
        // given November alone, still running, and a month the range cuts in half
        val running = range(listOf(November))
        val cut = range(listOf(month(9, bills = 280.0, invested = 150.0, spent = 400.0, months = 0.5)))

        // then
        kept(running).shouldBeNull()
        kept(cut).shouldBeNull()
        // while what's left of all the range's spending money is still told
        leftOverall(running) shouldBe (520.80 plusOrMinus Cent)
        freeOverall(running) shouldBe (740.0 plusOrMinus Cent)
    }

    @Test
    fun `the tiles tell a month's spending so far, what was put away and the bills`() {
        // when
        val tiles = rangeTiles(SixMonths)

        // then: 3,876.40 spent over five months and a half
        tiles.spentAMonth!! shouldBe (704.80 plusOrMinus Cent)
        // 4,693 of spending money over six months
        tiles.toSpendAMonth!! shouldBe (782.17 plusOrMinus Cent)
        // 1,800 invested and 2,400 set aside, of 12,000
        tiles.putAway shouldBe (4_200.0 plusOrMinus Cent)
        tiles.putAwayTenths shouldBe 350
        tiles.billsAMonth!! shouldBe (517.83 plusOrMinus Cent)
        tiles.billsTenths shouldBe 259
    }

    @Test
    fun `the tiles' shares of the salary are their rows', as written`() {
        // given a month whose investments, 15.26 percent, are written 15.2: the tenths left over go
        // to the bills, the spending and what's not spent, which lost more by rounding down
        val june = range(listOf(month(6, bills = 517.80, invested = 305.20, spent = 601.60)))

        // when
        val rows = bucketTotals(june).associate { it.bucket to it.tenths!! }
        val tiles = rangeTiles(june)

        // then: what was put away is the investments' row and the set aside one together, 35.2
        // percent, where the 35.26 it is would be written 35.3 on its own
        rows[Bucket.Investments] shouldBe 152
        rows[Bucket.SetAside] shouldBe 200
        tiles.putAwayTenths shouldBe 152 + 200
        // and the bills' tile says what the bills' row says
        tiles.billsTenths shouldBe rows[Bucket.Bills]
    }

    @Test
    fun `without a salary, the tiles have no share of it to tell`() {
        val tiles = rangeTiles(range(SixMonths.parts.map { it.copy(salary = 0.0) }))

        tiles.putAwayTenths.shouldBeNull()
        tiles.billsTenths.shouldBeNull()
    }

    @Test
    fun `the best and the tightest months are among those that are over`() {
        // when
        val tiles = rangeTiles(SixMonths)

        // then: August kept the most; September went over the most, not November with its 520.80 left
        tiles.best!!.part.first shouldBe LocalDate.of(2026, 8, 1)
        tiles.best.left shouldBe (211.80 plusOrMinus Cent)
        tiles.tightest!!.part.first shouldBe LocalDate.of(2026, 9, 1)
        tiles.tightest.left shouldBe (-96.0 plusOrMinus Cent)
    }

    @Test
    fun `one month over has no best nor tightest to tell apart`() {
        // given October, over, and November
        val tiles = rangeTiles(range(listOf(SixMonths.parts[4], November)))

        // then
        tiles.best.shouldBeNull()
        tiles.tightest.shouldBeNull()
    }

    @Test
    fun `budgets are kept a month at a time, in the months that are over`() {
        // when
        val figures = budgetFigures(SixMonths)
        val tiles = rangeTiles(SixMonths)

        // then: groceries went over in September, eating out three times, leisure never
        figures.map { it.kept } shouldBe listOf(4, 2, 5)
        figures.map { it.whole } shouldBe listOf(5, 5, 5)
        tiles.budgetsKept shouldBe BudgetsKept(kept = 11, of = 15, budgets = 3, parts = 5)
        // 1,412.60 of groceries over five months and a half
        figures.first().aMonth!! shouldBe (256.84 plusOrMinus Cent)
    }

    @Test
    fun `a month the range cuts has as much of a budget as it has of the month`() {
        // given half of September, with a budget of 300 a month
        val half = month(9, bills = 280.0, invested = 150.0, spent = 400.0, months = 0.5)
        val range = range(listOf(half), budgets = listOf(BudgetSpent(Groceries, listOf(180.0).toImmutableList())))

        // when
        val figure = budgetFigures(range).single()

        // then: its limit is 150, and it isn't counted, whole months being the ones compared
        figure.limits shouldBe listOf(150.0)
        figure.whole shouldBe 0
        figure.kept shouldBe 0
        rangeTiles(range).budgetsKept.shouldBeNull()
    }

    @Test
    fun `the buckets add up over the range, each with a month's average and its share of the salary`() {
        // when
        val totals = bucketTotals(SixMonths)

        // then
        totals.map { it.bucket } shouldBe
            listOf(Bucket.Bills, Bucket.Investments, Bucket.SetAside, Bucket.SpendingMoney)
        totals.map { it.amount }.zip(listOf(3_107.0, 1_800.0, 2_400.0, 3_876.40)).forEach { (amount, expected) ->
            amount shouldBe (expected plusOrMinus Cent)
        }
        // The bills, investments and what's set aside over all six months; the spending over what's gone.
        totals.map { it.aMonth!! }.zip(listOf(517.83, 300.0, 400.0, 704.80)).forEach { (average, expected) ->
            average shouldBe (expected plusOrMinus Cent)
        }
        totals.last().share!! shouldBe (0.323 plusOrMinus 0.001)
    }

    @Test
    fun `the salary's rows, as written, come to 100_0 percent with what's not spent`() {
        // when
        val buckets = bucketTotals(SixMonths).map { it.tenths!! }
        val left = notSpent(SixMonths).tenths!!

        // then: 25.89, 15.0, 20.0, 32.30 and 6.81 percent of the 12,000
        buckets shouldBe listOf(259, 150, 200, 323)
        left shouldBe 68
        (buckets.sum() + left) shouldBe 1000
    }

    @Test
    fun `once over, the salary's rows come to 100_0 percent and what went over`() {
        // given September, 96 over, and October half gone with 50 left so far: 46 over, of 4,000
        val october = month(10, bills = 512.0, invested = 200.0, spent = 838.0, elapsed = 0.5)
        val over = range(listOf(SixMonths.parts[3], october))

        // when
        val buckets = bucketTotals(over).map { it.tenths!! }
        val gone = notSpent(over).tenths!!

        // then: what went over is written as it is, 1.15 percent, and the buckets are that far over
        gone shouldBe 12
        buckets.sum() shouldBe 1000 + gone
    }

    @Test
    fun `without a salary, the rows have nothing written for a share`() {
        val none = range(SixMonths.parts.map { it.copy(salary = 0.0) })

        bucketTotals(none).map { it.tenths } shouldBe listOf(null, null, null, null)
        notSpent(none).tenths.shouldBeNull()
    }

    @Test
    fun `what's not spent of the salary tells what of it is the running month's`() {
        // when
        val notSpent = notSpent(SixMonths)

        // then: what's left of the 12,000, what the months over kept and November's 520.80
        notSpent.amount shouldBe (816.60 plusOrMinus Cent)
        notSpent.share!! shouldBe (0.068 plusOrMinus 0.001)
        notSpent.notOver!!.amount shouldBe (520.80 plusOrMinus Cent)
        notSpent.notOver.toCome shouldBe false
    }

    @Test
    fun `what's not spent tells what of it is in months not over yet, those still to come among them`() {
        // given October, over, November running, and December still to come with all of its 740
        val december = month(12, bills = 560.0, invested = 300.0, spent = 0.0, elapsed = 0.0)

        // when
        val notSpent = notSpent(range(listOf(SixMonths.parts[4], November, december)))

        // then: October kept 186.50, November has 520.80 left
        notSpent.amount shouldBe (1_447.30 plusOrMinus Cent)
        notSpent.notOver!!.amount shouldBe (1_260.80 plusOrMinus Cent)
        notSpent.notOver.toCome shouldBe true
    }

    @Test
    fun `with every month over, what's not spent has no note`() {
        // when
        val notSpent = notSpent(range(SixMonths.parts.take(5)))

        // then
        notSpent.amount shouldBe (295.80 plusOrMinus Cent)
        notSpent.notOver.shouldBeNull()
    }

    @Test
    fun `what's not spent says nothing of a running month already over`() {
        // given August, which kept 211.80, and September half gone and already 60 over
        val september = month(9, bills = 560.0, invested = 300.0, spent = 800.0, elapsed = 0.5)

        // when
        val notSpent = notSpent(range(listOf(SixMonths.parts[2], september)))

        // then
        notSpent.amount shouldBe (151.80 plusOrMinus Cent)
        notSpent.notOver.shouldBeNull()
    }

    @Test
    fun `below zero, what's not spent is how far the salary was gone over, with no note`() {
        // given September, 96 over, and October half gone with 50 left so far
        val october = month(10, bills = 512.0, invested = 200.0, spent = 838.0, elapsed = 0.5)

        // when
        val notSpent = notSpent(range(listOf(SixMonths.parts[3], october)))

        // then: 46 over, of the 4,000
        notSpent.amount shouldBe (-46.0 plusOrMinus Cent)
        notSpent.share!! shouldBe (0.0115 plusOrMinus 0.0001)
        notSpent.notOver.shouldBeNull()
    }

    @Test
    fun `what's not spent has no note when the running month has more left than all of it`() {
        // given September, 96 over, and October half gone with 200 left so far
        val october = month(10, bills = 512.0, invested = 200.0, spent = 688.0, elapsed = 0.5)

        // when
        val notSpent = notSpent(range(listOf(SixMonths.parts[3], october)))

        // then: 104 not spent, which October's 200 can't be a part of
        notSpent.amount shouldBe (104.0 plusOrMinus Cent)
        notSpent.notOver.shouldBeNull()
    }

    @Test
    fun `where it went lists the biggest categories, then the rest of them in one row`() {
        // when
        val rows = whereItWent(SixMonths, most = 5)

        // then
        rows.map { it.name } shouldBe listOf("Groceries", "Eating out", "Shopping", "Leisure", "Transport", null)
        rows.first().share shouldBe (0.364 plusOrMinus 0.001)
        rows.first().aMonth!! shouldBe (256.84 plusOrMinus Cent)
        // Health and what has no category
        rows.last().rest shouldBe true
        rows.last().amount shouldBe (254.10 plusOrMinus Cent)
        rows.sumOf { it.share } shouldBe (1.0 plusOrMinus 0.001)
        rows.sumOf { it.tenths } shouldBe 1000
    }

    @Test
    fun `nothing spent lists nothing`() {
        // given
        val december = month(12, bills = 500.0, invested = 300.0, spent = 0.0, elapsed = 0.0)
        val unspent = range(listOf(december), spends = emptyList())

        // then
        whereItWent(unspent) shouldBe emptyList()
        rangeTiles(unspent).spentAMonth.shouldBeNull()
    }

    private companion object {
        const val Cent = 0.01
        const val Salary = 2_000.0
        const val SetAside = 400.0

        val Groceries = budget("Groceries", 300.0)
        val EatingOut = budget("Eating out", 120.0)
        val Leisure = budget("Leisure", 150.0)

        // A month of 2026: all of it unless [months] says less, over unless [elapsed] says less.
        fun month(
            number: Int,
            bills: Double,
            invested: Double,
            spent: Double,
            months: Double = 1.0,
            elapsed: Double = months,
        ): RangePart {
            val calendar = YearMonth.of(2026, number)
            return RangePart(
                first = calendar.atDay(1),
                last = calendar.atEndOfMonth(),
                months = months,
                elapsed = elapsed,
                whole = months == 1.0 && elapsed == 1.0,
                salary = Salary * months,
                bills = bills,
                investments = invested,
                setAside = SetAside * months,
                spent = spent,
            )
        }

        val November = month(11, bills = 560.0, invested = 300.0, spent = 219.20, elapsed = 0.5)

        val Spends = listOf(
            CategorySpend("Groceries", 1_412.60),
            CategorySpend("Eating out", 742.30),
            CategorySpend("Shopping", 612.80),
            CategorySpend("Leisure", 498.40),
            CategorySpend("Transport", 356.20),
            CategorySpend("Health", 142.70),
            CategorySpend(null, 111.40),
        )

        fun range(
            parts: List<RangePart>,
            spends: List<CategorySpend> = Spends,
            budgets: List<BudgetSpent> = emptyList(),
        ) = BudgetRange(
            step = ChartStep.Month,
            parts = parts.toImmutableList(),
            whereItWent = spends.toImmutableList(),
            budgets = budgets.toImmutableList(),
        )

        val SixMonths = range(
            parts = listOf(
                month(6, bills = 505.0, invested = 300.0, spent = 742.10),
                month(7, bills = 498.0, invested = 300.0, spent = 861.40),
                month(8, bills = 472.0, invested = 400.0, spent = 516.20),
                month(9, bills = 560.0, invested = 300.0, spent = 836.00),
                month(10, bills = 512.0, invested = 200.0, spent = 701.50),
                November,
            ),
            budgets = listOf(
                BudgetSpent(Groceries, listOf(262.40, 281.10, 198.30, 312.60, 240.00, 118.20).toImmutableList()),
                BudgetSpent(EatingOut, listOf(118.00, 162.40, 84.20, 171.30, 144.10, 62.30).toImmutableList()),
                BudgetSpent(Leisure, listOf(96.00, 140.20, 52.40, 133.60, 52.20, 24.00).toImmutableList()),
            ),
        )

        fun budget(name: String, amount: Double) = Budget(
            id = BudgetId(UUID.nameUUIDFromBytes(name.toByteArray())),
            name = NotBlankTrimmedString.unsafe(name),
            amount = PositiveDouble.unsafe(amount),
            categories = emptyList(),
            accounts = emptyList(),
            orderNum = 0.0,
        )
    }
}
