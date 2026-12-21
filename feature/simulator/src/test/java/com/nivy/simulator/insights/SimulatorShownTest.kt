package com.nivy.simulator.insights

import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.simulator.RoomScale
import com.nivy.simulator.SimulatorSample
import com.nivy.simulator.sharePercent
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.wallet.domain.pure.simulator.UsualMonth
import com.nivy.wallet.ui.component.approxAmount
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

/**
 * What an answer keeps of each panel the simulator lends, over the year from December 2026 of the
 * sample's person: 1,980 EUR in a month and 3,960 in December, 1,480 out, and 8,109.55 of savings. The
 * same figures as the simulator's own for the same items, and by hand.
 */
class SimulatorShownTest {
    @Test
    fun `the savings with 250 more a month are the simulator's for a repeating expense of as much`() {
        // given
        val savings = checkNotNull(SimulatorSample.state(items = listOf(Subscription)).projection).savings

        // when
        val shown = savingsWith(change = 250.0).shouldNotBeNull()

        // then
        shown.with shouldBe savings.with
        shown.without shouldBe savings.without
        shown.lowestIn shouldBe savings.lowest.month
        shown.low shouldBe savings.lowest.low
        shown.backBy shouldBe savings.backBy
    }

    @Test
    fun `the savings with 250 more a month, by hand`() {
        // when
        val shown = savingsWith(change = 250.0).shouldNotBeNull()

        // then: December leaves 2,480, and each month after it 500, without the 250
        shown.first shouldBe December
        shown.change shouldBe 250.0
        shown.start shouldBe 8_109.55
        shown.without.size shouldBe 12
        shown.without.first() shouldBe (10_589.55 plusOrMinus Cent)
        shown.without.last() shouldBe (16_089.55 plusOrMinus Cent)
        // Each month still adds to them, so they're lowest at December's end, likely 250 less, to a euro of
        // the draws, and some 500 less than that in a busier month
        shown.lowestIn shouldBe December
        shown.with.size shouldBe 12
        shown.with.first().likely shouldBe (10_339.55 plusOrMinus 1.0)
        approxAmount(shown.low) shouldBe "9,840"
        shown.spending shouldBe (1_730.0 plusOrMinus Cent)
        shown.backBy.shouldBeNull()
    }

    @Test
    fun `savings the change takes below where they start are back in the month of a thirteenth pay`() {
        // given the year from July 2027 on, 700 more a month taking 200 from the savings each month but December
        val ahead = SimulatorSample.Ahead.copy(
            first = YearMonth.of(2027, 7),
            months = SimulatorSample.Ahead.months?.drop(7),
        )

        // when
        val shown = savingsWith(change = 700.0, ahead = ahead).shouldNotBeNull()

        // then 7,109.55 at November's end, and 1,780 more in December
        shown.first shouldBe YearMonth.of(2027, 7)
        shown.lowestIn shouldBe YearMonth.of(2027, 11)
        shown.with[4].likely shouldBe (7_109.55 plusOrMinus 100.0)
        shown.with[5].likely shouldBe (8_889.55 plusOrMinus 100.0)
        shown.backBy shouldBe YearMonth.of(2027, 12)
    }

    @Test
    fun `the money pressure with 250 more a month is the simulator's for a repeating expense of as much`() {
        // given
        val projection = checkNotNull(SimulatorSample.state(items = listOf(Subscription)).projection)

        // when
        val shown = pressureWith(change = 250.0).shouldNotBeNull()

        // then
        shown.simulated.map { Triple(it.month, it.share, it.shareBefore) } shouldBe
            projection.months.map { Triple(it.month, it.share, it.shareBefore) }
        shown.share shouldBe projection.most.month.share
        shown.shareBefore shouldBe projection.most.shareBefore
        shown.saved shouldBe projection.most.month.change
        // 1,730 of 1,980 most months, up from 1,480, and 250 left
        sharePercent(shown.share) shouldBe "87%"
        sharePercent(shown.shareBefore) shouldBe "75%"
        shown.saved shouldBe (250.0 plusOrMinus Cent)
        shown.runsOut.shouldBeNull()
    }

