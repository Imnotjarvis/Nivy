package com.nivy.balance.detail

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.domain.usecase.split.Carried
import com.nivy.domain.usecase.split.RunningMonth
import com.nivy.wallet.domain.pure.forecast.lowestAhead
import com.nivy.wallet.domain.pure.spending.DayAmount
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.runway
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.DueBill
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.domain.pure.util.SizeEdgesInEuros
import com.nivy.wallet.ui.component.shareTenths
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

class MonthStatsTest {

    @Test
    fun `a month's purchases tell how much, how often and how big`() {
        val habits = november()!!

        habits.spent shouldBe (352.85 plusOrMinus Cent)
        habits.perDay shouldBe (39.21 plusOrMinus Cent)
        // The habit tiles count the purchases made by choice: not Spotify's and Netflix's.
        habits.purchases shouldBe 15
        habits.median shouldBe (9.60 plusOrMinus Cent)
        habits.average shouldBe (327.87 / 15 plusOrMinus Cent)
        habits.savedShare!! shouldBe ((1_650.0 - 352.85) / 1_650.0 plusOrMinus Cent)
    }

    @Test
    fun `when it's spent, the busiest weekday, weekends against weekdays, and the time of day`() {
        val habits = november()!!

        habits.busiest shouldBe DayOfWeek.THURSDAY
        habits.byWeekday[DayOfWeek.THURSDAY.ordinal] shouldBe (130.30 plusOrMinus Cent)
        // Its share of the spending, as the finding under the weekdays writes it: 39.7%.
        shareTenths(habits.byWeekday[DayOfWeek.THURSDAY.ordinal] / habits.chosenSpent) shouldBe 397
        // Three weekend days at 154.30 in all, six weekdays at 173.57 without the subscriptions.
        habits.weekendRatio!! shouldBe (154.30 / 3 / (173.57 / 6) plusOrMinus Cent)
        habits.noSpendDays shouldBe 2
        // Morning, afternoon, evening, night, of the purchases made by choice.
        val amounts = habits.timeOfDay!!.map { it * 327.87 }
        amounts[0] shouldBe (42.00 plusOrMinus Cent)
        amounts[1] shouldBe (136.66 plusOrMinus Cent)
        amounts[2] shouldBe (136.31 plusOrMinus Cent)
        amounts[Night] shouldBe (12.90 plusOrMinus Cent)
    }

    @Test
    fun `a purchase at midnight sharp has no time of its own, and stays out of the time of day`() {
        val untimed = Purchases + spend(9, 0, "Rent top-up", Housing, 500.0)

        val habits = habits(untimed)!!

        habits.timeOfDay!!.sum() shouldBe (1.0 plusOrMinus Cent)
        habits.timeOfDay[Night] shouldBe (12.90 / 327.87 plusOrMinus Cent)
    }

    @Test
    fun `sizes and small purchases, in bands from the edges`() {
        val habits = november()!!

        habits.sizes.map { it.count } shouldBe listOf(4, 5, 4, 2, 0)
        habits.small.count shouldBe 9
        // Their share of the spending: the bands' under the edge together.
        habits.sizes.filter { band -> band.to?.let { it <= habits.small.under } == true }
            .sumOf { it.share } shouldBe (53.26 / 327.87 plusOrMinus Cent)
    }

    @Test
    fun `the sizes' shares, as their bars write them, come to 100,0 percent`() {
        val habits = november()!!

        // 3.75%, 12.49%, 26.20% and 57.55%: each rounded on its own, they'd come to 100.1%.
        sizeTenths(habits.sizes) shouldBe listOf(37, 125, 262, 576, 0)
        sizeTenths(habits.sizes).sum() shouldBe 1_000
    }

    @Test
    fun `what the small purchases make is written as their bars together`() {
        val november = november()!!
        november.small.under shouldBe 15.0
        smallTenths(november.sizes, november.small.under) shouldBe 37 + 125

        // 4.44% and 12.44% are written 4.4% and 12.4%, and the two as 16.8%: on their own, the
        // 16.88% they make would be written 16.9%, a tenth more than the bars above it add up to.
        val sizes = bands(0.0444, 0.1244, 0.2606, 0.5706, 0.0)
        sizeTenths(sizes) shouldBe listOf(44, 124, 261, 571, 0)
        smallTenths(sizes, under = 15.0) shouldBe 44 + 124
    }

    @Test
    fun `with no band under the small purchases' edge, they make nothing`() {
        smallTenths(bands(0.5, 0.5), under = 2.0) shouldBe 0
    }

