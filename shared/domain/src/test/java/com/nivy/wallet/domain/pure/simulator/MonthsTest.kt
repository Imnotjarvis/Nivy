package com.nivy.wallet.domain.pure.simulator

import com.nivy.wallet.domain.pure.simulator.SimulatorSample.FirstCar
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.Past
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.PayRepeats
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.Planned
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.PlannedPay
import com.nivy.wallet.domain.pure.simulator.SimulatorSample.YearMonths
import com.nivy.wallet.domain.pure.spending.Flow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** The months ahead as the past has them, with a simulation, and how much of each goes out. */
class MonthsTest {
    @Test
    fun `a past month counts the money in and the purchases made by choice, not planned payments or loans`() {
        // given a month's salary, a planned rent, groceries and a loan given back
        val days = (1..30).map { LocalDate.of(2026, 11, it) }
        val flows = listOf(
            flow(day = 27, amount = 1_980.0, income = true),
            flow(day = 1, amount = 600.0, recurring = true),
            flow(day = 5, amount = 80.0),
            flow(day = 10, amount = 200.0, purchase = false),
            // In the month after.
            flow(day = 3, amount = 50.0, month = 12),
        )

        // when
        val past = pastMonths(flows, listOf(YearMonth.of(2026, 11) to days)).single()

        // then
        past.income shouldBe 1_980.0
        past.everyday shouldBe 80.0
    }

    @Test
    fun `a past month counts what cards charged apart, within its everyday spending`() {
        // given groceries; and charged on a card, a jacket and a planned subscription
        val days = (1..30).map { LocalDate.of(2026, 11, it) }
        val charged = listOf(flow(day = 20, amount = 120.0), flow(day = 20, amount = 15.0, recurring = true))
        val flows = listOf(flow(day = 5, amount = 80.0)) + charged

        // when
        val past = pastMonths(flows, listOf(YearMonth.of(2026, 11) to days), charged).single()

        // then
        past.everyday shouldBe 200.0
        past.card shouldBe 120.0
    }

    @Test
    fun `what's known of a month is what it moves the balance by, and what that is`() {
        // given December's: a card's charges, a jacket and a bill; groceries; and money in, some of it a rent's
        val december = YearMonth.of(2026, 12)
        val days = (1..31).map { LocalDate.of(2026, 12, it) }
        val charged = listOf(
            flow(day = 20, amount = 900.0, month = 12),
            flow(day = 20, amount = 250.0, recurring = true, month = 12),
        )
        val rent = flow(day = 5, amount = 30.0, income = true, month = 12)
        val flows = charged + flow(day = 3, amount = 100.0, month = 12) +
            flow(day = 28, amount = 20.0, income = true, month = 12) + rent

        // when
        val known = knownMonths(mapOf(december to -1_200.0), flows, listOf(december to days), charged, listOf(rent))

        // then
        known shouldBe mapOf(
            december to KnownMonth(cash = -1_200.0, income = 50.0, everyday = 1_000.0, card = 900.0, repeating = 30.0),
        )
    }

    @Test
    fun `what's known of a month ahead counts once, as what it is`() {
        // given the median month's 720 of everyday spending, 300 of it on cards; and known for December, 1,200
        // charged on the card, 100 bought otherwise, 300 back and a bill of 250 paid by card
        val past = Past.map { it.copy(card = 300.0) }
        val known = mapOf(
            YearMonth.of(2026, 12) to
                KnownMonth(cash = -1_200.0 - 100.0 + 300.0 - 250.0, income = 300.0, everyday = 1_300.0, card = 1_200.0),
        )

        // when
        val months = usualMonths(past, YearMonths, Planned, known = known).shouldNotBeNull()

        // then: the card's 1,200 and the 420 usually spent otherwise; the usual pay; the bill as planned
        months.first().everyday shouldBe 1_620.0
        months.first().card shouldBe 1_200.0
        months.first().moneyIn shouldBe 1_980.0
        months.first().planned shouldBe 760.0 + 250.0
        // and the months after as usual
        months.drop(1) shouldBe usualMonths(past, YearMonths, Planned).shouldNotBeNull().drop(1)
        // with the pay planned, the money back comes on top of it
        usualMonths(past, YearMonths, PlannedPay, repeating = PayRepeats, known = known).shouldNotBeNull()
            .first().moneyIn shouldBe 3_960.0 + 300.0
    }

