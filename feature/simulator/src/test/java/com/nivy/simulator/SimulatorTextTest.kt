package com.nivy.simulator

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.domain.pure.simulator.KnownMonth
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * What the items' notes and the page's footnote say, a fact or a definition a line, in the app's
 * words: the first car's loan, its insurance and its fuel from March 2027.
 */
class SimulatorTextTest {
    private val phoneLanguage = Locale.getDefault()

    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a financing's note says its payment up to its last month, then its down payment, a line each`() {
        // given 60 payments of 218.47 from April 2027, after 4,900.00 down in March

        // when
        val note = words { itemNote(SimulatorSample.Loan, "EUR", monthly = 218.47) }

        // then
        note shouldBe "218.47 a month to\u00A0March\u00A02032\n4,900.00 down in\u00A0March\u00A02027"
    }

    @Test
    fun `a yearly rate has two decimals`() {
        listOf(0.0645, 0.0, 0.1, 0.123456).map(::ratePercent) shouldBe listOf("6.45%", "0.00%", "10.00%", "12.35%")
        // One too small to show has no minus.
        ratePercent(-0.00001) shouldBe "0.00%"
    }

    @Test
    fun `a rate and a financing's note have the separators chosen, whatever the phone's language`() {
        // when: a comma on a phone in English
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then
        ratePercent(0.0645) shouldBe "6,45%"
        words { itemNote(SimulatorSample.Loan, "EUR", monthly = 218.47) } shouldBe
            "218,47 a month to\u00A0March\u00A02032\n4.900,00 down in\u00A0March\u00A02027"

        // when: a point on a phone in Italian
        Locale.setDefault(Locale.ITALY)
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // then
        ratePercent(0.0645) shouldBe "6.45%"
        words { itemNote(SimulatorSample.Loan, "EUR", monthly = 218.47) } shouldBe
            "218.47 a month to\u00A0March\u00A02032\n4,900.00 down in\u00A0March\u00A02027"
    }

    @Test
    fun `a financing without a down payment says when its payments start, under them`() {
        // given
        val loan = SimulatorSample.Loan.copy(downPayment = NonNegativeDouble.unsafe(0.0))

        // when
        val note = words { itemNote(loan, "EUR", monthly = 218.47) }

        // then
        note shouldBe "218.47 a month to\u00A0March\u00A02032\nFrom April 2027"
    }

    @Test
    fun `a repeating amount says how often, then from when, a line each`() {
        // given
        val insurance = repeating(480.0, every = 12)
        val fuel = repeating(60.0, every = 1)

        // when
        val insuranceNote = words { itemNote(insurance, "EUR", monthly = null) }
        val fuelNote = words { itemNote(fuel, "EUR", monthly = null) }

        // then
        insuranceNote shouldBe "480.00 every year\nFrom March 2027"
        fuelNote shouldBe "60.00 every month\nFrom March 2027"
    }

    @Test
    fun `a repeating amount that ends says up to when with how often, and money in has a plus`() {
        // given
        val rent = repeating(600.0, every = 1, until = YearMonth.of(2029, 3), income = true)

        // when
        val note = words { itemNote(rent, "EUR", monthly = null) }

        // then
        note shouldBe "+600.00 every month to\u00A0March\u00A02029\nFrom March 2027"
    }

    @Test
    fun `a one-off's note stays a line`() {
        // given
        val tyres = SimulationItemKind.Once(PositiveDouble.unsafe(420.0), YearMonth.of(2027, 11), income = false)

        // when
        val note = words { itemNote(tyres, "EUR", monthly = null) }

        // then
        note shouldBe "420.00 in November 2027"
    }

    @Test
    fun `the footnote gives a definition a line, the money in planned, the usual pay or both`() {
        // when
        val planned = words { footnoteLines(incomeRepeats = true) }
        val median = words { footnoteLines(incomeRepeats = false, usualPay = true) }
        val both = words { footnoteLines(incomeRepeats = true, usualPay = true) }

        // then
        planned shouldBe listOf(
            "Money in is your planned income",
            "Spending is your planned payments and median month of the last\u00A012",
            "Pressure is the share of income going out: low\u00A0up\u00A0to\u00A080%, " +
                "moderate\u00A0up\u00A0to\u00A0100%, high\u00A0above",
        )
        median.first() shouldBe "Money in is your median month of the last\u00A012"
        median.drop(1) shouldBe planned.drop(1)
        both.first() shouldBe "Money in is your planned income and median month of the last\u00A012"
        both.drop(1) shouldBe planned.drop(1)
    }

    @Test
    fun `with card purchases dated ahead, the footnote's spending counts those charged later`() {
        // when
        val lines = words { footnoteLines(incomeRepeats = true, datedAhead = true) }
        val plain = words { footnoteLines(incomeRepeats = true) }

        // then: still three lines, the spending's with the card purchases
        lines shouldBe listOf(
            plain[0],
            "Spending is your planned payments, card purchases charged later and median month of the last\u00A012",
            plain[2],
        )
    }

    @Test
    fun `a month's usual spending and money in say the usual parts, what's known has rows of its own`() {
        // given December with 1,200 bought on a card for it to charge then; and with 3,000 of pay entered ahead
        val charged = SimulatorSample.ChargedInDecember.months.orEmpty().first()
        val december = YearMonth.of(2026, 12)
        val pay = KnownMonth(cash = 3_000.0, income = 3_000.0, everyday = 0.0, card = 0.0)
        val paid = SimulatorSample.ahead(known = mapOf(december to pay)).months.orEmpty()

        // then: the usual parts beyond what's known, each amount kept with its word
        words { spendingNote(charged, "EUR") } shouldBe "760.00\u00A0planned, 720.00\u00A0everyday"
        words { moneyInNote(paid.first(), "EUR") } shouldBe "3,960.00\u00A0planned"
        // and a month with nothing known as before
        words { spendingNote(paid.first(), "EUR") } shouldBe "760.00\u00A0planned, 720.00\u00A0everyday"
        words { moneyInNote(charged, "EUR") } shouldBe "3,960.00\u00A0planned"
    }

    // What [text] says, read in the app's resources.
    private fun <T> words(text: @Composable () -> T): T {
        val said = mutableListOf<T>()
        runComposeTest(present = text, context = paparazzi.context) { said += this }
        return said.single()
    }

    private fun repeating(amount: Double, every: Int, until: YearMonth? = null, income: Boolean = false) =
        SimulationItemKind.Repeating(
            amount = PositiveDouble.unsafe(amount),
            months = PositiveInt.unsafe(every),
            from = YearMonth.of(2027, 3),
            until = until,
            income = income,
        )
}