    @Test
    fun `with 250 less a month, what goes out is less of the money in than usual`() {
        // when
        val shown = pressureWith(change = -250.0).shouldNotBeNull()

        // then 1,230 in place of 1,480, of the 3,960 in December and of the 1,980 in January
        val (december, january) = shown.simulated
        december.month shouldBe December
        december.share shouldBe (0.3106 plusOrMinus 0.0001)
        december.shareBefore shouldBe (0.3737 plusOrMinus 0.0001)
        january.share shouldBe (0.6212 plusOrMinus 0.0001)
        january.shareBefore shouldBe (0.7475 plusOrMinus 0.0001)
        shown.change shouldBe -250.0
        shown.share shouldBe january.share
        shown.shareBefore shouldBe january.shareBefore
        shown.saved shouldBe (750.0 plusOrMinus Cent)
        shown.runsOut.shouldBeNull()
        // and the savings end 250 a month over where they would without it
        val savings = savingsWith(change = -250.0).shouldNotBeNull()
        savings.without.last() shouldBe (16_089.55 plusOrMinus Cent)
        savings.with.first().likely shouldBe (10_839.55 plusOrMinus 1.0)
        savings.with.last().likely shouldBe (19_089.55 plusOrMinus 100.0)
        savings.spending shouldBe (1_230.0 plusOrMinus Cent)
    }

    @Test
    fun `a change that takes more than comes in says when the savings run out`() {
        // when 2,400 more a month takes 1,900 from them, all but in December
        val shown = pressureWith(change = 2_400.0).shouldNotBeNull()

        // then 589.55 is left at April's end, and nothing at May's
        shown.saved shouldBe (-1_900.0 plusOrMinus Cent)
        shown.runsOut shouldBe YearMonth.of(2027, 5)
    }

    @Test
    fun `no more can be taken off than each month of the year spends`() {
        // given 200 going out in March 2027, and nothing in December 2027, the year over
        val ahead = SimulatorSample.Ahead.withMonth(3) { copy(planned = 0.0, everyday = 200.0) }
            .withMonth(12) { copy(planned = 0.0, everyday = 0.0) }

        // then
        savingsWith(change = -200.0, ahead = ahead).shouldNotBeNull()
        pressureWith(change = -200.0, ahead = ahead).shouldNotBeNull().simulated[3].share shouldBe 0.0
        savingsWith(change = -200.01, ahead = ahead).shouldBeNull()
        pressureWith(change = -200.01, ahead = ahead).shouldBeNull()
        // and in the sample's own year, all of the 1,480 and no more
        pressureWith(change = -1_480.0).shouldNotBeNull().share shouldBe 0.0
        pressureWith(change = -1_480.01).shouldBeNull()
    }

    @Test
    fun `without a change, or with one no month could have, there's nothing to show`() {
        listOf(null, 0.0, -0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e300).forEach {
            savingsWith(change = it).shouldBeNull()
            pressureWith(change = it).shouldBeNull()
        }
    }

    @Test
    fun `spending is a share of the money in only when most months have some`() {
        // given money in in 6 and in 7 months of the 12, whatever the years after have
        val half = SimulatorSample.Ahead.withPayIn(6)
        val most = SimulatorSample.Ahead.withPayIn(7)

        // then
        half.bringsMoneyIn shouldBe false
        pressureWith(change = 250.0, ahead = half).shouldBeNull()
        most.bringsMoneyIn shouldBe true
        pressureWith(change = 250.0, ahead = most).shouldNotBeNull().share.isFinite() shouldBe true
        // The savings go on all the same
        savingsWith(change = 250.0, ahead = half).shouldNotBeNull()
    }

    @Test
    fun `one purchase at a price, over a floor, is the simulator's for the same expense`() {
        // given 1,400 in December, keeping 3,000
        val own = checkNotNull(SimulatorSample.state(items = listOf(Purchase), floor = 3_000.0).room).under

        // when
        val shown = roomFor(price = 1_400.0, floor = 3_000.0).shouldNotBeNull()

        // then up to 7,350, on an axis to 10,000 with an amount every 2,500
        shown.month shouldBe December
        shown.floor shouldBe 3_000.0
        shown.runs shouldBe 2_000
        shown.largest shouldBe 7_350.0
        shown.scale shouldBe RoomScale(from = 0.0, step = 50.0, stops = 200, labelStep = 2_500.0)
        shown.under shouldBe List(201) { own.count(it * 50.0) }
        shown.asked shouldBe PriceShown(1_400.0, own.count(1_400.0))
        // Its risk under 1%, fewer than 10 runs in 2,000
        shown.asked.shouldNotBeNull().under shouldBeLessThan 10
    }