    @Test
    fun `fixed is the bills and subscriptions paid, and those still due`() {
        val habits = november()!!

        habits.fixed.amount shouldBe (24.98 + 745.55 plusOrMinus Cent)
        habits.fixed.count shouldBe 6
        habits.flexible.amount shouldBe (352.85 - 24.98 plusOrMinus Cent)
        habits.flexible.count shouldBe 15
    }

    @Test
    fun `categories against as many days of the month before, new where there was none`() {
        val habits = november()!!

        val changes = habits.categories.associateBy { it.category }
        changes.getValue(Shopping).change.shouldBeNull()
        changes.getValue(Groceries).change!! shouldBe ((64.16 - 72.90) / 72.90 plusOrMinus Cent)
        habits.categories.first().category shouldBe Shopping
    }

    @Test
    fun `what was spent says a balance too where adjusted ones are all there is of it`() {
        val adjusted = spend(5, 17, AdjustTitle, Shopping, 3_000.0).copy(kind = AmountKind.Mixed)
        val rent = spend(3, 9, "Rent", Housing, 550.0, recurring = true)

        with(habits(listOf(adjusted))!!) {
            listOf(spentKind, chosenKind) shouldBe listOf(AmountKind.Mixed, AmountKind.Mixed)
        }
        // With a bill beside it, what's by choice still does, and so does its category.
        with(habits(listOf(adjusted, rent))!!) {
            listOf(spentKind, chosenKind) shouldBe listOf(AmountKind.Spending, AmountKind.Mixed)
            categories.map { it.category to it.kind } shouldBe
                listOf(Shopping to AmountKind.Mixed, Housing to AmountKind.Spending)
        }
        with(habits(Purchases + adjusted)!!) {
            listOf(spentKind, chosenKind) shouldBe listOf(AmountKind.Spending, AmountKind.Spending)
            categories.first() shouldBe CategoryChange(Shopping, 3_130.30, change = null, AmountKind.Spending)
        }
    }

    @Test
    fun `a category out of the ordinary by an adjusted balance alone says it too`() {
        // given: six months with nothing in them
        val past = (5..10).map { month ->
            PastMonth(days = (1..30).map { LocalDate.of(2026, month, it) }, spends = emptyList())
        }
        val spend = spend(5, 17, AdjustTitle, Shopping, 3_000.0)
        fun kinds(vararg spends: Flow) =
            unusual(spends.toList(), elapsed = 9, past, atLeast = 10.0)!!.categories.map { it.kind }

        // then
        kinds(spend.copy(kind = AmountKind.Mixed)) shouldBe listOf(AmountKind.Mixed)
        kinds(spend.copy(kind = AmountKind.Mixed), spend) shouldBe listOf(AmountKind.Spending)
    }

    @Test
    fun `the top place is the most visited, whatever the case of its titles`() {
        val habits = habits(Purchases + spend(9, 21, "bar roma", EatingOut, 4.0))!!

        habits.topPlace!!.name shouldBe "Bar Roma"
        habits.topPlace.visits shouldBe 6
    }

    @Test
    fun `a day with only a bill or a subscription is a day without spending`() {
        val habits = habits(Purchases + spend(3, 9, "Gym", Leisure, 35.0, recurring = true))!!

        // The 3rd and the 6th.
        habits.noSpendDays shouldBe 2
    }

    @Test
    fun `days without spending count from the first paid transaction's day`() {
        val habits = habits(Purchases, trackedSince = LocalDate.of(2026, 11, 4))!!

        // Of the 4th to the 9th, the 6th.
        habits.noSpendDays shouldBe 1
        habits.trackedDays shouldBe 6
    }

    @Test
    fun `the average a day leaves out the days before the first paid transaction`() {
        // given 20 a day from the 4th, the first ever, to the 9th
        val lunches = (4..9).map { day -> spend(day, 13, "Lunch", EatingOut, 20.0) }

        habits(lunches, trackedSince = LocalDate.of(2026, 11, 4))!!.perDay shouldBe (20.0 plusOrMinus Cent)
    }

    @Test
    fun `weekends against weekdays leave out the days before the first paid transaction`() {
        // given 20 a day from Monday the 2nd, the first ever, to the 9th: Sunday the 1st wasn't tracked
        val lunches = (2..9).map { day -> spend(day, 13, "Lunch", EatingOut, 20.0) }

        habits(lunches, trackedSince = LocalDate.of(2026, 11, 2))!!.weekendRatio!! shouldBe (1.0 plusOrMinus Cent)
    }

