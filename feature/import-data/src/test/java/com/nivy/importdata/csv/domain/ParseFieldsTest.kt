package com.nivy.importdata.csv.domain

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.TransactionType
import com.nivy.importdata.csv.CSVColumn
import com.nivy.importdata.csv.CSVField
import com.nivy.importdata.csv.CSVRow
import com.nivy.importdata.csv.DateMetadata
import com.nivy.importdata.csv.NoColumn
import com.nivy.importdata.csv.TrnTypeMetadata
import com.nivy.importdata.csv.Unmapped
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

class ParseFieldsTest {
    private fun amount(value: String) = parseAmount(value, metadata = 1)

    // From /10,000 to *10,000, through 1 for an amount left as it is.
    private val multipliers = listOf(-10_000, -1_000, -100, -10, 1, 10, 100, 1_000, 10_000)

    @Test
    fun `the amount's multiplier steps by tens, through none`() {
        multipliers.zipWithNext().forEach { (lower, higher) ->
            multipliedByTen(lower) shouldBe higher
            dividedByTen(higher) shouldBe lower
        }
    }

    @Test
    fun `the multiplier stops where amounts stop being scaled`() {
        multipliedByTen(10_000) shouldBe 10_000
        dividedByTen(-10_000) shouldBe -10_000
    }

    @Test
    fun `every multiplier the steps reach scales the amount`() {
        multipliers.map { parseAmount("2", metadata = it) } shouldBe
            listOf(0.0002, 0.002, 0.02, 0.2, 2.0, 20.0, 200.0, 2_000.0, 20_000.0)
    }

    @Test
    fun `decimal commas and the usual grouping separators`() {
        amount("12,50") shouldBe 12.5
        amount("1 234,56") shouldBe 1234.56
        amount("1.234,56") shouldBe 1234.56
        amount("1,234.56") shouldBe 1234.56
        amount("1'234.56") shouldBe 1234.56
        amount("-45.10") shouldBe 45.1
        amount("1234") shouldBe 1234.0
    }

    @Test
    fun `a lone separator before three digits groups thousands, except after a zero`() {
        amount("1,234") shouldBe 1234.0
        amount("1.234.567") shouldBe 1234567.0
        amount("0,125") shouldBe 0.125
    }

    @Test
    fun `a column's amounts that can only be decimal tell how its others read`() {
        decimalSeparatorOf(listOf("-12.0", "-4.125")) shouldBe '.'
        decimalSeparatorOf(listOf("1.234", "12,50")) shouldBe ','
        decimalSeparatorOf(listOf("1,234.56", "0,125")) shouldBe null // they disagree
        decimalSeparatorOf(listOf("1,234", "5", "")) shouldBe null // none tells

        parseAmount("-4.125", metadata = 1, decimalSeparator = '.') shouldBe 4.125
        parseAmount("4,125", metadata = 1, decimalSeparator = '.') shouldBe 4125.0
        parseAmount("1.234.567", metadata = 1, decimalSeparator = '.') shouldBe 1234567.0
        parseAmount("12,5", metadata = 1, decimalSeparator = '.') shouldBe 12.5
    }

    @Test
    fun `where a column's amounts can't tell, all of the file's do, unless they disagree`() {
        fun separatorOf(column: Int, other: Int, vararg rows: List<String>) = decimalSeparatorsIn(
            csv = (listOf(listOf("Amount", "Transfer Amount", "Receive Amount")) + rows).map(::CSVRow),
            columns = Unmapped + mapOf(CSVField.ToAmount to CSVColumn(column), CSVField.Amount to CSVColumn(other)),
        )[CSVField.ToAmount]
        val (amount, sent, received) = listOf(0, 1, 2)

        // the other column, or what a transfer sent in a file of Nivy's own
        separatorOf(received, amount, listOf("12.50", "", ""), listOf("5,000", "", "1.125")) shouldBe '.'
        separatorOf(received, amount, listOf("0", "50.00", "1.125")) shouldBe '.'
        separatorOf(received, NoColumn, listOf("12.50", "", "1.125")) shouldBe null
        separatorOf(sent, amount, listOf("0,5", "1.125", "")) shouldBe ','
        // a column's own amounts first; and nothing where they disagree, or none tells
        separatorOf(received, amount, listOf("12.50", "", "1,5")) shouldBe ','
        separatorOf(received, amount, listOf("12.50", "", "1,5"), listOf("", "", "2.5")) shouldBe null
        separatorOf(received, amount, listOf("5,000", "", "1.125")) shouldBe null
    }