    @Test
    fun `a month ahead's totals are what's known of it and the usual beyond it`() {
        // given December with 1,200 charged on the card and a bill of 250 paid by card; January with 3,000 of pay
        // entered ahead and 500 moved into the wallet
        val known = mapOf(
            YearMonth.of(2026, 12) to KnownMonth(cash = -1_450.0, income = 0.0, everyday = 1_200.0, card = 1_200.0),
            YearMonth.of(2027, 1) to KnownMonth(cash = 3_500.0, income = 3_000.0, everyday = 0.0, card = 0.0),
        )

        // when
        val months = usualMonths(Past, YearMonths, Planned, known = known).shouldNotBeNull()

        // then: December spends 1,450 known, and the usual 760 planned and 720 everyday
        val (december, january) = months
        listOf(december.knownSpending, december.usualPlanned, december.usualEveryday) shouldBe
            listOf(1_450.0, 760.0, 720.0)
        december.known shouldBe known.getValue(YearMonth.of(2026, 12))
        // January gets the 3,500 known, nothing usual on top of it
        listOf(january.knownMoneyIn, january.usualIncome, january.usualPlannedIncome) shouldBe listOf(3_500.0, 0.0, 0.0)
        // and each month's parts add up to its totals
        months.forEach {
            it.usualPlanned + it.usualEveryday + it.knownSpending shouldBe it.spending
            it.usualIncome + it.usualPlannedIncome + it.knownMoneyIn shouldBe it.moneyIn
        }
    }

    @Test
    fun `with nothing known, a month's usual parts are its totals`() {
        // when
        val months = usualMonths(Past, YearMonths, PlannedPay, repeating = PayRepeats).shouldNotBeNull()

        // then
        months.forEach {
            listOf(it.usualPlanned, it.usualEveryday, it.usualIncome, it.usualPlannedIncome) shouldBe
                listOf(it.planned, it.everyday, it.income, it.plannedIncome)
            listOf(it.knownSpending, it.knownMoneyIn) shouldBe listOf(0.0, 0.0)
            it.known shouldBe KnownMonth.None
        }
    }

    @Test
    fun `with an income repeating among the planned payments, only what's planned comes in`() {
        // given the pay planned, a thirteenth in December, the past's pay having been entered by hand
        val usual = usualMonths(Past, YearMonths, PlannedPay, repeating = PayRepeats).shouldNotBeNull()

        // then: the planned pay once, not again as the past's
        usual.first().month shouldBe YearMonth.of(2026, 12)
        usual.first().moneyIn shouldBe 3_960.0
        usual.single { it.month == YearMonth.of(2027, 4) }.moneyIn shouldBe 1_980.0
        usual.first().spending shouldBe 760.0 + 720.0
    }

    @Test
    fun `a small income that repeats comes in beside the usual pay, and so does one a year`() {
        // given a side job of 200 a month, and interest of 30 in June
        val sideJob = moneyIn(planned = { 200.0 }, repeating = listOf(RepeatingIncome(December, aMonth = 200.0)))
        val interest = moneyIn(
            planned = { if (it.monthValue == 6) 30.0 else 0.0 },
            repeating = listOf(RepeatingIncome(YearMonth.of(2027, 6), aMonth = 0.0)),
        )

        // then
        sideJob shouldBe List(12) { 1_980.0 + 200.0 }
        interest shouldBe YearMonths.map { if (it.monthValue == 6) 1_980.0 + 30.0 else 1_980.0 }
    }

