package com.nivy.transactions.insights

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.transactions.DaysNotes
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDayEntry
import com.nivy.transactions.NextDayKind
import com.nivy.transactions.NextDays
import com.nivy.transactions.daysAhead
import com.nivy.transactions.daysNotes
import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.BelowToday
import com.nivy.transactions.insights.LentSample.BelowTomorrow
import com.nivy.transactions.insights.LentSample.BrokerMonths
import com.nivy.transactions.insights.LentSample.KeptAbove
import com.nivy.transactions.insights.LentSample.Later
import com.nivy.transactions.insights.LentSample.Refund
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.transactions.insights.LentSample.jan
import com.nivy.transactions.insights.LentSample.planned
import com.nivy.transactions.stripLabels
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatAlways
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

/**
 * What the account page's panels say in an answer, in the app's words: the sample's accounts, asked
 * about on December 9, 2026, and, where that changes what they say, read later.
 */
class LentAccountPanelsTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `below zero ahead, the notes tell of its day, the same whenever the answer is read`() {
        val said = DaysNotes(
            finding = "Below zero on Dec 10: -30.00\u00A0EUR",
            needed = "Needs 30.00\u00A0EUR more by Dec 10",
            more = listOf("Electricity, 80.00\u00A0EUR, is due that day"),
        )
        notes(BelowTomorrow) shouldBe said
        notes(BelowTomorrow, on = Later) shouldBe said
    }

    @Test
    fun `below zero today, the notes tell of today, and once that's past, of its date`() {
        notes(BelowToday) shouldBe DaysNotes(
            finding = "Below zero today: -20.00\u00A0EUR",
            needed = "Needs 100.00\u00A0EUR more today",
            more = listOf(
                "Insurance, 50.00\u00A0EUR, is due today",
                "It falls to -100.00\u00A0EUR on Dec 10",
            ),
        )
        notes(BelowToday, on = Later) shouldBe DaysNotes(
            finding = "Below zero on Dec 9: -20.00\u00A0EUR",
            needed = "Needs 100.00\u00A0EUR more by Dec 9",
            more = listOf(
                "Insurance, 50.00\u00A0EUR, is due that day",
                "It falls to -100.00\u00A0EUR on Dec 10",
            ),
        )
    }

    @Test
    fun `never below zero, the notes tell of the lowest point, and of the income that isn't counted`() {
        notes(KeptAbove, on = Later) shouldBe DaysNotes(
            finding = "Lowest point: 10.00\u00A0EUR on Dec 10",
            needed = null,
            more = listOf(
                "Electricity, 80.00\u00A0EUR, is due that day",
                "Refund, +60.00\u00A0EUR, is overdue: not counted",
            ),
        )
    }

    @Test
    fun `the lowest point on the day it was asked is due today then, and that day later`() {
        // given: 100 EUR, the rent of 90 due today, and only money to come
        val rent = ahead(
            100.0,
            listOf(planned(dec(9), "Rent", -90.0), planned(dec(12), "Salary", 1_800.0, TransactionType.INCOME)),
        )

        // then
        notes(rent) shouldBe DaysNotes(
            finding = "Lowest point: 10.00\u00A0EUR on Dec 9",
            needed = null,
            more = listOf("Rent, 90.00\u00A0EUR, is due today"),
        )
        notes(rent, on = Later).more shouldBe listOf("Rent, 90.00\u00A0EUR, is due that day")
    }

    @Test
    fun `an overdue payment is counted today, and once that's past, that day`() {
        // given
        val phone = ahead(20.0, emptyList(), overdue = listOf(planned(dec(5), "Phone", -25.0)))

        // then
        notes(phone).more shouldBe listOf("Phone, 25.00\u00A0EUR, is overdue: counted today")
        notes(phone, on = Later).more shouldBe listOf("Phone, 25.00\u00A0EUR, is overdue: counted that day")
    }

    @Test
    fun `a card's charges are what it charges, and what else is due that day is counted`() {
        // given
        val visa = NextDayEntry(dec(10), -340.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(4))
        val card = ahead(100.0, listOf(visa))
        val unpaid = ahead(100.0, listOf(planned(dec(10), "Insurance", -150.0).copy(card = "Visa")))
        val cardAndMore = ahead(100.0, listOf(visa, planned(dec(10), "Phone", -25.0), planned(dec(10), "Gym", -40.0)))
        val rentAndMore = ahead(100.0, listOf(planned(dec(9), "Rent", -90.0), planned(dec(9), "Gym", -40.0)))

        // then
        notes(card).more shouldBe listOf("Visa charges 340.00\u00A0EUR that day")
        notes(unpaid).more shouldBe listOf("Visa charges 150.00\u00A0EUR that day")
        notes(cardAndMore).more shouldBe listOf("Visa charges 340.00\u00A0EUR, and 2 more are due that day")
        notes(rentAndMore).more shouldBe listOf("Rent, 90.00\u00A0EUR, and 1 more are due today")
        notes(rentAndMore, on = Later).more shouldBe listOf("Rent, 90.00\u00A0EUR, and 1 more are due that day")
    }

    @Test
    fun `a payment without a title goes by its kind, and several overdue payments in by how many`() {
        // given
        val out = NextDayEntry(dec(10), -20.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Savings", true))
        val gift = planned(dec(4), "Gift", 20.0, TransactionType.INCOME)

        // then
        notes(ahead(50.0, listOf(out), overdue = listOf(Refund, gift))).more shouldBe listOf(
            "Transfer, 20.00\u00A0EUR, is due that day",
            "2 overdue payments in: not counted",
        )
    }

    @Test
    fun `of the page's three lines in grey, an answer has what's due that day, then the low of a later one`() {
        // given: -30 on December 10th, -130 on January 1st, and the refund that isn't counted
        val twice = ahead(
            50.0,
            listOf(planned(dec(10), "Electricity", -80.0), planned(jan(1), "Phone", -100.0)),
            overdue = listOf(Refund),
        )
        val fallsTo = "It falls to -130.00 EUR on Jan 1, 2027"
        val due = "Electricity, 80.00 EUR, is due that day"

        // then: right under "by Dec 10", "that day" is December 10th
        notes(twice).more shouldBe listOf(due, fallsTo).map { it.replace(" EUR", "\u00A0EUR") }
        words { daysNotes(daysAhead(twice)) }.more shouldBe
            listOf(fallsTo, due, "Refund, +60.00 EUR, is overdue: not counted")
    }

    @Test
    fun `the strip starts on today, and on its date once it's past, with its year when that isn't this one`() {
        labels(on = Asked) shouldBe listOf("Today", "Dec 19", "Dec 28", "Jan 7, 2027")
        labels(on = Later) shouldBe listOf("Dec 9", "Dec 19", "Dec 28", "Jan 7, 2027")
        labels(on = FixedTimeProvider(LocalDateTime.of(2027, 1, 3, 9, 0))) shouldBe
            listOf("Dec 9, 2026", "Dec 19, 2026", "Dec 28, 2026", "Jan 7")
    }

    @Test
    fun `an investment is worth more or less than the money put in, or the same, to the cent`() {
        worth(now = 7_820.0, putIn = 7_000.0) shouldBe "Worth 820.00\u00A0EUR more than the money invested"
        worth(now = 3_645.5, putIn = 4_000.0) shouldBe "Worth 354.50\u00A0EUR less than the money invested"
        worth(now = 7_000.0, putIn = 7_000.0) shouldBe "Worth the same as the money invested"
        worth(now = 7_000.01, putIn = 7_000.0) shouldBe "Worth 0.01\u00A0EUR more than the money invested"
        worth(now = 6_999.99, putIn = 7_000.0) shouldBe "Worth 0.01\u00A0EUR less than the money invested"
    }

    @Test
    fun `in a coin, the same is to its last decimal written`() {
        // 0.1 and 0.2 added up come to a hair more than 0.3
        worth(now = 0.3, putIn = 0.1 + 0.2, currency = "BTC") shouldBe "Worth the same as the money invested"
        worth(now = 0.35, putIn = 0.3, currency = "BTC") shouldBe "Worth 0.05\u00A0BTC more than the money invested"
    }

    @Test
    fun `it's worth the same just while what's between them would be written as nothing`() {
        listOf("EUR" to Cents, "BTC" to LastDecimals).forEach { (currency, betweens) ->
            betweens.flatMap { listOf(it, -it) }.forEach { between ->
                val nothing = abs(between).formatAlways(currency) == 0.0.formatAlways(currency)

                (worth(now = between, putIn = 0.0, currency = currency) == TheSame) shouldBe nothing
            }
        }
    }

    @Test
    fun `with the amounts hidden, more, less and the same are told as before`() {
        AmountPrivacy.hidden = true

        worth(now = 7_820.0, putIn = 7_000.0) shouldBe "Worth ****\u00A0EUR more than the money invested"
        worth(now = 3_645.5, putIn = 4_000.0) shouldBe "Worth ****\u00A0EUR less than the money invested"
        worth(now = 7_000.0, putIn = 7_000.0) shouldBe TheSame
        worth(now = 7_000.01, putIn = 7_000.0) shouldBe "Worth ****\u00A0EUR more than the money invested"
    }

    @Test
    fun `with only some amounts hidden, neither more nor less nor the same is told`() {
        AmountPrivacy.hidden = true

        AmountGroup.entries.forEach { group ->
            AmountPrivacy.groups = setOf(group)

            listOf(7_820.0, 7_000.0, 6_999.99).forEach { now -> worth(now, putIn = 7_000.0) shouldBe null }
        }
    }

    @Test
    fun `six months at most are named, every other one of more, and always the last`() {
        // given: from January on
        val year = (1..12).map { MonthValue(YearMonth.of(2026, it), value = 1_000.0, invested = 1_000.0) }
        fun names(months: List<MonthValue>): List<String> = words { monthNames(months).map { it.second } }

        // then
        names(BrokerMonths) shouldBe listOf("Jun", "Jul", "Aug", "Sep", "Oct", "Nov")
        names(year) shouldBe listOf("Feb", "Apr", "Jun", "Aug", "Oct", "Dec")
        names(year.take(7)) shouldBe listOf("Jan", "Mar", "May", "Jul")
        names(year.take(2)) shouldBe listOf("Jan", "Feb")
        // Each under its point: the first of two months a quarter in.
        words { monthNames(year.take(2)).map { it.first } } shouldBe listOf(0.25f, 0.75f)
    }

    // What an answer says of the [days], read [on] a day.
    private fun notes(days: NextDays, on: FixedTimeProvider = Asked): DaysNotes =
        words(on) { lentNotes(daysAhead(days), past = on.localDateNow() != days.today) }

    // The labels under Main Bank's strip, read [on] a day.
    private fun labels(on: FixedTimeProvider): List<String> = words(on) {
        stripLabels(daysAhead(BelowTomorrow), past = on.localDateNow() != BelowTomorrow.today).map { it.second }
    }

    private fun worth(now: Double, putIn: Double, currency: String = "EUR"): String? =
        words { worthText(AccountValueShown("Broker", currency, BrokerMonths, now, putIn)) }

    // What [text] says, read in the app's resources and dates [on] a day.
    private fun <T> words(on: FixedTimeProvider = Asked, text: @Composable () -> T): T =
        wordsOn(on, paparazzi.context, text)

    private companion object {
        const val TheSame = "Worth the same as the money invested"

        // Around the last decimal written: a cent, and in a coin the 9th. Not half of the 9th, which the
        // computer these tests run on writes as nothing: an answer's amounts are rounded to the last decimal.
        val Cents = listOf(0.0, 0.001, 0.0049, 0.005, 0.0051, 0.01, 0.4, 820.0)
        val LastDecimals = listOf(0.0, 1e-10, 4.9e-10, 5.1e-10, 1e-9, 0.004, 0.05)
    }
}
