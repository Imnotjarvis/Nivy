package com.nivy.importdata.csv

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the CSV page tells of a file: samples of what's read, what's still missing, the columns to choose from. */
class CSVFieldsTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a sample is the first values that differ, a dot between them`() {
        // given
        val categories = listOf("Food", "Work", "Food", "Travel", "Home")

        // when
        val sample = samplesOf(categories, count = 3) { it }

        // then
        sample shouldBe "Food\u00A0· Work\u00A0· Travel"
    }

    @Test
    fun `values written the same are one in a sample`() {
        // given two times of a day, written as the day
        val times = listOf("Nov 5, 10:00", "Nov 5, 18:30", "Nov 6, 9:00")

        // when
        val sample = samplesOf(times, count = 2) { it.substringBefore(",") }

        // then
        sample shouldBe "Nov 5\u00A0· Nov 6"
    }

    @Test
    fun `an amount has two decimals, or as many as it needs, up to nine`() {
        amountText(2_400.0) shouldBe "2,400.00"
        amountText(4.125) shouldBe "4.125"
        amountText(0.000_034_512) shouldBe "0.000034512"
    }

    @Test
    fun `an amount is written in the format chosen, whatever the phone's language`() {
        // when: a comma on a phone in English
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then
        amountText(2_400.0) shouldBe "2.400,00"
        amountText(0.000_034_512) shouldBe "0,000034512"

        // when: a point on phones in other languages
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // then
        listOf("it-IT", "de-DE", "sv-SE", "ar-EG").forEach { language ->
            Locale.setDefault(Locale.forLanguageTag(language))
            amountText(2_400.0) shouldBe "2,400.00"
            amountText(4.125) shouldBe "4.125"
        }
    }

    @Test
    fun `the needed fields without a column are missing, in the page's order`() {
        // given
        val state = SampleFile.state(without = setOf(CSVField.Type, CSVField.Date, CSVField.Category))

        // when
        val missing = state.fields().missing()

        // then
        missing shouldBe listOf(CSVField.Date, CSVField.Type)
    }

    @Test
    fun `a needed field whose column can't be read is missing too`() {
        // given
        val fields = SampleFile.state().fields().map {
            if (it.field == CSVField.Amount) {
                it.copy(status = MappingStatus<Nothing>(emptyList(), success = false))
            } else {
                it
            }
        }

        // when
        val missing = fields.missing()

        // then
        missing shouldBe listOf(CSVField.Amount)
    }

    @Test
    fun `the columns to choose from are those with a name or a value, each with its first value`() {
        // given a column without a name, and one without anything, as a comma at each line's end makes
        val csv = listOf(
            CSVRow(listOf("Date", "Amount", "", "Note", "")),
            CSVRow(listOf("05/11/2026", "", "", "", "")),
            CSVRow(listOf("06/11/2026")),
            CSVRow(listOf("07/11/2026", "3.20", "Coffee", "", "")),
        )

        // when
        val columns = fileColumns(csv)

        // then
        columns shouldBe listOf(
            FileColumn(0, "Date", "05/11/2026"),
            FileColumn(1, "Amount", "3.20"),
            FileColumn(2, "", "Coffee"),
            FileColumn(3, "Note", null),
        )
    }

    @Test
    fun `an amount's sheet reads the first one above zero, as the whole column is read`() {
        // given a zero first, and "4.125", which alone would be 4,125: the zero's point is a decimal one
        val csv = amounts("0.00", "4.125", "12.50")

        // when
        val read = amountDraft(multiplier = 10).readAmount(csv, fields = emptyList())

        // then
        read shouldBe ReadAmount(written = "4.125", amount = 41.25)
    }

    @Test
    fun `an amount's sheet reads a zero where there's nothing else, and nothing where there's no amount`() {
        amountDraft().readAmount(amounts("-", "0.00"), fields = emptyList()) shouldBe
            ReadAmount(written = "0.00", amount = 0.0)
        amountDraft().readAmount(amounts("-", ""), fields = emptyList()) shouldBe null
        amountDraft(index = NoColumn).readAmount(amounts("12.50"), fields = emptyList()) shouldBe null
    }

    @Test
    fun `an amount's sheet reads a column that can't tell its decimal sign as the file's other amount`() {
        // given: what arrives is in the second column
        val csv = listOf(listOf("Value", "Received"), listOf("2500.00", "1.125")).map(::CSVRow)
        val received = ColumnDraft(CSVField.ToAmount, index = 1, name = "Received")
        fun amountIn(column: Int) = SampleFile.state(without = setOf(CSVField.Amount)).fields().map {
            if (it.field == CSVField.Amount) it.copy(mapping = ColumnMapping("Value", column, metadata = 1)) else it
        }

        // then
        received.readAmount(csv, amountIn(column = 0)) shouldBe ReadAmount(written = "1.125", amount = 1.125)
        received.readAmount(csv, amountIn(NoColumn)) shouldBe ReadAmount(written = "1.125", amount = 1_125.0)
    }

    @Test
    fun `a sheet waits for a column where the field needs one`() {
        amountDraft(index = NoColumn).ready shouldBe false
        amountDraft().ready shouldBe true
        ColumnDraft(CSVField.ToAmount, NoColumn, name = "").ready shouldBe true
    }

    private fun amounts(vararg written: String) = (listOf("Value") + written).map { CSVRow(listOf(it)) }

    private fun amountDraft(index: Int = 0, multiplier: Int = 1) =
        ColumnDraft(CSVField.Amount, index, name = "Value", multiplier = multiplier)
}