    @Test
    fun `incomes planned that together bring three quarters of the usual pay or more take its place`() {
        fun moneyIn(vararg aMonth: Double) =
            moneyIn(planned = { aMonth.sum() }, repeating = aMonth.map { RepeatingIncome(December, it) }).distinct()

        // Two salaries that together are the pay, a raise, and one that's three quarters of it.
        moneyIn(1_200.0, 780.0) shouldBe listOf(1_980.0)
        moneyIn(2_300.0) shouldBe listOf(2_300.0)
        moneyIn(1_485.0) shouldBe listOf(1_485.0)
        // Under that, as a rent received, both count.
        moneyIn(1_484.0) shouldBe listOf(1_980.0 + 1_484.0)
        moneyIn(600.0) shouldBe listOf(1_980.0 + 600.0)
    }

    @Test
    fun `a pay planned to start later leaves the usual pay until then, and none comes back once it ends`() {
        // given 2,100 planned from March to June
        val planned = YearMonth.of(2027, 3)..YearMonth.of(2027, 6)

        // when
        val moneyIn = moneyIn(
            planned = { if (it in planned) 2_100.0 else 0.0 },
            repeating = listOf(RepeatingIncome(planned.start, aMonth = 2_100.0)),
        )

        // then
        moneyIn shouldBe List(3) { 1_980.0 } + List(4) { 2_100.0 } + List(5) { 0.0 }
    }

    @Test
    fun `of two salaries that together are the pay, each takes its own part's place from the month it starts in`() {
        // given 1,200 planned from December, and the other 780 from January
        val january = December.plusMonths(1)
        val first = RepeatingIncome(December, aMonth = 1_200.0)
        val planned = { month: YearMonth -> if (month == December) 1_200.0 else 1_980.0 }

        // then
        moneyIn(planned, listOf(first, RepeatingIncome(january, aMonth = 780.0))) shouldBe List(12) { 1_980.0 }
        // the first one planned all along too
        val past = Past.map { PastMonth(it.month, it.income, it.everyday, repeating = 1_200.0) }
        moneyIn(planned, listOf(first, RepeatingIncome(january, aMonth = 780.0)), past) shouldBe List(12) { 1_980.0 }
        // but what starts beside a pay planned for later comes on top until then
        moneyIn(
            planned = { if (it == December) 600.0 else 2_580.0 },
            repeating = listOf(RepeatingIncome(December, aMonth = 600.0), RepeatingIncome(january, aMonth = 1_980.0)),
        ) shouldBe List(12) { 2_580.0 }
    }

    @Test
    fun `what a planned income brought in the past already isn't in the usual pay beside it`() {
        // given a rent of 600 received every month, planned all along, over the pay entered by hand
        val past = Past.map { PastMonth(it.month, it.income + 600.0, it.everyday, repeating = 600.0) }
        val rent = listOf(RepeatingIncome(December, aMonth = 600.0))

        // then: once each month, and once in December too, received ahead of its day
        moneyIn(planned = { 600.0 }, repeating = rent, past = past) shouldBe List(12) { 1_980.0 + 600.0 }
        val received = KnownMonth(cash = 600.0, income = 600.0, everyday = 0.0, card = 0.0, repeating = 600.0)
        moneyIn(
            planned = { if (it == December) 0.0 else 600.0 },
            repeating = rent,
            past = past,
            known = mapOf(December to received),
        ) shouldBe List(12) { 1_980.0 + 600.0 }
    }

    @Test
    fun `an income entered by hand beside a pay planned all along comes in, whatever its size`() {
        // given 2,000 its plan paid each month, and less by hand
        val pay = listOf(RepeatingIncome(December, aMonth = 2_000.0))

        // then
        for (byHand in listOf(300.0, 500.0, 660.0, 670.0, 1_000.0)) {
            val past = Past.map { PastMonth(it.month, 2_000.0 + byHand, it.everyday, repeating = 2_000.0) }
            moneyIn(planned = { 2_000.0 }, repeating = pay, past = past) shouldBe List(12) { 2_000.0 + byHand }
        }
    }

