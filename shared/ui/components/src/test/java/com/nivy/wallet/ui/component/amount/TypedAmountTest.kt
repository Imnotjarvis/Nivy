package com.nivy.wallet.ui.component.amount

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

class TypedAmountTest {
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
    fun `it opens on the amount there is as it's written, and on nothing without one or with 0`() {
        // when
        val opened = listOf(1_250.0, 0.0, null).map { TypedAmount.of(it, Euros) }

        // then
        opened.map { it.text } shouldBe listOf("1,250.00", "", "")
        opened.map { it.isEmpty } shouldBe listOf(false, true, true)
        opened.map { it.entered } shouldBe listOf(1_250.0, null, null)
    }

    @Test
    fun `the first digit or separator replaces the amount it opened on, and the next ones go on`() {
        // given
        val opened = TypedAmount.of(50.0, Euros)

        // then
        opened.press("7").text shouldBe "7"
        opened.press("75").text shouldBe "75"
        opened.press(".").text shouldBe "0."
        opened.press(".5").text shouldBe "0.5"
    }

    @Test
    fun `a sign goes on from the amount it opened on`() {
        // when
        val sum = TypedAmount.of(50.0, Euros).press("+2")

        // then
        sum.text shouldBe "50.00+2"
        sum.comesTo shouldBe "52.00"
        sum.entered shouldBe 52.0
    }

    @Test
    fun `backspace empties the amount it opened on`() {
        // when
        val emptied = TypedAmount.of(50.0, Euros).press("<")

        // then
        emptied.isEmpty shouldBe true
        emptied.press("<").isEmpty shouldBe true
    }

    @Test
    fun `a number is grouped as it's typed, without zeros before it`() {
        typed("1234567").text shouldBe "1,234,567"
        typed("1234.5").text shouldBe "1,234.5"
        typed("007").text shouldBe "7"
    }

    @Test
    fun `a digit past the decimals allowed changes nothing`() {
        // given
        val amount = typed("12.34")

        // then
        amount.press("5").text shouldBe "12.34"
        typed("0.001", AmountRules(currency = "", decimals = 12)).text shouldBe "0.001"
    }

    @Test
    fun `digits go into the number being typed, never into the ones before it`() {
        // when
        val sum = typed("12.50+1234")

        // then
        sum.text shouldBe "12.50+1,234"
        sum.isSum shouldBe true
    }

    @Test
    fun `the separator starts a number from 0, and a second one in it changes nothing`() {
        typed(".").text shouldBe "0."
        typed("1.5.").text shouldBe "1.5"
        typed("1..5").text shouldBe "1.5"
        // Each number of a sum has its own.
        typed("1.5+.5").text shouldBe "1.5+0.5"
    }

    @Test
    fun `a sign after a sign takes its place`() {
        typed("12+−×÷").text shouldBe "12÷"
        typed("12+3×−4").text shouldBe "12+3−4"
    }

    @Test
    fun `a sign with nothing typed goes on from the 0 shown`() {
        // when
        val sum = typed("+5")

        // then
        sum.text shouldBe "0+5"
        sum.entered shouldBe 5.0
    }

    @Test
    fun `a number left on its separator loses it with the sign after it`() {
        typed("12.+").text shouldBe "12+"
        typed("12+3.−").text shouldBe "12+3−"
    }

    @Test
    fun `backspace takes the last digit, the number grouped again, then the sign before it`() {
        typed("1234<").text shouldBe "123"
        typed("1.25<").text shouldBe "1.2"
        typed("1.2<").text shouldBe "1."
        typed("1.<").text shouldBe "1"
        typed("1<").isEmpty shouldBe true
        typed("12+1234<").text shouldBe "12+123"
        typed("12+3<").text shouldBe "12+"
        typed("12+3<<").text shouldBe "12"
    }

    @Test
    fun `a number whose sign is taken away is gone on with`() {
        // given
        val back = typed("12.5+<")

        // then
        back.isSum shouldBe false
        back.press("0").text shouldBe "12.50"
        back.press("<").text shouldBe "12."
        // The amount it opened on too: a sign was typed after it, so it's the person's by now.
        TypedAmount.of(50.0, Euros).press("+<<").text shouldBe "50.0"
    }