    @Test
    fun `a month of bills and subscriptions only has no typical purchase`() {
        val habits = habits(listOf(spend(2, 7, "Spotify", Subscriptions, 10.99, recurring = true)))!!

        habits.purchases shouldBe 0
        habits.median.shouldBeNull()
        habits.fixed.amount shouldBe (10.99 + 745.55 plusOrMinus Cent)
    }

    @Test
    fun `no purchases, no habits`() {
        habits(emptyList()).shouldBeNull()
    }

    @Test
    fun `purchases that add up to nothing tell no habits`() {
        habits(listOf(spend(3, 12, "Lunch", EatingOut, 0.0))).shouldBeNull()
    }

    @Test
    fun `free to spend is what's left of the spending money for each day still to come`() {
        // The Budget tab's sample month on the 15th: of the 740 of spending money, 219.20 spent.
        val free = split().freeToSpend(carried = null)!!

        free.spent shouldBe (219.20 plusOrMinus Cent)
        free.left shouldBe (520.80 plusOrMinus Cent)
        free.daysLeft shouldBe 15
        free.perDay shouldBe (34.72 plusOrMinus Cent)
    }

    @Test
    fun `what's charged later in the month is taken off free to spend`() {
        // 60 bought by card, charged on the 20th.
        val free = split(chargedLaterByDay = List(15) { if (it == 4) 60.0 else 0.0 }).freeToSpend(carried = null)!!

        free.spent shouldBe (279.20 plusOrMinus Cent)
        free.left shouldBe (460.80 plusOrMinus Cent)
        free.perDay shouldBe (30.72 plusOrMinus Cent)
    }

    @Test
    fun `past the spending money, nothing is left to spend`() {
        val free = split(spentByDay = List(14) { 0.0 } + 800.0).freeToSpend(carried = null)!!

        free.left shouldBe (-60.0 plusOrMinus Cent)
    }

    @Test
    fun `what earlier months went over is taken off free to spend, and said`() {
        // given: 100 over since August, carried into November
        val free = split().freeToSpend(Carried(-100.0, YearMonth.of(2026, 8)))!!

        free.spent shouldBe (219.20 plusOrMinus Cent)
        free.left shouldBe (420.80 plusOrMinus Cent)
        free.perDay shouldBe (28.05 plusOrMinus Cent)
        free.over shouldBe EarlierOver(100.0, first = YearMonth.of(2026, 8), last = YearMonth.of(2026, 10))
    }

    @Test
    fun `over by more than the month has left, nothing is left to spend`() {
        val free = split().freeToSpend(Carried(-600.0, YearMonth.of(2026, 10)))!!

        free.left shouldBe (-79.20 plusOrMinus Cent)
        free.over shouldBe EarlierOver(600.0, first = YearMonth.of(2026, 10), last = YearMonth.of(2026, 10))
    }

    @Test
    fun `what earlier months saved adds nothing to free to spend`() {
        split().freeToSpend(Carried(430.0, YearMonth.of(2026, 6))) shouldBe split().freeToSpend(carried = null)
        split().freeToSpend(Carried(0.0, YearMonth.of(2026, 6))) shouldBe split().freeToSpend(carried = null)
    }

    @Test
    fun `on the month's last day, there's no free to spend`() {
        split(spentByDay = List(30) { 0.0 }).freeToSpend(carried = null).shouldBeNull()
    }

    @Test
    fun `without a salary, there's no free to spend`() {
        split(salary = 0.0).freeToSpend(carried = null).shouldBeNull()
    }

    @Test
    fun `a month that isn't the current one has no free to spend`() {
        split(current = false, spentByDay = emptyList()).freeToSpend(carried = null).shouldBeNull()
    }

    @Test
    fun `the lowest point ahead, when below today's balance`() {
        val days = (1..5).map { LocalDate.of(2026, 11, it) }

        lowestAhead(days, listOf(100.0, 90.0, 85.0, 40.0, 60.0), actualDays = 2) shouldBe DayAmount(days[3], 40.0)
        lowestAhead(days, listOf(100.0, 90.0, 95.0, 100.0, 120.0), actualDays = 2).shouldBeNull()
    }

    @Test
    fun `the money lasts the balance over the months that had spending`() {
        val runway = runway(balance = 12_000.0, monthlySpending = listOf(1_000.0, 0.0, 1_400.0))!!

        runway.monthly shouldBe 1_200.0
        runway.months shouldBe 10.0
        runway.over shouldBe 2
        runway(balance = -5.0, monthlySpending = listOf(1_000.0)).shouldBeNull()
        runway(balance = 500.0, monthlySpending = listOf(0.0)).shouldBeNull()
    }