    @Test
    fun `one purchase without a price or a floor has the same line down to zero, and nothing marked`() {
        // given
        val own = checkNotNull(SimulatorSample.state(items = listOf(Purchase)).room).under

        // when
        val shown = roomFor().shouldNotBeNull()

        // then up to 3,000 more than over a floor of 3,000, in steps of 500 from 10,000 on
        shown.floor shouldBe 0.0
        shown.largest shouldBe 10_000.0
        shown.under shouldBe shown.scale.values.map { own.count(it) }
        shown.under.first() shouldBe 0
        shown.under.last() shouldBe 2_000
        shown.asked.shouldBeNull()
    }

    @Test
    fun `no price keeps a floor the savings are likely under`() {
        // given 10,589.55 at December's end with nothing bought

        // when
        val shown = roomFor(price = 1_400.0, floor = 11_000.0).shouldNotBeNull()

        // then more than one run in ten goes under, whatever the price
        shown.largest.shouldBeNull()
        shown.under.first() shouldBeGreaterThan 200
        shown.asked.shouldNotBeNull().under shouldBeGreaterThan 200
        // and without a price, the axis still goes past a usual month's pay
        val unpriced = roomFor(floor = 100_000.0).shouldNotBeNull()
        unpriced.largest.shouldBeNull()
        unpriced.under.toSet() shouldBe setOf(2_000)
        unpriced.scale shouldBe RoomScale(from = 0.0, step = 20.0, stops = 200, labelStep = 1_000.0)
    }

    @Test
    fun `a price of nothing or less, or a floor below zero, has nothing to show`() {
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 1e300).forEach { roomFor(price = it).shouldBeNull() }
        listOf(-0.01, Double.NaN, Double.POSITIVE_INFINITY, 1e300).forEach { roomFor(floor = it).shouldBeNull() }
    }

    @Test
    fun `an answer keeps no more of one purchase than its line, in under 15 KB`() {
        listOf(null, 0.01, 99.99, 1_400.0, 123_456.78, 9e14).forEach { price ->
            listOf(null, 3_000.0, 987_654.32).forEach { floor ->
                val shown = roomFor(price, floor).shouldNotBeNull()
                shown.under.size shouldBeInRange 126..251
                Json.encodeToString(RoomShown.serializer(), shown).length shouldBeLessThan 15 * 1_024
            }
        }
    }

    @Test
    fun `without months ahead there's nothing to show`() {
        // given too little of the past
        val ahead = SimulatorSample.Ahead.copy(months = null)

        // then
        savingsWith(change = 250.0, ahead = ahead).shouldBeNull()
        pressureWith(change = 250.0, ahead = ahead).shouldBeNull()
        roomFor(price = 1_400.0, ahead = ahead).shouldBeNull()
        ahead.bringsMoneyIn shouldBe false
    }

    private fun savingsWith(change: Double?, ahead: MonthsAhead = SimulatorSample.Ahead) =
        whatIfSavingsShown(ahead, change, "EUR", draws())

    private fun pressureWith(change: Double?, ahead: MonthsAhead = SimulatorSample.Ahead) =
        pressureShown(ahead, change, "EUR", draws())

    private fun roomFor(price: Double? = null, floor: Double? = null, ahead: MonthsAhead = SimulatorSample.Ahead) =
        roomShown(ahead, price, floor, "EUR", draws())

    // The day's draws, as the simulator has them.
    private fun draws() = Random(SimulatorSample.November9.localDateNow().toEpochDay())

    // The month at [index] of these [changed].
    private fun MonthsAhead.withMonth(index: Int, changed: UsualMonth.() -> UsualMonth): MonthsAhead =
        copy(months = months?.mapIndexed { at, month -> if (at == index) month.changed() else month })

    // Money in only in the first [count] of the year's months, and in all of the years after.
    private fun MonthsAhead.withPayIn(count: Int): MonthsAhead =
        (count until 12).fold(this) { ahead, index -> ahead.withMonth(index) { copy(plannedIncome = 0.0) } }

    private companion object {
        const val Cent = 0.01
        val December: YearMonth = YearMonth.of(2026, 12)

        // 250 EUR every month from December on, and 1,400 EUR once, in December.
        val Subscription = SimulatorSample.Laptop.copy(
            kind = SimulationItemKind.Repeating(
                amount = PositiveDouble.unsafe(250.0),
                months = PositiveInt.unsafe(1),
                from = December,
                until = null,
                income = false,
            ),
        )
        val Purchase = SimulatorSample.Laptop.copy(
            kind = SimulationItemKind.Once(PositiveDouble.unsafe(1_400.0), December, income = false),
        )
    }
}