    @Test
    fun `clear empties everything`() {
        listOf(typed("12.50+30"), typed("12"), TypedAmount.of(50.0, Euros)).forEach { amount ->
            // when
            val cleared = amount.press(AmountKey.Clear)

            // then
            cleared.isEmpty shouldBe true
            cleared.press("7").text shouldBe "7"
        }
    }

    @Test
    fun `a sum multiplies and divides before it adds and takes away`() {
        typed("12.50+30").comesTo shouldBe "42.50"
        typed("2+3×4").comesTo shouldBe "14.00"
        typed("20−10÷4−1").comesTo shouldBe "16.50"
        typed("2×3+4×5−6÷3").comesTo shouldBe "24.00"
        typed("100÷4÷5×2").comesTo shouldBe "10.00"
    }

    @Test
    fun `a sign with nothing after it is left out of the sum`() {
        listOf("12.50+", "12.50−", "12.50×", "12.50÷").forEach { keys ->
            typed(keys).comesTo shouldBe "12.50"
            typed(keys).entered shouldBe 12.5
        }
        typed("2+3×").comesTo shouldBe "5.00"
    }

    @Test
    fun `divided by zero it comes to nothing, and there's nothing to enter`() {
        listOf("12÷0", "12÷0.", "12÷0.00+5", "0÷0").forEach { keys ->
            withClue(keys) {
                typed(keys).comesTo shouldBe null
                typed(keys).entered shouldBe null
                typed(keys).isRefused shouldBe false
            }
        }
        // Until the number is one to divide by.
        typed("12÷0.5").comesTo shouldBe "24.00"
    }

    @Test
    fun `a number alone is entered as it's typed`() {
        // given
        val amounts = listOf("1234.56", "12.", "0", "0.")

        // then
        amounts.map { typed(it).entered } shouldBe listOf(1_234.56, 12.0, 0.0, 0.0)
        amounts.map { typed(it).comesTo } shouldBe listOf(null, null, null, null)
        typed("").entered shouldBe null
    }

    @Test
    fun `a sum is entered as what it comes to is written, rounded`() {
        // when
        val third = typed("10÷3")

        // then
        third.comesTo shouldBe "3.33"
        third.entered shouldBe 3.33
        // Rounded once, at the end.
        typed("10÷3×3").entered shouldBe 10.0
    }

    @Test
    fun `a sum is worked out in decimals`() {
        // given, sums that Doubles have a little off
        val nothingLeft = typed("0.30−0.10−0.20")

        // then
        nothingLeft.comesTo shouldBe "0.00"
        nothingLeft.entered shouldBe 0.0
        nothingLeft.isRefused shouldBe false
        typed("0.1+0.2", AmountRules(currency = "", decimals = 20)).comesTo shouldBe "0.30"
    }

    @Test
    fun `crypto has its decimals, and what a sum comes to nine of them`() {
        // given
        val bitcoin = AmountRules(currency = "BTC", decimals = 0)

        // then
        bitcoin.takesDecimals shouldBe true
        typed("0.123456789", bitcoin).entered shouldBe 0.123456789
        typed("1÷3", bitcoin).comesTo shouldBe "0.333333333"
        typed("1÷3", bitcoin).entered shouldBe 0.333333333
        typed("0.000000001+1", bitcoin).comesTo shouldBe "1.000000001"
    }

    @Test
    fun `a whole number has no separator, and neither has what a sum of them comes to`() {
        // given
        val payments = AmountRules(currency = "", decimals = 0)

        // then
        payments.takesDecimals shouldBe false
        TypedAmount.of(36.0, payments).text shouldBe "36"
        typed("12.5", payments).text shouldBe "125"
        typed(".", payments).isEmpty shouldBe true
        typed("12×3", payments).comesTo shouldBe "36"
        typed("7÷2", payments).comesTo shouldBe "4"
        typed("7÷2", payments).entered shouldBe 4.0
    }