    @Test
    fun `planning one of two incomes entered by hand counts it once, and planning the other later too`() {
        // given 2,000 and 800, 1,200 and 780, or two of about the same size
        moneyIn(byHand(2_000.0, 800.0), plan(2_000.0)) shouldBe List(12) { 2_800.0 }
        moneyIn(byHand(2_000.0, 800.0), plan(800.0)) shouldBe List(12) { 2_800.0 }
        moneyIn(byHand(1_200.0, 780.0), plan(1_200.0)) shouldBe List(12) { 1_980.0 }
        moneyIn(byHand(1_200.0, 780.0), plan(1_200.0), plan(780.0, from = March)) shouldBe List(12) { 1_980.0 }
        moneyIn(byHand(2_000.0, 1_700.0), plan(1_700.0)) shouldBe List(12) { 3_700.0 }
        moneyIn(byHand(2_000.0, 1_700.0), plan(2_000.0)) shouldBe List(12) { 3_700.0 }
    }

    @Test
    fun `a pay entered as one amount and planned as two, or the other way round, counts once`() {
        // given 500 beside a pay of 2,000, planned as 1,200 and 800, together or from March on
        moneyIn(byHand(2_000.0, 500.0), plan(1_200.0), plan(800.0)) shouldBe List(12) { 2_500.0 }
        moneyIn(byHand(2_000.0, 500.0), plan(1_200.0), plan(800.0, from = March)) shouldBe List(12) { 2_500.0 }
        // 1,500 and 500 a month, planned as 2,000, and 300 beside them planned too
        moneyIn(byHand(1_500.0, 500.0), plan(2_000.0)) shouldBe List(12) { 2_000.0 }
        moneyIn(byHand(1_500.0, 500.0, 300.0), plan(2_000.0), plan(300.0)) shouldBe List(12) { 2_300.0 }
        // four times 500 a month, planned as 2,000; and as four times, 300 beside them
        moneyIn(byHand(500.0, 500.0, 500.0, 500.0), plan(2_000.0)) shouldBe List(12) { 2_000.0 }
        moneyIn(byHand(500.0, 500.0, 500.0, 500.0, 300.0), plan(2_000.0, times = 4.0)) shouldBe List(12) { 2_300.0 }
    }

    @Test
    fun `a plan that brings more than the pay entered by hand is that pay, unless it brings twice as much`() {
        // given a raise, 500 beside it, and a better job, from March on too
        moneyIn(byHand(2_000.0, 500.0), plan(2_300.0)) shouldBe List(12) { 2_800.0 }
        moneyIn(byHand(1_500.0), plan(2_500.0)) shouldBe List(12) { 2_500.0 }
        moneyIn(byHand(1_500.0), plan(2_500.0, from = March)) shouldBe List(3) { 1_500.0 } + List(9) { 2_500.0 }
        // and a first salary, beside less than half of it
        for (byHand in listOf(300.0, 500.0, 660.0, 670.0, 1_000.0)) {
            moneyIn(byHand(byHand), plan(2_000.0)) shouldBe List(12) { 2_000.0 + byHand }
        }
    }

    @Test
    fun `a new side job or rent adds to all the incomes entered by hand`() {
        moneyIn(byHand(2_000.0, 500.0), plan(200.0)) shouldBe List(12) { 2_700.0 }
        moneyIn(byHand(2_000.0, 500.0), plan(1_000.0)) shouldBe List(12) { 3_500.0 }
        moneyIn(byHand(2_000.0, 500.0), plan(2_000.0), plan(1_000.0, from = March)) shouldBe
            List(3) { 2_500.0 } + List(9) { 3_500.0 }
    }