    @Test
    fun `a file's amounts read the same whatever number format is chosen, and whatever the phone's language`() {
        val language = Locale.getDefault()
        try {
            listOf("en-US", "it-IT", "de-DE", "sv-SE", "ar-EG").forEach { phone ->
                Locale.setDefault(Locale.forLanguageTag(phone))
                NumberDisplayFormat.entries.forEach { format ->
                    AppNumberFormat.chosen = format
                    withClue("$format on a phone in $phone") {
                        listOf("1,234.56", "1.234,56", "1 234,56", "1234.56", "-1234,56").map(::amount) shouldBe
                            List(5) { 1234.56 }
                        listOf("1,234", "1.234").map(::amount) shouldBe listOf(1234.0, 1234.0)
                        decimalSeparatorOf(listOf("-12.0", "-4.125")) shouldBe '.'
                        decimalSeparatorOf(listOf("1.234", "12,50")) shouldBe ','
                        parseAmount("4.125", metadata = 1, decimalSeparator = '.') shouldBe 4.125
                    }
                }
            }
        } finally {
            AppNumberFormat.chosen = NumberDisplayFormat.Default
            Locale.setDefault(language)
        }
    }

    @Test
    fun `an amount's sign tells its type, with its currency beside it or without`() {
        listOf(
            "-12.50", "-12,50 €", "-$12.50", "$-12.50", "- 1.234,56 €", "-12.50 EUR", "EUR -12.50", "-EUR 12.50",
            "-12,50 kr", "-12,50 kr.", "-Rs. 500", "-12,50 TL", "-R$ 12,50", "-US$12.50", "-0.5 BTC",
        ).forEach { typeOf(it, TransactionType.EXPENSE) }
        listOf(
            "12.50", "+12.50", "12,50 €", "1 234,56", "1'234.56", "12.50 EUR", "EUR 12.50", "+12,50 zł", "R$ 12,50",
            "1500 F", "12,50 kr.", "12,-", "12.\u2013", "12,-- €",
        ).forEach { typeOf(it, TransactionType.INCOME) }
    }

    @Test
    fun `a typographic minus, one after the amount and brackets make an expense`() {
        listOf(
            "\u221212,50", "\u2212 12,50 €", "\u201312.50", "12.50-", "1.234,56- EUR", "12.50 EUR-", "(12.50)",
            "($12.50)", "$(1,234.50)", "(12.50 EUR)", "EUR (12.50)", "(-12.50)",
        ).forEach { typeOf(it, TransactionType.EXPENSE) }
    }

    @Test
    fun `what isn't an amount alone, or is zero, has no sign to tell its type`() {
        listOf(
            "", "-", "0.00", "-0.00 EUR", "Card 4321", "Visa-4321", "-4321 Visa", "100.00 DR", "100.00 D",
            "12-50", "10.00 USD (9.20 EUR)",
        ).forEach { typeOf(it, null) }
    }

    @Test
    fun `an amount whose sign tells its type is read whole beside it`() {
        listOf("-12.50 EUR", "\u221212,50", "(12.50)", "12.50-", "-R$ 12,50", "12,50 kr").map(::amount) shouldBe
            List(6) { 12.5 }
        listOf("12,-", "12,--").map(::amount) shouldBe List(2) { 12.0 }
    }

    @Test
    fun `the dot of a currency cut short isn't the amount's`() {
        listOf("12,50 kr.", "-1.250,00 kr.", "Fr. 12.50", "Rs. 500", "Rs.1,234.50").map(::amount) shouldBe
            listOf(12.5, 1_250.0, 12.5, 500.0, 1_234.5)
        decimalSeparatorOf(listOf("1.250 kr.", "12,50 kr.")) shouldBe ','
    }

    /** Without words of the file's own, [value] reads as [type]. */
    private fun typeOf(value: String, type: TransactionType?) = withClue(value) {
        parseTransactionType(value, TrnTypeMetadata(income = "", expense = "", transfer = null)) shouldBe type
    }

    @Test
    fun `a time with fractions of a second is read to the second`() {
        // As Cashew writes every date
        parseDate("2026-10-05 13:00:00.000", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 0)
        parseDate("2026-10-05 13:07:09.123456", DateMetadata.MonthFirst) shouldBe
            LocalDateTime.of(2026, 10, 5, 13, 7, 9)
        parseDate("05/10/2026 13:07:09,5", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 7, 9)
    }

    @Test
    fun `a date and its time with a T between them, as Nivy writes them`() {
        parseDate("2026-10-05T13:07:09", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 7, 9)
        parseDate("2026-10-05T13:07:09.123", DateMetadata.MonthFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 7, 9)
        parseDate("2026-10-05T13:07", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 7)
    }

