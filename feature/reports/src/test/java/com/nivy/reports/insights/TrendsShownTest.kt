package com.nivy.reports.insights

import androidx.compose.ui.graphics.toArgb
import com.nivy.design.system.colors.Palette
import com.nivy.reports.trends.AccountMonths
import com.nivy.reports.trends.AccountSides
import com.nivy.reports.trends.NameAndColor
import com.nivy.reports.trends.ShiftRow
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.TrendsSample
import com.nivy.reports.trends.accountSeries
import com.nivy.reports.trends.owedSeries
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TrendsShownTest {
    private val year = TrendsSample.Detail

    // ---- The net worth

    @Test
    fun `the net worth is a year's, with where the three months ahead are heading and what it's worth adjusted`() {
        // when
        val shown = netWorthShown(year, "EUR").shouldNotBeNull()

        // then: from the end of November 2025, which the year is measured from, to November 2026, the last at
        // 14,838.84 owned less 600 owed
        shown.currency shouldBe "EUR"
        shown.range shouldBe TrendsRange.Year
        shown.from shouldBe YearMonth.of(2025, 11)
        shown.worth.size shouldBe 13
        shown.lead shouldBe 1
        shown.start shouldBe 8_600.0
        shown.since.shouldBeNull()
        shown.worth.last() shouldBe (14_238.84 plusOrMinus 0.005)
        shown.ahead.size shouldBe 3
        shown.ahead.last().likely shouldBe (15_160.0 plusOrMinus 5.0)
        shown.ahead.last().low shouldBe (14_580.0 plusOrMinus 5.0)
        shown.ahead.last().high shouldBe (15_870.0 plusOrMinus 5.0)
        // The adjusted one starts from the same month, whose prices it's at.
        val adjusted = shown.adjusted.shouldNotBeNull()
        adjusted.size shouldBe 13
        adjusted.first() shouldBe shown.worth.first()
    }

    @Test
    fun `without a forecast or consumer prices, the net worth is its months alone`() {
        netWorthShown(LentSample.ThreeMonths, "EUR") shouldBe NetWorthShown(
            currency = "EUR",
            range = TrendsRange.ThreeMonths,
            from = YearMonth.of(2026, 9),
            worth = listOf(1_850.0, 2_130.4, 2_412.75),
        )
    }

    @Test
    fun `the net worth's change is counted from the first full month, where the range starts before it`() {
        // given September to November, with September not a full month
        val months = LentSample.ThreeMonths.months.mapIndexed { index, month -> month.copy(full = index == 1) }
        val shown = netWorthShown(LentSample.ThreeMonths.copy(months = months.toImmutableList()), "EUR")

        // then
        shown?.since shouldBe YearMonth.of(2026, 10)
        shown?.start shouldBe 2_130.4
        shown?.lead shouldBe 0
        // and one full from its first month from that
        netWorthShown(LentSample.ThreeMonths, "EUR")?.start shouldBe 1_850.0
        shouldThrow<IllegalArgumentException> { shown?.copy(since = YearMonth.of(2026, 12)) }
    }

    @Test
    fun `a month alone, or months with nothing in them, have no net worth to show`() {
        netWorthShown(LentSample.Empty.copy(months = LentSample.months(November, 2_412.75)), "EUR").shouldBeNull()
        netWorthShown(LentSample.Empty.copy(months = LentSample.months(November, 0.0, 0.0, 0.0)), "EUR").shouldBeNull()
        // One month of debt is something.
        val debt = LentSample.months(November, 0.0, 0.0, -20.0)
        netWorthShown(LentSample.Empty.copy(months = debt), "EUR")?.worth shouldBe listOf(0.0, 0.0, -20.0)
    }

    // ---- By account

    @Test
    fun `the accounts keep their names, their colors and each month's balance`() {
        // when
        val shown = accountsShown(year, "EUR").shouldNotBeNull()

        // then
        shown.from shouldBe YearMonth.of(2025, 12)
        shown.sides.owned.map { it.account } shouldBe listOf(
            NameAndColor("Main Bank", Palette.Blue3.toArgb()),
            NameAndColor("Savings", Palette.Green.toArgb()),
            NameAndColor("Investments", Palette.Green3.toArgb()),
            null,
        )
        // 2,800 and 150 more a month; 1,500 and 60 more a month, 80 less every fifth; Revolut and Cash together.
        shown.sides.owned[1].values shouldBe listOf(
            2_800.0, 2_950.0, 3_100.0, 3_250.0, 3_400.0, 3_550.0, 3_700.0, 3_850.0, 4_000.0, 4_150.0, 4_300.0, 4_450.0,
        )
        shown.sides.owned[2].values shouldBe listOf(
            1_420.0, 1_560.0, 1_620.0, 1_680.0, 1_740.0, 1_720.0, 1_860.0, 1_920.0, 1_980.0, 2_040.0, 2_020.0, 2_160.0,
        )
        shown.sides.owned[3].values shouldBe
            listOf(590.0, 647.5, 705.0, 702.5, 660.0, 717.5, 715.0, 772.5, 730.0, 727.5, 785.0, 842.5)
        shown.sides.owed shouldBe listOf(
            AccountMonths(
                account = NameAndColor("Credit Card", Palette.Red.toArgb()),
                values = listOf(380.0, 490.0, 600.0, 380.0, 490.0, 600.0, 380.0, 490.0, 600.0, 380.0, 490.0, 600.0),
            ),
        )
    }

    @Test
    fun `the bank holds the most of the sample's accounts`() {
        val (name, amount) = accountsShown(year, "EUR")?.most.shouldNotBeNull()

        name shouldBe "Main Bank"
        amount shouldBe (7_386.34 plusOrMinus 0.005)
    }

    @Test
    fun `the others together never hold the most, however much they hold`() {
        val accounts = persistentListOf(
            LentSample.series("Main Bank", Palette.Blue3, 2_000.0, 3_000.0),
            LentSample.series("Savings", Palette.Green, 2_500.0, 2_000.0),
            LentSample.series("Investments", Palette.Green3, 900.0, 1_000.0),
            LentSample.others(8_000.0, 9_000.0),
        )

        accountsShown(TwoMonths.copy(accounts = accounts), "EUR")?.most shouldBe ("Main Bank" to 3_000.0)
    }

    @Test
    fun `of two accounts that hold as much, the first holds the most`() {
        val accounts = persistentListOf(
            LentSample.series("Savings", Palette.Green, 1_000.0, 5_000.0),
            LentSample.series("Main Bank", Palette.Blue3, 6_000.0, 5_000.0),
        )

        accountsShown(TwoMonths.copy(accounts = accounts), "EUR")?.most shouldBe ("Savings" to 5_000.0)
    }

    @Test
    fun `no account holds the most once each is down to nothing`() {
        // given two accounts emptied this month, and a card
        val shown = accountsShown(
            TwoMonths.copy(
                accounts = persistentListOf(
                    LentSample.series("Main Bank", Palette.Blue3, 700.0, 0.0),
                    LentSample.series("Savings", Palette.Green, 300.0, 0.0),
                ),
                owed = persistentListOf(LentSample.series("Credit Card", Palette.Red, 0.0, 120.0)),
            ),
            "EUR",
        ).shouldNotBeNull()

        // then: they're still drawn, for the month before
        shown.sides.owned.map { it.account?.name } shouldBe listOf("Main Bank", "Savings")
        shown.most.shouldBeNull()
        // Nor with nothing but debts.
        shown.copy(sides = AccountSides(owned = emptyList(), owed = shown.sides.owed)).most.shouldBeNull()
    }

    @Test
    fun `an account that both held and owed is told from one that only owed`() {
        val current = LentSample.series("Main Bank", Palette.Blue3, 700.0, 0.0)

        val sides = accountsShown(
            TwoMonths.copy(
                accounts = persistentListOf(current),
                owed = persistentListOf(
                    LentSample.series("Credit Card", Palette.Red, 50.0, 120.0),
                    current.copy(values = persistentListOf(0.0, 90.0)),
                ),
            ),
            "EUR",
        )?.sides

        sides?.owned?.map { it.ownedToo } shouldBe listOf(false)
        sides?.owed?.map { it.ownedToo } shouldBe listOf(false, true)
    }

    @Test
    fun `accounts that never held or owed anything, or a month alone, aren't shown`() {
        // given every balance at zero
        val balances = LentSample.series("Main Bank", Palette.Blue3, 0.0, 0.0)
            .let { listOf(checkNotNull(it.account) to it.values) }
        val zeros = TwoMonths.copy(
            accounts = accountSeries(balances).toImmutableList(),
            owed = owedSeries(balances).toImmutableList(),
        )

        // then
        accountsShown(zeros, "EUR").shouldBeNull()
        val oneMonth = persistentListOf(LentSample.series("Main Bank", Palette.Blue3, 700.0))
        accountsShown(LentSample.Empty.copy(accounts = oneMonth), "EUR").shouldBeNull()
    }

    // ---- Habits

    @Test
    fun `the shifts are each category's full months, with the levels it moved between`() {
        // when
        val (eatingOut, groceries, transport) = shiftsShown(year, "EUR").shouldNotBeNull().shifts

        // then: lunches out from May made a steady rise of it, about 21 more a month
        eatingOut.category shouldBe NameAndColor("Eating out", Palette.Orange.toArgb())
        eatingOut.from shouldBe YearMonth.of(2025, 12)
        eatingOut.values.size shouldBe 11
        eatingOut.at.shouldBeNull()
        eatingOut.perMonth.shouldNotBeNull() shouldBe (21.0 plusOrMinus 0.5)
        eatingOut.after shouldBe (280.0 plusOrMinus 5.0)
        // Down since May, from about 310 to about 130; and since March, from about 130 to about 73.
        groceries.category shouldBe NameAndColor("Groceries", Palette.Green2.toArgb())
        groceries.at shouldBe 5
        groceries.perMonth.shouldBeNull()
        groceries.before shouldBe (310.0 plusOrMinus 5.0)
        groceries.after shouldBe (130.0 plusOrMinus 5.0)
        transport.at shouldBe 3
        transport.before shouldBe (130.0 plusOrMinus 5.0)
        transport.after shouldBe (73.0 plusOrMinus 0.5)
    }

    @Test
    fun `a shift is a step or a drift, one of the two`() {
        val step = ShiftRow(null, YearMonth.of(2026, 1), listOf(1.0, 2.0), before = 1.0, after = 2.0, at = 1)

        shouldThrow<IllegalArgumentException> { step.copy(at = null) }
        shouldThrow<IllegalArgumentException> { step.copy(perMonth = 1.0) }
    }

    @Test
    fun `when money goes is each weekday's parts of the day`() {
        // when
        val shown = punchCardShown(year, "EUR").shouldNotBeNull()

        // then: 27.14 on a Saturday afternoon, the most
        shown.cells.map { it.size } shouldBe List(7) { 4 }
        shown.cells[5][1] shouldBe (27.14 plusOrMinus 0.005)
        shown.cells.maxOf { it.max() } shouldBe shown.cells[5][1]
    }

    @Test
    fun `the calendar is the last 26 weeks, from a Monday, with the day that cost the most`() {
        // when
        val shown = calendarShown(year, "EUR").shouldNotBeNull()

        // then
        shown.start shouldBe LocalDate.of(2026, 5, 18)
        shown.amounts.size shouldBe 182
        shown.topDay shouldBe LocalDate.of(2026, 9, 28)
        shown.topAmount shouldBe 119.0
        // September 28th is 133 days on; from November 10th on, the days are still to come.
        shown.amounts[133] shouldBe 119.0
        shown.amounts.takeLast(6) shouldBe List(6) { null }
        // As the page has it, once it's drawn, its amount hiding with any as an answer's do.
        val calendar = year.calendar.shouldNotBeNull()
        val top = calendar.top.shouldNotBeNull().copy(kind = AmountKind.Mixed)
        shown.calendar() shouldBe calendar.copy(top = top)
    }

    @Test
    fun `without shifts or spending there are no habits to show`() {
        val empty = LentSample.Empty

        shiftsShown(empty, "EUR").shouldBeNull()
        punchCardShown(empty, "EUR").shouldBeNull()
        punchCardShown(empty.copy(punchCard = List(7) { persistentListOf(0.0, 0.0) }.toImmutableList()), "EUR")
            .shouldBeNull()
        calendarShown(empty, "EUR").shouldBeNull()
        // The page draws its days blank.
        val blank = year.calendar?.copy(amounts = List(182) { 0.0 }.toImmutableList(), top = null)
        calendarShown(empty.copy(calendar = blank), "EUR").shouldBeNull()
    }

    // ---- The months ahead

    @Test
    fun `the months ahead keep their ridges, the nearest one's band and the target, not the runs`() {
        // when
        val shown = outlookShown(year, "EUR").shouldNotBeNull()

        // then: December to February, December near 14,230
        shown.from shouldBe YearMonth.of(2026, 12)
        shown.runs shouldBe 2_000
        shown.nearest.likely shouldBe (14_230.0 plusOrMinus 5.0)
        shown.nearest.low shouldBe (13_900.0 plusOrMinus 5.0)
        shown.nearest.high shouldBe (14_700.0 plusOrMinus 5.0)
        shown.target shouldBe 14_000.0
        shown.ridges.map { it.size } shouldBe List(3) { SpreadPoints }
        // The page's curves along the same line, to 4 digits: half a thousandth of a height at most.
        val spread = year.outlook.shouldNotBeNull().spread
        shown.curves().zip(spread) { kept, month ->
            kept.line shouldBe month.together.line
            kept.heights.zip(month.together.heights) { height, exact ->
                height shouldBe (exact plusOrMinus exact * 0.0005)
            }
        }
    }

    @Test
    fun `without three months ahead, or the first one's band, the outlook isn't shown`() {
        val outlook = year.outlook.shouldNotBeNull()

        outlookShown(year.copy(outlook = null), "EUR").shouldBeNull()
        outlookShown(year.copy(outlook = outlook.copy(spread = persistentListOf())), "EUR").shouldBeNull()
        val two = outlook.spread.take(2).toImmutableList()
        outlookShown(year.copy(outlook = outlook.copy(spread = two)), "EUR").shouldBeNull()
        outlookShown(year.copy(outlook = outlook.copy(months = persistentListOf<Band>())), "EUR").shouldBeNull()
    }

    private companion object {
        val November: YearMonth = YearMonth.of(2026, 11)

        // October and November, for what two accounts held at their ends.
        val TwoMonths = LentSample.Empty.copy(months = LentSample.months(YearMonth.of(2026, 10), 1_000.0, 1_000.0))
    }
}
