package com.nivy.insights

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedValue
import com.nivy.insights.answer.count
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.answer.share
import com.nivy.insights.scene.draw.inFull as laidOutBy
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * What an answer's words and values read as they're drawn: the values in the number format chosen, and
 * while the app hides amounts each amount gone, all else as it was.
 */
class ShownAmountsTest {
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        AppNumberFormat.phoneLanguage = Locale::getDefault
    }

    @Test
    fun `an amount is hidden in English, German and French, its code kept`() {
        "Spending was highest in November, at 2,042.66\u00A0EUR".amountsHidden("EUR") shouldBe
            "Spending was highest in November, at ****\u00A0EUR"
        "At 1.234.567,89\u00A0EUR a month".amountsHidden("EUR") shouldBe "At ****\u00A0EUR a month"
        // with narrow no-break spaces between thousands, and with wide ones, as older phones have them
        "At 1\u202F234\u202F567,89\u00A0EUR a month".amountsHidden("EUR") shouldBe "At ****\u00A0EUR a month"
        "At 1\u00A0234\u00A0567,89\u00A0EUR a month".amountsHidden("EUR") shouldBe "At ****\u00A0EUR a month"
    }

    @Test
    fun `an amount in Arabic digits is hidden`() {
        "Rent was ١٬٢٣٤٫٥٦\u00A0EGP a month".amountsHidden("EGP") shouldBe "Rent was ****\u00A0EGP a month"
    }

    @Test
    fun `the sign before an amount stays`() {
        "-133.16\u00A0EUR left".amountsHidden("EUR") shouldBe "-****\u00A0EUR left"
        "+133.16\u00A0EUR more".amountsHidden("EUR") shouldBe "+****\u00A0EUR more"
        // the minus Swedish writes, and Arabic's, with a mark for the reading direction
        "\u2212133,16\u00A0SEK left".amountsHidden("SEK") shouldBe "\u2212****\u00A0SEK left"
        "\u061C-١٣٣٫١٦\u00A0EGP left".amountsHidden("EGP") shouldBe "\u061C-****\u00A0EGP left"
    }

    @Test
    fun `every amount of a sentence is hidden, and its dates, shares and counts stay`() {
        "On Nov 28, 289.00\u00A0EUR of 2,042.66\u00A0EUR (14.1%) went to Car 2, after 62 purchases in 2026"
            .amountsHidden("EUR") shouldBe
            "On Nov 28, ****\u00A0EUR of ****\u00A0EUR (14.1%) went to Car 2, after 62 purchases in 2026"
        "Am 28.11. 289,00\u00A0EUR, 41,2% mehr".amountsHidden("EUR") shouldBe "Am 28.11. ****\u00A0EUR, 41,2% mehr"
        "The balance lasts 4.7 months".amountsHidden("EUR") shouldBe "The balance lasts 4.7 months"
    }

    @Test
    fun `an amount in the question's own words, with a plain space, is hidden too`() {
        "A 3,000 EUR trip leaves 5,450.00\u00A0EUR".amountsHidden("EUR") shouldBe "A **** EUR trip leaves ****\u00A0EUR"
        "A 5k EUR trip takes 5 months".amountsHidden("EUR") shouldBe "A **** EUR trip takes 5 months"
    }

    @Test
    fun `only the answer's currency after a number makes it an amount`() {
        "In 30\u00A0EURO shops, 12\u00A0ATMs".amountsHidden("EUR") shouldBe "In 30\u00A0EURO shops, 12\u00A0ATMs"
        // one whose code starts with a digit, or has more in it than letters and digits
        "At 12.5\u00A01INCH, and 3\u00A0A.B".amountsHidden("1INCH") shouldBe "At ****\u00A01INCH, and 3\u00A0A.B"
        "At 12.5\u00A0A.B, and 3\u00A0AXB".amountsHidden("A.B") shouldBe "At ****\u00A0A.B, and 3\u00A0AXB"
    }

    @Test
    fun `until there's a currency, a question's words stay, as none of its numbers is the phone's`() {
        val question = "How long until I've 301 purchases, 5 - 3 = 2, over 5\u00A0finished months?"
        question.amountsHidden("") shouldBe question
    }

    @Test
    fun `an amount the phone writes is hidden whichever language it's in, the app in it or in English`() {
        val languages = Locale.getAvailableLocales()
        (languages.map { it to it } + languages.map { it to Locale.US }).forEach { (language, app) ->
            // given
            AppNumberFormat.phoneLanguage = { language }
            Locale.setDefault(app)

            listOf(1_234_567.89, -1_234.5, 0.07).forEach { amount ->
                // when
                val written = savedAmount(amount, "EUR").written
                val sign = written.takeWhile { !it.isDigit() && !it.isSurrogate() }

                // then
                withClue("$language, the app in $app: $written") {
                    "In 2026 $written, 3 times".amountsHidden("EUR") shouldBe "In 2026 $sign****\u00A0EUR, 3 times"
                }
            }
        }
    }

    @Test
    fun `an amount's value is hidden by its number, and a share and a count stay`() {
        // given
        val short = eur(-133.16, "-133.16")
        short.asShown("EUR") shouldBe short

        // when
        AmountPrivacy.hidden = true

        // then
        short.asShown("EUR") shouldBe eur(-133.16, "-****")
        eur(960.0, "960.00").asShown("EUR") shouldBe eur(960.0, "****")
        share(0.412, "41.2%").asShown("EUR") shouldBe share(0.412, "41.2%")
        count(301.0, "301").asShown("EUR") shouldBe count(301.0, "301")
    }

    @Test
    fun `while only some are hidden, every amount is, without its sign, every share, and a count to its tenth`() {
        AmountPrivacy.hidden = true

        AmountGroup.entries.forEach { group ->
            // when
            AmountPrivacy.groups = setOf(group)

            // then
            withClue("hiding $group") {
                eur(-133.16, "-133.16").asShown("EUR") shouldBe eur(-133.16, "****")
                share(0.412, "41.2%").asShown("EUR") shouldBe share(0.412, "****")
                count(4.67, "4.7").asShown("EUR") shouldBe count(4.67, "****")
                count(301.0, "301").asShown("EUR") shouldBe count(301.0, "301")
                // in full it's as it was
                share(0.412, "41.2%").inFull("EUR") shouldBe share(0.412, "41.2%")
                count(4.67, "4.7").asShown("EUR").laidOutBy("EUR") shouldBe "4.7"
            }
        }
    }

    @Test
    fun `the sign before a hidden amount goes, and not the hyphen of a range`() {
        "-****\u00A0EUR left, or +**** more".signsHidden() shouldBe "****\u00A0EUR left, or **** more"
        "\u2212****\u00A0SEK, \u061C-****\u00A0EGP".signsHidden() shouldBe "****\u00A0SEK, \u061C****\u00A0EGP"
        "10-****, ****-****, and - **** or -5".let { it.signsHidden() shouldBe it }
    }

    @Test
    fun `a value is written in the format chosen as it's drawn, whichever it was kept in`() {
        // given: the 7.87 kept as worked out, and as a count is, whole
        fun kept(amount: String, percent: String, times: String) = listOf(
            eur(-1_234.5, amount),
            share(0.412, percent),
            count(7.87, times),
            count(7.87, "8"),
            count(1_301.0, "1301"),
        )
        val point = kept(amount = "-1,234.50", percent = "41.2%", times = "7.9")
        val comma = kept(amount = "-1.234,50", percent = "41,2%", times = "7,9")

        listOf(NumberDisplayFormat.POINT to point, NumberDisplayFormat.COMMA to comma).forEach { (format, shown) ->
            // when
            AppNumberFormat.chosen = format

            // then
            (point + comma).map { it.asShown("EUR") } shouldBe shown + shown
        }

        // when
        AmountPrivacy.hidden = true

        // then
        point.map { it.asShown("EUR") } shouldBe listOf(eur(-1_234.5, "-****")) + comma.drop(1)
        point.map { it.inFull("EUR") } shouldBe comma
    }

    @Test
    fun `an amount is hidden with the answer's code, however it was written`() {
        AmountPrivacy.hidden = true

        SavedValue(960.0, SavedMeasure.Amount, "960.00 EUR").asShown("EUR").written shouldBe "****\u00A0EUR"
    }

    @Test
    fun `an amount is kept written in full while the app hides amounts, and only shows hidden`() {
        AmountPrivacy.hidden = true

        savedAmount(-1_234.5, "EUR") shouldBe eur(-1_234.5, "-1,234.50")
        savedAmount(-0.001, "EUR") shouldBe eur(0.0, "0.00")
        shownAmount(-1_234.5, "EUR") shouldBe "-****\u00A0EUR"
        shownAmount(-0.001, "EUR") shouldBe "****\u00A0EUR"
    }
}