    @Test
    fun `a month's name is read in English and in the phone's language, whole or short, in any case`() {
        val language = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ITALY)
            val names = listOf("Oct", "oct", "OCTOBER", "October", "ott", "Ott", "ottobre")
            names.forEach { month ->
                parseDate("5 $month 2026 13:07", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 10, 5, 13, 7)
                parseDate("$month 5, 2026", DateMetadata.MonthFirst) shouldBe LocalDateTime.of(2026, 10, 5, 0, 0)
            }
            listOf("Sept", "Sep.", "set", "settembre").forEach { month ->
                parseDate("05 $month 2026", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 9, 5, 0, 0)
            }
            // Neither English nor Italian
            parseDate("5 Okt 2026", DateMetadata.DateFirst) shouldBe null
        } finally {
            Locale.setDefault(language)
        }
    }

    private val fifthOfOctober = LocalDate.of(2026, 10, 5)

    @Test
    fun `a date is read with slashes, dots or hyphens, and with days and months of one digit`() {
        listOf("05/10/2026", "05.10.2026", "05-10-2026", "5/10/2026", "5.10.2026", "5-10-2026").forEach { date ->
            readsAs(fifthOfOctober.atStartOfDay(), date, DateMetadata.DateFirst)
        }
        listOf("10/05/2026", "10.05.2026", "10-05-2026", "10/5/2026", "10.5.2026", "10-5-2026").forEach { date ->
            readsAs(fifthOfOctober.atStartOfDay(), date, DateMetadata.MonthFirst)
        }
        listOf("2026-10-05", "2026/10/05", "2026.10.05", "2026-10-5", "2026/10/5").forEach { date ->
            DateMetadata.entries.forEach { order -> readsAs(fifthOfOctober.atStartOfDay(), date, order) }
        }
    }

    @Test
    fun `which of the day and the month comes first is as chosen, though only one of them can be`() {
        parseDate("1/5/2026", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2026, 5, 1, 0, 0)
        parseDate("1/5/2026", DateMetadata.MonthFirst) shouldBe LocalDateTime.of(2026, 1, 5, 0, 0)
        parseDate("15.10.2026", DateMetadata.MonthFirst) shouldBe null
        parseDate("10/15/26", DateMetadata.DateFirst) shouldBe null
    }

    @Test
    fun `a year of two digits is from 2000 to 2099`() {
        listOf("05/10/26", "5.10.26", "05-10-26", "5 Oct 26").forEach { date ->
            readsAs(fifthOfOctober.atStartOfDay(), date, DateMetadata.DateFirst)
        }
        parseDate("10/5/26 14:30", DateMetadata.MonthFirst) shouldBe fifthOfOctober.atTime(14, 30)
        parseDate("01/01/00", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2000, 1, 1, 0, 0)
        parseDate("31/12/99", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2099, 12, 31, 0, 0)
    }

    @Test
    fun `a date's time is read to the minute or the second, with AM or PM or without`() {
        val afternoon = fifthOfOctober.atTime(15, 45)
        listOf("5.10.2026 15:45", "05/10/2026 15:45:00", "05/10/2026 3:45 PM", "5/10/26, 3:45:00 pm").forEach { date ->
            readsAs(afternoon, date, DateMetadata.DateFirst)
        }
        listOf("10/05/2026 03:45 PM", "10/5/2026 3:45PM", "10/5/2026, 3:45:00\u202FPM", "Oct 5, 2026 3:45 p.m.")
            .forEach { date -> readsAs(afternoon, date, DateMetadata.MonthFirst) }
        parseDate("05/10/2026 9:30:15", DateMetadata.DateFirst) shouldBe fifthOfOctober.atTime(9, 30, 15)
        parseDate("10/5/2026 12:05 AM", DateMetadata.MonthFirst) shouldBe fifthOfOctober.atTime(0, 5)
    }

    @Test
    fun `a time is the one written, whatever zone follows it`() {
        val zones = listOf("Z", "+02:00", "-0500", "+02", " UTC", " CEST", " GMT+2", " +0200")
        zones.map { "2026-10-05T10:00:00$it" }.plus("2026-10-05T10:00:00.000Z").forEach { date ->
            readsAs(fifthOfOctober.atTime(10, 0), date, DateMetadata.DateFirst)
        }
        parseDate("Oct 5, 2026 3:45:12 AM PDT", DateMetadata.MonthFirst) shouldBe fifthOfOctober.atTime(3, 45, 12)
    }

    private fun readsAs(dateTime: LocalDateTime, date: String, order: DateMetadata) = withClue("$date, $order") {
        parseDate(date, order) shouldBe dateTime
    }

    @Test
    fun `day-first files still read year-first dates as ISO`() {
        parseDate("2024-03-05", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2024, 3, 5, 0, 0)
        parseDate("2024-03-25 10:30", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2024, 3, 25, 10, 30)
        parseDate("05/03/2024", DateMetadata.DateFirst) shouldBe LocalDateTime.of(2024, 3, 5, 0, 0)
    }
}
