package com.nivy.wallet.utils

import androidx.compose.runtime.snapshots.Snapshot
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What each formatter writes while amounts are hidden, beside what it writes while they show. */
class AmountPrivacyTest {
    private val defaultLocale = Locale.getDefault()

    @Before
    fun usLocale() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AmountPrivacy.hidden = false
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `amounts show until they're hidden, and again once they're not`() {
        1_234.5.format("EUR") shouldBe "1,234.50"

        AmountPrivacy.hidden = true
        1_234.5.format("EUR") shouldBe "****"

        AmountPrivacy.hidden = false
        1_234.5.format("EUR") shouldBe "1,234.50"
    }

    @Test
    fun `a hidden amount is as long whatever it was, and keeps only its minus`() {
        // given
        val amounts = listOf(0.01, 7.0, 1_234.5, 9_876_543.21)

        // when
        AmountPrivacy.hidden = true

        // then
        for (amount in amounts) {
            withClue(amount) {
                amount.format("EUR") shouldBe "****"
                (-amount).format("EUR") shouldBe "-****"
                (-amount).format(NivyCurrency.fromCode("EUR")) shouldBe "-****"
            }
        }
    }

    @Test
    fun `zero has no minus while it's hidden, nor what shows as zero`() {
        AmountPrivacy.hidden = true

        listOf(0.0, -0.0, -0.004, 0.3 - (0.1 + 0.2)).map { it.format("EUR") } shouldBe List(4) { "****" }
        (-0.006).format("EUR") shouldBe "-****"
    }

    @Test
    fun `an amount of crypto is hidden too, with its minus down to its ninth decimal`() {
        listOf(0.5, -0.5, -0.0000000006, -0.0000000004).map { it.format("BTC") } shouldBe
            listOf("0.5", "-0.5", "-0.000000001", "0")

        AmountPrivacy.hidden = true

        listOf(0.5, -0.5, -0.0000000006, -0.0000000004).map { it.format("BTC") } shouldBe
            listOf("****", "-****", "-****", "****")
    }

    @Test
    fun `an amount keeps its code after it, on one line where it did`() {
        amountAndCode(-1_234.5, "EUR") shouldBe "-1,234.50 EUR"
        keptAmount(1_234.5, "EUR") shouldBe "1,234.50\u00A0EUR"

        AmountPrivacy.hidden = true

        formatAmount(1_234.5, "EUR") shouldBe "****"
        amountAndCode(1_234.5, "EUR") shouldBe "**** EUR"
        amountAndCode(-1_234.5, "EUR") shouldBe "-**** EUR"
        keptAmount(1_234.5, "EUR") shouldBe "****\u00A0EUR"
    }

    @Test
    fun `a cost is hidden as any amount is, also one too small to say`() {
        val costs = listOf(0.0, 0.0002, 0.0028, 0.12, 3.4)
        costs.map(::costInDollars) shouldBe
            listOf("0.00", "under\u00A00.001", "0.003", "0.12", "3.40").map { "$it\u00A0USD" }

        AmountPrivacy.hidden = true

        costs.map(::costInDollars) shouldBe List(costs.size) { "****\u00A0USD" }
    }

    @Test
    fun `a shortened amount doesn't tell its thousands or millions`() {
        val amounts = listOf(123_456.0, -123_456.0, 1_250_000.0, -1_250_000.0)
        amounts.map(::shortenAmount) shouldBe listOf("123.46k", "-123.46k", "1.25m", "-1.25m")
        amounts.map { amountAndCode(it, "EUR", shorten = true) } shouldBe
            listOf("123.46k EUR", "-123.46k EUR", "1.25m EUR", "-1.25m EUR")

        AmountPrivacy.hidden = true

        amounts.map(::shortenAmount) shouldBe listOf("****", "-****", "****", "-****")
        amounts.map { amountAndCode(it, "EUR", shorten = true) } shouldBe
            listOf("**** EUR", "-**** EUR", "**** EUR", "-**** EUR")
    }

    @Test
    fun `what's typed, saved or compared is never hidden`() {
        AmountPrivacy.hidden = true

        1_234.5.formatAlways("EUR") shouldBe "1,234.50"
        (-1_234.5).formatAlways(NivyCurrency.fromCode("EUR")) shouldBe "-1,234.50"
        (-0.004).formatAlways("EUR") shouldBe "0.00"
        0.000000001.formatAlways("BTC") shouldBe "0.000000001"
        shortenAlways(-123_456.0) shouldBe "-123.46k"
    }

    @Test
    fun `the keypad types and reads its digits while amounts are hidden`() {
        AmountPrivacy.hidden = true

        val typed = listOf("1", "2", "3", "4", ".", "5").fold("") { amount, key ->
            formatInputAmount(currency = "EUR", amount = amount, newSymbol = key) ?: amount
        }

        typed shouldBe "1,234.5"
        typed.amountToDoubleOrNull() shouldBe 1_234.5
        // The saved amount the keypad opens with is read back as it was.
        (-0.55).formatAlways("EUR").amountToDoubleOrNull() shouldBe -0.55
    }

    @Test
    fun `shares and counts stay as they are`() {
        AmountPrivacy.hidden = true

        12.34.formatDecimals(1) shouldBe "12.3"
        formatGainPercent(gain = 62.0, invested = 1_000.0) shouldBe "+6.2%"
        formatInt(12_345) shouldBe "12,345"
    }

    @Test
    fun `what writes an amount is told when amounts are hidden or written otherwise, so it's written again`() {
        // given: what a composition reads as it draws an amount
        val read = mutableSetOf<Any>()
        val snapshot = Snapshot.takeSnapshot(readObserver = read::add)

        // when
        snapshot.enter { amountAndCode(1_234.5, "EUR", shorten = true) }
        snapshot.dispose()

        // then: whether amounts are hidden, and the number format
        read.size shouldBe 2
    }
}