    @Test
    fun `a pay that changes each month, or skips one, is the one planned`() {
        // given 1,000 and 3,000 in turns, with nothing beside them or 500
        val turns = { month: Int -> if (month % 2 == 0) 1_000.0 else 3_000.0 }
        moneyIn(byHand { listOf(turns(it)) }, plan(2_000.0)) shouldBe List(12) { 2_000.0 }
        moneyIn(byHand { listOf(turns(it), 500.0) }, plan(2_000.0)) shouldBe List(12) { 2_500.0 }
        // and April's pay come in May, with May's
        val late = byHand { month -> List(mapOf(4 to 0, 5 to 2)[month] ?: 1) { 2_000.0 } + 500.0 }
        moneyIn(late, plan(2_000.0)) shouldBe List(12) { 2_500.0 }
    }

    @Test
    fun `what a plan brought before it ended leaves neither a hole nor a double`() {
        // given 500 by hand, and 2,000 a plan brought until it ended; then planned at 2,300, or a pay of 1,200
        fun ended(month: PastMonth) = month.copy(incomes = month.incomes + PastIncome(2_000.0, ended = true))
        val before = byHand(500.0).map(::ended)
        moneyIn(before, plan(2_300.0)) shouldBe List(12) { 2_800.0 }
        moneyIn(before, plan(1_200.0)) shouldBe List(12) { 1_700.0 }
        // 2,000 by hand is another pay than the one planned anew
        moneyIn(byHand(2_000.0).map(::ended), plan(2_000.0)) shouldBe List(12) { 4_000.0 }
        // and since June entered by hand, or no more, beside a side job
        val again = byHand { if (it < 6) emptyList() else listOf(2_000.0) }
            .mapIndexed { index, month -> if (index < 6) ended(month) else month }
        moneyIn(again, plan(200.0)) shouldBe List(12) { 2_200.0 }
        val gone = byHand(500.0).mapIndexed { index, month -> if (index < 6) ended(month) else month }
        moneyIn(gone, plan(200.0)) shouldBe List(12) { 700.0 }
    }

    @Test
    fun `a one-off month of the past doesn't come back, each month ahead spending the median month`() {
        // when
        val usual = usualMonths(Past, YearMonths, Planned).shouldNotBeNull()

        // then: last August's holidays and December's gifts don't come again
        usual.single { it.month == YearMonth.of(2027, 8) }.spending shouldBe 760.0 + 720.0
        usual.single { it.month == YearMonth.of(2026, 12) }.spending shouldBe 760.0 + 720.0
    }

    @Test
    fun `without a repeating income planned, money in is the median month's, a one-off not again`() {
        // when
        val december = usualMonths(Past, YearMonths, Planned).shouldNotBeNull().first()

        // then: last December's double pay doesn't come again
        december.moneyIn shouldBe 1_980.0
    }

    @Test
    fun `a month ahead is the past's median month, whichever months the past has`() {
        // given only September to November
        val autumn = Past.takeLast(3)

        // when
        val december = usualMonths(autumn, listOf(YearMonth.of(2026, 12)), Planned)
            .shouldNotBeNull().single()

        // then
        december.income shouldBe 1_980.0
        december.everyday shouldBe 720.0
    }

    @Test
    fun `with fewer than three months of the past, there's nothing to go by`() {
        usualMonths(Past.takeLast(2), YearMonths, Planned).shouldBeNull()
    }

