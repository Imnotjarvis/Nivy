package com.nivy.simulator.item

import com.nivy.simulator.SimulatorSample
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * What the item's sheet writes while the app hides its amounts: the first car's loan, 15,900 EUR with
 * 4,900 down, over 60 payments at 6.45%, and its fuel, 60 EUR a month.
 */
class SheetAmountsTest {
    private val loan = ItemDraft.of(SimulatorSample.Items.first())
    private val fuel = ItemDraft.of(SimulatorSample.Items[2])

    @Before
    fun hideAmounts() {
        Locale.setDefault(Locale.US)
        AmountPrivacy.hidden = true
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `an item opened as it was saved hides its amounts, and what comes from them`() {
        with(amounts(loan)) {
            of(Field.Price) shouldBe "**** EUR"
            number(Field.DownPayment) shouldBe "****"
            worked(11_000.0, BorrowedFrom) shouldBe "**** EUR"
            workedNumber(218.47, MonthlyFrom) shouldBe "****"
            worked(526.0, CostsFrom) shouldBe "**** EUR"
            worked(18_324.2, TotalFrom) shouldBe "**** EUR"
            // Nothing in it to hide.
            of(Field.FinalPayment) shouldBe "0.00 EUR"
        }
    }

    @Test
    fun `an amount typed shows with what comes from it, and the others stay hidden`() {
        with(amounts(loan.copy(price = 16_500.0))) {
            of(Field.Price) shouldBe "16,500.00 EUR"
            of(Field.DownPayment) shouldBe "**** EUR"
            of(Field.StartCosts) shouldBe "**** EUR"
            worked(11_600.0, BorrowedFrom) shouldBe "11,600.00 EUR"
            workedNumber(230.19, MonthlyFrom) shouldBe "230.19"
            worked(1_901.4, PaymentFrom) shouldBe "1,901.40 EUR"
            worked(19_000.0, TotalFrom) shouldBe "19,000.00 EUR"
            // The price is no part of the costs.
            worked(526.0, CostsFrom) shouldBe "**** EUR"
        }
    }

    @Test
    fun `the number of payments or the rate typed shows what a month comes to, not what's borrowed`() {
        listOf(loan.copy(payments = 48), loan.copy(rate = 0.05)).forEach { draft ->
            with(amounts(draft)) {
                workedNumber(264.2, MonthlyFrom) shouldBe "264.20"
                worked(11_000.0, BorrowedFrom) shouldBe "**** EUR"
                of(Field.Price) shouldBe "**** EUR"
            }
        }
    }

    @Test
    fun `the payment the saved loan makes stays hidden when it's asked to be typed, and another shows`() {
        // given
        val asked = loan.typingPayment()

        // then
        amounts(asked).of(Field.Payment) shouldBe "**** EUR"
        amounts(asked).workedNumber(218.47, MonthlyFrom) shouldBe "****"
        amounts(asked.copy(payment = 230.0)).of(Field.Payment) shouldBe "230.00 EUR"
        amounts(asked.copy(payment = 230.0)).workedNumber(233.5, MonthlyFrom) shouldBe "233.50"
        // The rate it goes back to is the saved one, to its two decimals, whatever its currency has.
        listOf("EUR", "BTC").forEach { currency ->
            SheetAmounts(asked.typingRate(), loan, currency).workedNumber(218.47, MonthlyFrom) shouldBe "****"
        }
    }

    @Test
    fun `how often a saved amount repeats doesn't show it`() {
        val yearly = fuel.copy(every = 12)

        amounts(yearly, fuel).number(Field.Amount) shouldBe "****"
        amounts(yearly, fuel).workedNumber(5.0, setOf(Field.Amount)) shouldBe "****"
        amounts(yearly.copy(amount = 90.0), fuel).workedNumber(7.5, setOf(Field.Amount)) shouldBe "7.50"
    }

    @Test
    fun `an amount closed as its pad rounds it is still the saved one`() {
        // given an amount with more decimals than its pad has
        val saved = fuel.copy(amount = 60.4567)

        // then
        amounts(saved.copy(amount = 60.46), saved).of(Field.Amount) shouldBe "**** EUR"
        amounts(saved.copy(amount = 60.47), saved).of(Field.Amount) shouldBe "60.47 EUR"
    }

    @Test
    fun `a new item shows all of its amounts`() {
        with(SheetAmounts(loan.copy(id = null), saved = null, currency = "EUR")) {
            of(Field.Price) shouldBe "15,900.00 EUR"
            workedNumber(218.47, MonthlyFrom) shouldBe "218.47"
        }
    }

    @Test
    fun `while the app shows its amounts, the sheet does too`() {
        AmountPrivacy.hidden = false

        with(amounts(loan)) {
            of(Field.Price) shouldBe "15,900.00 EUR"
            worked(11_000.0, BorrowedFrom) shouldBe "11,000.00 EUR"
        }
    }

    private fun amounts(draft: ItemDraft, saved: ItemDraft = loan) = SheetAmounts(draft, saved, currency = "EUR")
}
