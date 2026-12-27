package com.nivy.wallet.ui.component

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The amounts the stats screens write rounder than the app's formatters do, as they show and hidden. */
class StatsAmountsTest {
    private val locale = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(locale)
    }

    @Test
    fun `a whole amount and a forecast's are hidden with the others, their minus kept`() {
        val amounts = listOf(8_449.6, -8_449.6, 0.0)
        amounts.map(::wholeAmount) shouldBe listOf("8,450", "-8,450", "0")
        amounts.map(::approxAmount) shouldBe listOf("8,450", "-8,450", "0")

        AmountPrivacy.hidden = true

        amounts.map(::wholeAmount) shouldBe listOf("****", "-****", "****")
        amounts.map(::approxAmount) shouldBe listOf("****", "-****", "****")
    }

    @Test
    fun `they hide by their kind, without their minus where that would tell another amount`() {
        // given
        val kinds = listOf(AmountKind.Balance, AmountKind.Spending, AmountKind.Flow)
        AmountPrivacy.hidden = true

        // when
        AmountPrivacy.groups = setOf(AmountGroup.SPENDING)

        // then
        kinds.map { wholeAmount(-8_449.6, it) } shouldBe listOf("-8,450", "-****", "****")
        kinds.map { approxAmount(-8_449.6, it) } shouldBe listOf("-8,450", "-****", "****")
        wholeAmount(-8_449.6) shouldBe "****"
        approxAmount(-8_449.6) shouldBe "****"
    }

    @Test
    fun `a size band's edge stays while amounts are hidden`() {
        AmountPrivacy.hidden = true

        listOf(5.0, 1_000.0, 12.5).map(::wholeOrCents) shouldBe listOf("5", "1,000", "12.50")
    }

    @Test
    fun `they have the separators chosen, whatever the phone's language`() {
        // given
        val amounts = listOf(8_449.6, -1_234_567.0)
        val edges = listOf(1_000.0, 1_250.5)

        // when: a comma on a phone in English
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // then
        amounts.map(::wholeAmount) shouldBe listOf("8.450", "-1.234.567")
        amounts.map(::approxAmount) shouldBe listOf("8.450", "-1.234.570")
        edges.map(::wholeOrCents) shouldBe listOf("1.000", "1.250,50")

        // when: a point on phones in other languages
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // then
        listOf("it-IT", "sv-SE", "ar-EG").forEach { language ->
            Locale.setDefault(Locale.forLanguageTag(language))
            amounts.map(::wholeAmount) shouldBe listOf("8,450", "-1,234,567")
            amounts.map(::approxAmount) shouldBe listOf("8,450", "-1,234,570")
            edges.map(::wholeOrCents) shouldBe listOf("1,000", "1,250.50")
        }
    }

    @Test
    fun `an amount that rounds to nothing has no minus`() {
        wholeAmount(-0.4) shouldBe "0"
        approxAmount(-0.4) shouldBe "0"
        wholeOrCents(-0.004) shouldBe "0.00"
    }
}
