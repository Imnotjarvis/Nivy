package com.nivy.budgets.buckets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.budgets.range.EarlierSalary
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.component.Stat
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** What the running month's lines say of the spending money carried over, in the app's words. */
class CarryOverLinesTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    // The months are kept on one line, "in" with them: on a narrow phone the line breaks before them.
    @Test
    fun `the months are named short, one alone on its own, with their years when they're two`() {
        words { monthsSpan(YearMonth.of(2026, 6), YearMonth.of(2026, 10)) } shouldBe "Jun\u00A0-\u00A0Oct"
        words { monthsSpan(YearMonth.of(2026, 10), YearMonth.of(2026, 10)) } shouldBe "Oct"
        words { monthsSpan(YearMonth.of(2025, 11), YearMonth.of(2026, 10)) } shouldBe
            "Nov\u00A02025\u00A0-\u00A0Oct\u00A02026"
    }

    @Test
    fun `what wasn't spent is added, and with it what there is to spend in all`() {
        val lines = CarryLines(carried = 430.0, inAll = 1_070.8, first = June, last = October)

        words { carriedText(lines, "EUR") } shouldBe "430.00 EUR saved from\u00A0Jun\u00A0-\u00A0Oct"
        words { inAllLabel(lines) } shouldBe "In all"
        inAllAmount(lines, "EUR") shouldBe "1,070.80 EUR"
    }

    @Test
    fun `below zero, the lines say how far it went over`() {
        val lines = CarryLines(carried = -600.0, inAll = -79.2, first = October, last = October)

        words { carriedText(lines, "EUR") } shouldBe "600.00 EUR over in\u00A0Oct"
        words { inAllLabel(lines) } shouldBe "Over in all"
        inAllAmount(lines, "EUR") shouldBe "79.20 EUR"
    }

    // The sample November: 520.80 left of its 740.00, 150.80 ahead of an even pace.
    @Test
    fun `under all there is, this month stays in view, its whole kept on one line`() {
        words { thisMonthText(SampleSplit, "EUR") } shouldBe "520.80 of 740.00\u00A0EUR left this\u00A0month"
    }

    @Test
    fun `this month over, the line under all there is says by how much`() {
        // 820.80 more spent on the 1st: 1,040.00 of the 740.00
        val spent = SampleSplit.spentByDay.mapIndexed { day, amount -> if (day == 0) amount + 820.8 else amount }
        val over = SampleSplit.copy(spentByDay = spent.toImmutableList())

        words { thisMonthText(over, "EUR") } shouldBe "300.00 EUR over this month"
    }

    @Test
    fun `while earlier months carry over, the pace says it's this month's own`() {
        words { paceNoteText(paceNote(SampleSplit), thisMonth = true, "EUR") } shouldBe
            "150.80 EUR ahead of this\u00A0month's\u00A0pace"
        words { paceNoteText(PaceNote.Behind(12.5), thisMonth = true, "EUR") } shouldBe
            "12.50 EUR behind this\u00A0month's\u00A0pace"
        words { paceNoteText(paceNote(SampleSplit), thisMonth = false, "EUR") } shouldBe
            "150.80 EUR ahead of an even pace"
    }

    @Test
    fun `once the month is over, its note says what it didn't spend, or how far it went over`() {
        words { paceNoteText(PaceNote.NotSpent(520.8), thisMonth = false, "EUR") } shouldBe "520.80 EUR not\u00A0spent"
        words { paceNoteText(PaceNote.Over(96.0), thisMonth = false, "EUR") } shouldBe "96.00 EUR over"
    }

    @Test
    fun `what earlier months saved leaves what's left a day this month's money`() {
        val stat = stat { carriedADayStat(CarriedADay(aDay = 34.72, own = 34.72, inAll = false), "EUR") }

        stat.label shouldBe "Left a day"
        stat.value shouldBe "34.72 EUR"
        stat.note shouldBe "this month's money"
        stat.valueColor shouldBe null
    }

    @Test
    fun `what earlier months went over counts, this month's own a day under it`() {
        val stat = stat { carriedADayStat(CarriedADay(aDay = 28.05, own = 34.72, inAll = true), "EUR") }

        stat.label shouldBe "Left a day"
        stat.value shouldBe "28.05 EUR"
        stat.note shouldBe "34.72\u00A0EUR this\u00A0month"
        stat.valueColor shouldBe null
    }

    @Test
    fun `below zero, nothing is left a day, in red, with this month's own still under it`() {
        val stat = stat { carriedADayStat(CarriedADay(aDay = -5.28, own = 34.72, inAll = true), "EUR") }

        stat.label shouldBe "Left a day"
        stat.value shouldBe "Nothing"
        stat.note shouldBe "34.72\u00A0EUR this\u00A0month"
        stat.valueColor shouldNotBe null
    }

    @Test
    fun `the plan names the month and the salary it's planned from`() {
        words { plannedFromText(EarlierSalary(October, 2000.0), "EUR") } shouldBe
            "Planned from October's 2,000.00\u00A0EUR"
    }

    // The sample's December and last year's, seen on November 15th: not today's month, so not "this month".
    @Test
    fun `a month other than today's names itself under its spending money`() {
        val december = SampleSplit.copy(firstDay = LocalDate.of(2026, 12, 1), days = 31, current = false)
        val lastDecember = december.copy(firstDay = LocalDate.of(2025, 12, 1))

        words { ofTheMonthText(SampleSplit, "EUR") } shouldBe "Of 740.00 EUR this month"
        words { ofTheMonthText(december, "EUR") } shouldBe "Of 740.00 EUR in December"
        words { ofTheMonthText(lastDecember, "EUR") } shouldBe "Of 740.00 EUR in December 2025"
    }

    @Test
    fun `the picker says what's picked, with its year, while it shows another year`() {
        words { pickedText(YearMonth.of(2025, 11)) } shouldBe "Carrying over from November 2025"
        words { pickedText(YearMonth.of(2026, 6)) } shouldBe "Carrying over from June 2026"
        words { pickedText(null) } shouldBe "Carrying over is off"
    }

    // What [text] says, read in the app's resources, on the sample's November 15th.
    private fun words(text: @Composable () -> String): String {
        var said = ""
        runComposeTest(
            present = { withCompositionLocals(LocalTimeProvider provides SampleToday) { text() } },
            context = paparazzi.context,
        ) { said = this }
        return said
    }

    // The tile [tile] makes, read in the app's resources and theme.
    private fun stat(tile: @Composable () -> Stat): Stat {
        var made: Stat? = null
        runComposeTest(present = tile, context = paparazzi.context) { made = this }
        return made!!
    }

    private companion object {
        val June: YearMonth = YearMonth.of(2026, 6)
        val October: YearMonth = YearMonth.of(2026, 10)
    }
}