    private fun november(): Habits? = habits(Purchases)

    // Bands from the euro edges, each with its share of the spending.
    private fun bands(vararg shares: Double): List<SizeBand> = shares.mapIndexed { index, share ->
        val bounds = listOf(0.0) + SizeEdgesInEuros
        SizeBand(from = bounds[index], to = SizeEdgesInEuros.getOrNull(index), count = 1, share = share)
    }

    private fun MonthSplit.freeToSpend(carried: Carried?) = RunningMonth(split = this, carried).freeToSpend()

    // The Budget tab's sample month: 560 of bills, 300 invested and 400 set aside from a salary of
    // 2,000 leave 740 of spending money.
    private fun split(
        salary: Double = 2_000.0,
        spentByDay: List<Double> = List(14) { 0.0 } + 219.20,
        chargedLaterByDay: List<Double> = List(30 - spentByDay.size) { 0.0 },
        current: Boolean = true,
    ) = MonthSplit(
        salary = salary,
        bills = Bills(paid = 465.0, due = persistentListOf(DueBill(LocalDate.of(2026, 11, 20), "Gym", null, 95.0))),
        investments = Investments(moved = 300.0, planned = 0.0, accounts = persistentListOf("Broker")),
        setAside = 400.0,
        firstDay = LocalDate.of(2026, 11, 1),
        days = 30,
        current = current,
        spentByDay = spentByDay.toImmutableList(),
        chargedLaterByDay = chargedLaterByDay.toImmutableList(),
        whereItWent = persistentListOf(),
    )

    private fun habits(spends: List<Flow>, trackedSince: LocalDate? = null): Habits? = habits(
        spends = spends,
        elapsed = (1..9).map { LocalDate.of(2026, 11, it) },
        trackedSince = trackedSince,
        income = 1_650.0,
        outgoing = spends.sumOf { it.amount },
        plannedFixed = listOf(35.0, 120.55, 40.0, 550.0),
        previous = mapOf(Groceries to 72.90, EatingOut to 34.80, Transport to 46.20, Subscriptions to 24.98),
        edges = SizeEdgesInEuros,
    )

    private companion object {
        const val Cent = 0.01
        const val Night = 3

        val Groceries = category("Groceries", 1)
        val EatingOut = category("Eating out", 2)
        val Transport = category("Transport", 3)
        val Shopping = category("Shopping", 4)
        val Subscriptions = category("Subscriptions", 5)
        val Leisure = category("Leisure", 6)
        val Housing = category("Housing", 7)
        val Bank = Account(
            id = AccountId(UUID(1L, 1L)),
            name = NotBlankTrimmedString.unsafe("Main Bank"),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )

        // November 2026's purchases by the 9th, a Monday: November 1st is a Sunday.
        val Purchases = listOf(
            spend(1, 9, "Bar Roma", EatingOut, 3.80),
            spend(1, 18, "Lidl", Groceries, 18.50),
            spend(2, 7, "Spotify", Subscriptions, 10.99, recurring = true),
            spend(2, 8, "Bar Roma", EatingOut, 2.50),
            spend(2, 23, "Uber", Transport, 18.81),
            spend(4, 6, "Netflix", Subscriptions, 13.99, recurring = true),
            spend(4, 9, "Bar Roma", EatingOut, 3.20),
            spend(4, 12, "Bakery", Groceries, 6.36),
            spend(5, 17, "Home goods", Shopping, 130.30),
            spend(7, 11, "Lidl", Groceries, 24.60),
            spend(7, 20, "Trattoria", EatingOut, 58.40),
            spend(7, 22, "Bar Roma", EatingOut, 7.00),
            spend(8, 1, "Uber", Transport, 12.90),
            spend(8, 10, "Bakery", Groceries, 5.10),
            spend(8, 21, "Cinema", Leisure, 24.00),
            spend(9, 8, "Bar Roma", EatingOut, 2.80),
            spend(9, 19, "Lidl", Groceries, 9.60),
        )

        fun spend(day: Int, hour: Int, title: String, category: Category, amount: Double, recurring: Boolean = false) =
            Flow(
                amount = amount,
                income = false,
                day = LocalDate.of(2026, 11, day),
                made = LocalDateTime.of(2026, 11, day, hour, 0),
                title = title,
                category = category,
                account = Bank,
                recurring = recurring,
                purchase = true,
            )

        fun category(name: String, n: Long) = previewCategory(name, id = UUID(9L, n), orderNum = n.toDouble())
    }
}