    @Test
    fun `the rest of the month counts what hasn't come in or gone out yet`() {
        // given November as the past has it, its rent still due
        val november = UsualMonth(YearMonth.of(2026, 11), 1_980.0, 0.0, planned = 600.0, everyday = 720.0)

        // then: before payday, the pay is to come; after it, nothing more; spent past the usual, nothing more
        restOfMonth(november, incomeSoFar = 0.0, everydaySoFar = 300.0) shouldBe
            (1_980.0 - 420.0 - 600.0 plusOrMinus Cent)
        restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 300.0) shouldBe (-420.0 - 600.0 plusOrMinus Cent)
        restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 900.0) shouldBe (-600.0 plusOrMinus Cent)
    }

    @Test
    fun `the rest of the month counts what cards charge against what cards usually charge`() {
        // given November as the past has it, 300 of its everyday spending on cards; its pay come, 100 spent otherwise
        val november =
            UsualMonth(YearMonth.of(2026, 11), 1_980.0, 0.0, planned = 600.0, everyday = 720.0, card = 300.0)
        fun rest(known: KnownMonth) = restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 100.0, known = known)
        fun charged(amount: Double) = KnownMonth(cash = -amount, income = 0.0, everyday = amount, card = amount)

        // then: 300 to come on the card and 320 otherwise; with 200 known on the card, 100 more of it; with
        // 600, none, the other 320 still to come
        rest(KnownMonth.None) shouldBe (-300.0 - 320.0 - 600.0 plusOrMinus Cent)
        rest(charged(200.0)) shouldBe (-100.0 - 320.0 - 600.0 plusOrMinus Cent)
        rest(charged(600.0)) shouldBe (-320.0 - 600.0 plusOrMinus Cent)
        // charged so far, the card's usual is spent; and money in known ahead counts as come
        restOfMonth(november, incomeSoFar = 1_980.0, everydaySoFar = 400.0, cardSoFar = 300.0) shouldBe
            (-320.0 - 600.0 plusOrMinus Cent)
        restOfMonth(
            november,
            incomeSoFar = 0.0,
            everydaySoFar = 100.0,
            known = KnownMonth(cash = 1_980.0, income = 1_980.0, everyday = 0.0, card = 0.0),
        ) shouldBe (-300.0 - 320.0 - 600.0 plusOrMinus Cent)
    }

    @Test
    fun `the rest of the month spends no less than past months still spent from the same day on`() {
        // given months of 30 days, 10 spent every day by other means
        val rests = pastRests(everyDay(10.0), ThirtyDays)
        val usual = UsualMonth(YearMonth.of(2026, 11), 0.0, 0.0, planned = 0.0, everyday = 300.0)
        fun rest(day: Int, spent: Double) =
            restOfMonth(usual, incomeSoFar = 0.0, everydaySoFar = spent, rests = restsAfter(rests, day))

        // then: the 2nd day, 310 spent, the 28 days left still spend 280, where the usual month has nothing left
        rest(day = 1, spent = 310.0) shouldBe (-280.0 plusOrMinus Cent)
        restOfMonth(usual, 0.0, everydaySoFar = 310.0) shouldBe (0.0 plusOrMinus Cent)
        // the 15th day, nothing spent: the usual 300, more than the 150 past months still spent
        rest(day = 14, spent = 0.0) shouldBe (-300.0 plusOrMinus Cent)
        // the last day: what's left of the usual month
        rest(day = 29, spent = 250.0) shouldBe (-50.0 plusOrMinus Cent)
    }

    @Test
    fun `a lumpy month still spends its lump after an expensive start`() {
        // given 5 spent every day and 200 on the 20th of each month; the 10th day, 400 spent
        val flows = everyDay(5.0) + onThe20th(200.0)
        val usual = UsualMonth(YearMonth.of(2026, 11), 0.0, 0.0, planned = 0.0, everyday = 350.0)

        // then: 5 for each of the 20 days left and the 200, where the usual month has nothing left
        restOfMonth(usual, 0.0, everydaySoFar = 400.0, rests = restsAfter(pastRests(flows, ThirtyDays), 9)) shouldBe
            (-300.0 plusOrMinus Cent)
        restOfMonth(usual, 0.0, everydaySoFar = 400.0) shouldBe (0.0 plusOrMinus Cent)
    }

    @Test
    fun `a shorter past month spends nothing after its last day`() {
        // given February's 28 days, 10 spent every day
        val february = YearMonth.of(2026, 2).let { month -> month to (1..28).map(month::atDay) }
        val rests = pastRests(everyDay(10.0, listOf(february)), listOf(february))

        // then: after its 27th day, its last day's 10; after its last day, and after a day it hasn't, nothing
        restsAfter(rests, 26) shouldBe EverydayRest(other = 10.0, card = 0.0)
        restsAfter(rests, 27) shouldBe EverydayRest.None
        restsAfter(rests, 29) shouldBe EverydayRest.None
    }

    @Test
    fun `what cards charge comes against what past months still charged after the same day`() {
        // given 300 charged on a card on the 20th of each month, and nothing else
        val charged = onThe20th(300.0)
        val rests = pastRests(charged, ThirtyDays, charged)
        val usual = UsualMonth(YearMonth.of(2026, 11), 0.0, 0.0, planned = 0.0, everyday = 300.0, card = 300.0)
        val known = KnownMonth(cash = -300.0, income = 0.0, everyday = 300.0, card = 300.0)

        // then: the 10th, the 300 to come on the card; with it known, nothing more; the 25th, charged already, nothing
        restsAfter(rests, 9) shouldBe EverydayRest(other = 0.0, card = 300.0)
        restOfMonth(usual, 0.0, everydaySoFar = 0.0, rests = restsAfter(rests, 9)) shouldBe (-300.0 plusOrMinus Cent)
        restOfMonth(usual, 0.0, everydaySoFar = 0.0, known = known, rests = restsAfter(rests, 9)) shouldBe
            (0.0 plusOrMinus Cent)
        restOfMonth(usual, 0.0, everydaySoFar = 300.0, cardSoFar = 300.0, rests = restsAfter(rests, 24)) shouldBe
            (0.0 plusOrMinus Cent)
    }

    @Test
    fun `a fifth left is low pressure, less is moderate, more out than in is high`() {
        pressureOf(0.5) shouldBe Pressure.Low
        pressureOf(0.8) shouldBe Pressure.Low
        pressureOf(0.81) shouldBe Pressure.Moderate
        pressureOf(1.0) shouldBe Pressure.Moderate
        pressureOf(1.01) shouldBe Pressure.High
    }

    @Test
    fun `the first car's months are low before it, high in March, and moderate after`() {
        // when
        val months = simulate(usualMonths(Past, YearMonths, Planned).shouldNotBeNull(), FirstCar)

        // then
        months shouldHaveSize 12
        val byMonth = months.associateBy { it.month.monthValue }
        byMonth.getValue(12).pressure shouldBe Pressure.Low
        byMonth.getValue(3).spent shouldBe (5_756.0 plusOrMinus Cent)
        byMonth.getValue(3).pressure shouldBe Pressure.High
        byMonth.getValue(4).share shouldBe (1_758.47 / 1_980.0 plusOrMinus 1e-9)
        byMonth.getValue(4).shareBefore shouldBe (1_480.0 / 1_980.0 plusOrMinus 1e-9)
        byMonth.getValue(4).pressure shouldBe Pressure.Moderate
        byMonth.getValue(4).change shouldBe (221.53 plusOrMinus Cent)
        byMonth.getValue(4).changeBefore shouldBe (500.0 plusOrMinus Cent)
        // August's holidays don't come again
        byMonth.getValue(8).pressure shouldBe Pressure.Moderate
    }

    @Test
    fun `money in from a simulation lowers the month's share`() {
        // given the old car sold in March for 2,500
        val months = simulate(
            usualMonths(Past, YearMonths, Planned).shouldNotBeNull(),
            FirstCar + WhatIf.Once(amount = 2_500.0, month = YearMonth.of(2027, 3), income = true),
        )

        // then
        val march = months.single { it.month.monthValue == 3 }
        march.received shouldBe 2_500.0
        march.share shouldBe ((1_480.0 + 5_756.0) / (1_980.0 + 2_500.0) plusOrMinus 1e-9)
    }

    @Test
    fun `nothing coming in is all of it going out, and a month with nothing at all is low`() {
        // given
        val empty = UsualMonth(YearMonth.of(2027, 1), 0.0, 0.0, planned = 0.0, everyday = 0.0)

        // then
        SimulatedMonth(empty, spent = 10.0, received = 0.0).pressure shouldBe Pressure.High
        SimulatedMonth(empty, spent = 0.0, received = 0.0).pressure shouldBe Pressure.Low
    }

    @Test
    fun `most months are the middle one, the earliest of its kind`() {
        // when
        val usual = usualMonths(Past, YearMonths, Planned).shouldNotBeNull()
        val most = mostMonths(simulate(usual, FirstCar)).shouldNotBeNull()

        // then April, the first with the car's payment, and 75% before
        most.month.month shouldBe YearMonth.of(2027, 4)
        most.shareBefore shouldBe (1_480.0 / 1_980.0 plusOrMinus 1e-9)
        mostMonths(emptyList()).shouldBeNull()
    }

    // Each month's money in, with what's [planned] in it and those of it that go on [repeating].
    private fun moneyIn(
        planned: (YearMonth) -> Double,
        repeating: List<RepeatingIncome>,
        past: List<PastMonth> = Past,
        known: Map<YearMonth, KnownMonth> = emptyMap(),
    ): List<Double> = usualMonths(
        past = past,
        ahead = YearMonths,
        planned = YearMonths.associateWith { PlannedMonth(income = planned(it), expenses = 0.0) },
        repeating = repeating,
        known = known,
    ).shouldNotBeNull().map { it.moneyIn }

    // Each month's money in, with the [plans] beside a [past].
    private fun moneyIn(past: List<PastMonth>, vararg plans: RepeatingIncome): List<Double> = moneyIn(
        planned = { month -> plans.filter { it.from <= month }.sumOf { it.aMonth } },
        repeating = plans.toList(),
        past = past,
    )

    private fun plan(aMonth: Double, from: YearMonth = December, times: Double = 1.0) =
        RepeatingIncome(from, aMonth, times)

    // The past year with the incomes entered by hand [of] each month, December 0 to November 11.
    private fun byHand(of: (month: Int) -> List<Double>): List<PastMonth> = Past.mapIndexed { index, month ->
        month.copy(income = of(index).sum(), incomes = of(index).map { PastIncome(it) })
    }

    private fun byHand(vararg amounts: Double): List<PastMonth> = byHand { amounts.toList() }

    private companion object {
        const val Cent = 0.005
        val December: YearMonth = YearMonth.of(2026, 12)
        val March: YearMonth = YearMonth.of(2027, 3)

        // April, June and September 2026: months of 30 days, with their days.
        val ThirtyDays = listOf(4, 6, 9).map { YearMonth.of(2026, it) }
            .map { month -> month to (1..30).map(month::atDay) }

        // [amount] spent by other means on each day of the [months].
        fun everyDay(amount: Double, months: List<Pair<YearMonth, List<LocalDate>>> = ThirtyDays) = months
            .flatMap { (_, days) -> days }
            .map { flow(day = it.dayOfMonth, amount = amount, month = it.monthValue) }

        // [amount] spent on the 20th of each of [ThirtyDays].
        fun onThe20th(amount: Double) =
            ThirtyDays.map { (month, _) -> flow(day = 20, amount = amount, month = month.monthValue) }

        fun flow(
            day: Int,
            amount: Double,
            income: Boolean = false,
            recurring: Boolean = false,
            purchase: Boolean = !income,
            month: Int = 11,
        ) = Flow(
            amount = amount,
            income = income,
            day = LocalDate.of(2026, month, day),
            made = LocalDate.of(2026, month, day).atTime(12, 0),
            title = null,
            category = null,
            account = null,
            recurring = recurring,
            purchase = purchase,
        )
    }
}
