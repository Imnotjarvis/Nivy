package com.nivy.importdata.csv

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/**
 * What the sheets of the CSV page's fields send: the column chosen and how it's read reach the field
 * together, with Done where there's more than the column to say, and × changes nothing.
 */
class ColumnSheetTapTest : PageTapTest() {
    private val sent = mutableListOf<CSVEvent>()

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `a field with only its column to choose takes the tap, and its sheet closes`() {
        // when
        onThePage(tap("Category"), tap("Details"))

        // then
        sent shouldBe listOf(CSVEvent.MapColumn(CSVField.Category, CSVColumn(1)))
        words shouldNotContain CategoryHelp
    }

    @Test
    fun `None lets go of the column of a field that can do without`() {
        // when
        onThePage(tap("Category"), tap("None"))

        // then
        sent shouldBe listOf(CSVEvent.MapColumn(CSVField.Category, CSVColumn(NoColumn)))
        words shouldNotContain CategoryHelp
    }

    @Test
    fun `a date's column and what comes first in it wait for Done`() {
        // when
        onThePage(tap("Date"), tap("Details"), tap("Month"))
        val beforeDone = sent.toList()
        onThePage(tap("Date"), tap("Details"), tap("Month"), tap(Done))

        // then
        beforeDone shouldBe emptyList()
        sent shouldBe listOf(
            CSVEvent.MapColumn(CSVField.Date, CSVColumn(1, dateOrder = DateMetadata.MonthFirst)),
        )
        words shouldNotContain WhichFirst
    }

    @Test
    fun `× leaves a date as it was, and its sheet opens from there again`() {
        // when
        onThePage(tap("Date"), tap("Details"), tap("Month"), closeSheet(), tap("Date"), tap(Done))

        // then
        sent shouldBe listOf(
            CSVEvent.MapColumn(CSVField.Date, CSVColumn(0, dateOrder = DateMetadata.DateFirst)),
        )
    }

    @Test
    fun `Done waits for a column where the field needs one`() {
        // when there's no column for the date yet
        onThePage(tap("Date"), tap(Done), without = CSVField.Date)

        // then
        sent shouldBe emptyList()
        words shouldContain WhichFirst
    }

    @Test
    fun `an amount says how it's read as its decimal point moves`() {
        // when
        onThePage(tap("Amount"), tap("× 10"), tap("× 10"))
        val moved = words
        onThePage(tap("Amount"), tap("÷ 10"), tap(Done))

        // then
        moved shouldContain "41.20 is read as 4,120.00"
        sent shouldBe listOf(CSVEvent.MapColumn(CSVField.Amount, CSVColumn(4, multiplier = -10)))
    }

    @Test
    fun `an amount that lets go of its column keeps how it's read, for the next one`() {
        // when
        onThePage(tap("To amount"), tap("Value"), tap("× 10"), tap("None"), tap(Done))

        // then
        sent shouldBe listOf(CSVEvent.MapColumn(CSVField.ToAmount, CSVColumn(NoColumn, multiplier = 10)))
    }

    @Test
    fun `the amounts read under a column are written again as another number format is chosen`() {
        // given: under the phone's own
        var before = emptyList<String>()

        // when
        onThePage({ before = words }, { AppNumberFormat.chosen = NumberDisplayFormat.COMMA })

        // then
        before shouldContain "41.20\u00A0· 2,400.00\u00A0· 3.20"
        words shouldContain "41,20\u00A0· 2.400,00\u00A0· 3,20"
    }

    @Test
    fun `an amount as the file writes it is read as one in the format chosen`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        onThePage(tap("Amount"), tap("× 10"), tap("× 10"))

        // then
        words shouldContain "41.20 is read as 4.120,00"
    }

    @Test
    fun `the file's own words for the types go with its column`() {
        // when
        onThePage(tap("Type"), type("Credit", field = 0), type("Debit", field = 1), tap(Done))

        // then
        sent shouldBe listOf(
            CSVEvent.MapColumn(
                CSVField.Type,
                CSVColumn(6, words = TrnTypeMetadata(income = "Credit", expense = "Debit", transfer = null)),
            ),
        )
    }

    // On a phone as tall as the whole page.
    private fun onThePage(vararg steps: () -> Unit, without: CSVField? = null) =
        tapThrough(*steps, phone = phoneAt2x(height = 2_700)) {
            NivyPreview {
                CSVPage(
                    state = SampleFile.state(without = setOfNotNull(without)),
                    launchedFromOnboarding = false,
                    onEvent = { sent += it },
                )
            }
        }

    private companion object {
        const val Done = "Done"
        const val WhichFirst = "Which comes first"
        const val CategoryHelp = "A category not in Nivy yet is added"
    }
}