    @Test
    fun `a rate opens with the decimals it has, 2 at least, and a sum comes to one like it`() {
        // given
        val rate = AmountRules(currency = "", decimals = 12)

        // then
        listOf(1.0853, 1.1, 2.0, 0.000000000001).map { TypedAmount.of(it, rate).text } shouldBe
            listOf("1.0853", "1.10", "2.00", "0.000000000001")
        typed("1÷3", rate).comesTo shouldBe "0.333333333333"
        typed("1.05×1.1", rate).comesTo shouldBe "1.155"
        // Too small to show, it has no minus left.
        typed("0.01−0.02÷1.999", AmountRules(currency = "", decimals = 2)).comesTo shouldBe "0.00"
    }

    @Test
    fun `an amount can be written in a way of its own, and is entered as it reads`() {
        // given, one written in whole tens
        val tens = AmountRules(currency = "EUR", asText = { "${(it / 10).toInt()}0" })

        // when
        val sum = TypedAmount.of(57.0, tens).press("+9")

        // then
        sum.text shouldBe "50+9"
        sum.comesTo shouldBe "50"
        sum.entered shouldBe 50.0
    }

    @Test
    fun `plus or minus turns the amount, which goes on as it was`() {
        // when
        val opened = TypedAmount.of(1_250.0, Balance).press("±")
        val typing = typed("12.", Balance).press("±")

        // then
        opened.text shouldBe "-1,250.00"
        opened.entered shouldBe -1_250.0
        opened.press("±").text shouldBe "1,250.00"
        // The one it opened on is still replaced by the first digit, the one being typed gone on with.
        opened.press("7").text shouldBe "7"
        typing.press("5").text shouldBe "-12.5"
        typing.press("5<<").text shouldBe "-12"
        typed("0±.5", Balance).entered shouldBe -0.5
    }

    @Test
    fun `plus or minus on a sum turns what it comes to, which takes its place`() {
        // when
        val turned = typed("12.50+30±", Balance)

        // then
        turned.text shouldBe "-42.50"
        turned.isSum shouldBe false
        turned.entered shouldBe -42.5
        turned.press("+2").text shouldBe "-42.50+2"
        turned.press("7").text shouldBe "7"
        typed("10−30±", Balance).text shouldBe "20.00"
    }

    @Test
    fun `plus or minus with nothing to turn does nothing`() {
        typed("±", Balance).isEmpty shouldBe true
        typed("12÷0±", Balance).text shouldBe "12÷0"
    }

    @Test
    fun `a sum below zero isn't entered where the amount can't be, and is where it can`() {
        // given
        val keys = "2−5"

        // then
        typed(keys).comesTo shouldBe "-3.00"
        typed(keys).isRefused shouldBe true
        typed(keys).entered shouldBe null
        typed(keys, Balance).comesTo shouldBe "-3.00"
        typed(keys, Balance).isRefused shouldBe false
        typed(keys, Balance).entered shouldBe -3.0
    }

    @Test
    fun `what's typed stays when its currency changes, and its sum is written in the new one`() {
        // given
        val sum = typed("10÷3")

        // when
        val inBitcoin = sum.withRules(AmountRules("BTC"))

        // then
        inBitcoin.text shouldBe "10÷3"
        inBitcoin.comesTo shouldBe "3.333333333"
        // The amount it opened on is still replaced.
        TypedAmount.of(50.0, Euros).withRules(AmountRules("BTC")).press("7").text shouldBe "7"
    }

    @Test
    fun `a sum has the phone's own digits and separators`() {
        // given
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))

        // when
        val sum = typed("1234.5+0.25")

        // then
        sum.text shouldBe "١٬٢٣٤٫٥+٠٫٢٥"
        sum.comesTo shouldBe "١٬٢٣٤٫٧٥"
        sum.entered shouldBe 1_234.75
    }

    @Test
    fun `an amount is typed in the format chosen, though the phone's language has another`() {
        onOtherPhones {
            // when: what each key makes of it
            val texts = "9876543210.12".runningFold(typed("")) { amount, key -> amount.press("$key") }.drop(1)

            // then
            texts.map { it.text } shouldBe listOf(
                "9", "98", "987", "9,876", "98,765", "987,654", "9,876,543", "98,765,432", "987,654,321",
                "9,876,543,210", "9,876,543,210.", "9,876,543,210.1", "9,876,543,210.12",
            ).map { it.asChosen() }
            texts.last().entered shouldBe 9_876_543_210.12
            // A third decimal isn't taken, nor a second separator.
            texts.last().press("5").entered shouldBe 9_876_543_210.12
            typed("1234.5.").text shouldBe "1,234.5".asChosen()
        }
    }

    @Test
    fun `a sum is typed in the format chosen, and entered as the exact number it comes to`() {
        onOtherPhones {
            // when
            val sum = typed("1234.5+2×3.25−10÷4")
            val large = typed("1234567.89+1234.56")

            // then
            sum.text shouldBe "1,234.5+2×3.25−10÷4".asChosen()
            sum.comesTo shouldBe "1,238.50".asChosen()
            sum.entered shouldBe 1_238.5
            large.comesTo shouldBe "1,235,802.45".asChosen()
            large.entered shouldBe 1_235_802.45
            // A number left on its separator loses it with the sign after it.
            typed("12.+0.5").text shouldBe "12+0.5".asChosen()
            typed("12.+0.5").entered shouldBe 12.5
        }
    }

    @Test
    fun `an amount opened and entered as it is stays the same number in the format chosen`() {
        onOtherPhones {
            // when
            val opened = TypedAmount.of(1_234.56, Euros)

            // then
            opened.text shouldBe "1,234.56".asChosen()
            opened.entered shouldBe 1_234.56
            opened.press("+0.44").entered shouldBe 1_235.0
            opened.press(".5").text shouldBe "0.5".asChosen()
            opened.press("+<<").entered shouldBe 1_234.5
            TypedAmount.of(1_234_567.89, Euros).entered shouldBe 1_234_567.89
        }
    }

    @Test
    fun `backspace takes back an amount digit by digit in the format chosen`() {
        onOtherPhones {
            // when
            val left = "<<<<<<".runningFold(typed("1234.56")) { amount, key -> amount.press("$key") }

            // then
            left.map { it.text } shouldBe
                listOf("1,234.56", "1,234.5", "1,234.", "1,234", "123", "12", "1").map { it.asChosen() }
            left.map { it.entered } shouldBe listOf(1_234.56, 1_234.5, 1_234.0, 1_234.0, 123.0, 12.0, 1.0)
        }
    }

    @Test
    fun `plus or minus turns an amount in the format chosen`() {
        onOtherPhones {
            // when
            val turned = typed("1234.5±", Balance)

            // then: a plain minus, whatever the phone's language has
            turned.text shouldBe "-1,234.5".asChosen()
            turned.entered shouldBe -1_234.5
            turned.press("6").entered shouldBe -1_234.56
            turned.press("±").entered shouldBe 1_234.5
            TypedAmount.of(-1_234.56, Balance).entered shouldBe -1_234.56
            typed("1000.25+234.25±", Balance).text shouldBe "-1,234.50".asChosen()
        }
    }

    @Test
    fun `crypto keeps its nine decimals in the format chosen`() {
        onOtherPhones {
            // given
            val bitcoin = AmountRules("BTC")

            // then
            typed("1234.123456789", bitcoin).text shouldBe "1,234.123456789".asChosen()
            typed("1234.123456789", bitcoin).entered shouldBe 1_234.123456789
            TypedAmount.of(1_234.000000001, bitcoin).entered shouldBe 1_234.000000001
            typed("1000÷3", bitcoin).comesTo shouldBe "333.333333333".asChosen()
            typed("1000÷3", bitcoin).entered shouldBe 333.333333333
        }
    }

    @Test
    fun `a rate and a whole number are typed in the format chosen too`() {
        onOtherPhones {
            // given
            val rate = AmountRules(currency = "", decimals = 12)
            val payments = AmountRules(currency = "", decimals = 0)

            // then
            listOf(1.0853, 27_318.44120035, 0.000000000001).forEach { TypedAmount.of(it, rate).entered shouldBe it }
            TypedAmount.of(27_318.44120035, rate).text shouldBe "27,318.44120035".asChosen()
            TypedAmount.of(1.0853, rate).press("×2").comesTo shouldBe "2.1706".asChosen()
            TypedAmount.of(1.0853, rate).press("×2").entered shouldBe 2.1706
            typed("1.0853", rate).entered shouldBe 1.0853
            typed("1200", payments).text shouldBe "1,200".asChosen()
            typed("1200", payments).entered shouldBe 1_200.0
            typed("100×12", payments).entered shouldBe 1_200.0
        }
    }

    @Test
    fun `an amount opened and entered as it is stays the same number in every language and format`() {
        // given
        val rate = AmountRules(currency = "", decimals = 12)

        inEveryLanguage {
            listOf(0.01, 1_234.56, 1_234_567.89).forEach { TypedAmount.of(it, Euros).entered shouldBe it }
            TypedAmount.of(1_234.000000001, AmountRules("BTC")).entered shouldBe 1_234.000000001
            TypedAmount.of(1_234.0853, rate).entered shouldBe 1_234.0853
            TypedAmount.of(1_234.0853, rate).press("×2").entered shouldBe 2_468.1706
        }
    }

    @Test
    fun `a sum is typed, taken back and worked out in every language`() {
        inEveryLanguage {
            typed("1234.5+0.25×2").entered shouldBe 1_235.0
            typed("12+1234.56<<<<<").entered shouldBe 24.0
            typed("5−7.").comesTo shouldBe TypedAmount.of(-2.0, Balance).text
        }
    }

    @Test
    fun `an amount below zero keeps its minus, starts a sum and is turned, in every language`() {
        inEveryLanguage {
            // given
            val opened = TypedAmount.of(-1_234.5, Balance)

            // then
            opened.entered shouldBe -1_234.5
            opened.press("+0.25").entered shouldBe -1_234.25
            opened.press("×2").entered shouldBe -2_469.0
            opened.press("+<<").entered shouldBe -1_234.5
            opened.press("±").text shouldBe TypedAmount.of(1_234.5, Balance).text
            opened.press("±±").text shouldBe opened.text
            typed("0.55±", Balance).press("<").entered shouldBe -0.5
        }
    }

    // In each number format of the app: the phone's, and those that can be chosen instead.
    private fun inEveryLanguage(check: () -> Unit) = Locale.getAvailableLocales().forEach { locale ->
        NumberDisplayFormat.entries.forEach { format -> onPhone(locale, format, check) }
    }

    // With the format that the phone's language doesn't have: a comma on one in English, a point on the others.
    private fun onOtherPhones(check: () -> Unit) {
        onPhone(Locale.US, NumberDisplayFormat.COMMA, check)
        listOf("it-IT", "de-DE", "sv-SE", "ar-EG").forEach { language ->
            onPhone(Locale.forLanguageTag(language), NumberDisplayFormat.POINT, check)
        }
    }

    private fun onPhone(language: Locale, format: NumberDisplayFormat, check: () -> Unit) {
        Locale.setDefault(language)
        AppNumberFormat.chosen = format
        withClue("$format on a phone in $language") { check() }
    }

    // This text, written with a decimal point, in the format chosen.
    private fun String.asChosen(): String = if (AppNumberFormat.chosen == NumberDisplayFormat.COMMA) {
        map { mapOf(',' to '.', '.' to ',')[it] ?: it }.joinToString("")
    } else {
        this
    }

    private fun typed(keys: String, rules: AmountRules = Euros) = TypedAmount.of(null, rules).press(keys)

    private companion object {
        val Euros = AmountRules("EUR")
        val Balance = AmountRules("EUR", canBeBelowZero = true)
    }
}
