package com.nivy.simulator.item

import com.nivy.base.model.AmountGroup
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
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `an item opened as it was saved hides its amounts, and what comes from them`() {
        with(amounts(loan)) {
            of(Field.Price) shouldBe "**** EUR"
            number(Field.DownPayment) shouldBe "****"
            worked(11_000.0, BorrowedFrom) shouldBe "**** EUR"
            workedNumber(218.47, monthlyFrom) shouldBe "****"
            worked(526.0, CostsFrom) shouldBe "**** EUR"
            worked(18_324.2, TotalFrom) shouldBe "**** EUR"
            // Nothing in it to hide.
            of(Field.FinalPayment) shouldBe "0.00 EUR"
        }
    }

    @Test
    fun `an amount typed shows, and what comes from it stays hidden while it would tell another`() {
        with(amounts(loan.copy(price = 16_500.0))) {
            of(Field.Price) shouldBe "16,500.00 EUR"
            of(Field.DownPayment) shouldBe "**** EUR"
            of(Field.StartCosts) shouldBe "**** EUR"
            // Less the price, it's the down payment.
            worked(11_600.0, BorrowedFrom) shouldBe "**** EUR"
            workedNumber(230.19, monthlyFrom) shouldBe "****"
            worked(1_901.4, InterestFrom) shouldBe "**** EUR"
            worked(19_000.0, TotalFrom) shouldBe "**** EUR"
        }
    }

    @Test
    fun `what comes from amounts all typed shows`() {
        // given what each payment costs, still as it was saved
        val typed = loan.copy(price = 16_500.0, downPayment = 5_000.0)

        // then
        with(amounts(typed)) {
            worked(11_500.0, BorrowedFrom) shouldBe "11,500.00 EUR"
            worked(1_885.0, InterestFrom) shouldBe "1,885.00 EUR"
            workedNumber(228.25, monthlyFrom) shouldBe "****"
            worked(526.0, CostsFrom) shouldBe "**** EUR"
        }
        // when nothing is hidden any more
        with(amounts(typed.copy(startCosts = 300.0, paymentCost = 0.0))) {
            workedNumber(224.75, monthlyFrom) shouldBe "224.75"
            worked(300.0, CostsFrom) shouldBe "300.00 EUR"
            worked(13_685.0, TotalFrom) shouldBe "13,685.00 EUR"
        }
    }

    @Test
    fun `the number of payments or the rate typed shows no amount`() {
        listOf(loan.copy(payments = 48), loan.copy(rate = 0.05)).forEach { draft ->
            with(amounts(draft)) {
                workedNumber(264.2, monthlyFrom) shouldBe "****"
                worked(1_454.8, InterestFrom) shouldBe "**** EUR"
                worked(484.0, CostsFrom) shouldBe "**** EUR"
                worked(11_000.0, BorrowedFrom) shouldBe "**** EUR"
                of(Field.Price) shouldBe "**** EUR"
            }
        }
    }

    @Test
    fun `the payment worked out stays hidden when it's asked to be typed, and another shows`() {
        // given the saved loan, and one with another rate or price, whose payment nobody typed either
        listOf(loan, loan.copy(rate = 0.05), loan.copy(price = 16_500.0)).forEach { draft ->
            val asked = amounts(draft).typingPayment()

            // then
            with(amounts(asked)) {
                of(Field.Payment) shouldBe "**** EUR"
                workedNumber(218.47, monthlyFrom) shouldBe "****"
            }
            // also once the number of payments is typed
            amounts(asked.copy(payments = 48)).of(Field.Payment) shouldBe "**** EUR"
            with(amounts(asked.copy(payment = 230.0, paymentCost = 0.0))) {
                of(Field.Payment) shouldBe "230.00 EUR"
                workedNumber(230.0, monthlyFrom) shouldBe "230.00"
                // Less what's paid back in all, it's what's borrowed.
                worked(2_800.0, InterestFrom) shouldBe "**** EUR"
            }
            with(amounts(asked.typingRate())) { workedNumber(218.47, monthlyFrom) shouldBe "****" }
        }
    }

    @Test
    fun `the payment worked out from typed amounts alone still shows when it's asked to be typed`() {
        // given
        val typed = loan.copy(price = 16_500.0, downPayment = 5_000.0, finalPayment = 0.0, paymentCost = 0.0)

        // then
        with(amounts(amounts(typed).typingPayment())) {
            workedNumber(230.0, monthlyFrom) shouldBe "230.00"
            worked(2_800.0, InterestFrom) shouldBe "2,800.00 EUR"
        }
        // while the saved price is hidden, it would tell it
        with(amounts(amounts(typed.copy(price = loan.price)).typingPayment())) {
            of(Field.Payment) shouldBe "**** EUR"
            workedNumber(230.0, monthlyFrom) shouldBe "****"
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
    fun `the share of the income going out hides once the amount beside it shows, or only some are hidden`() {
        val new = SheetAmounts(fuel.copy(id = null), saved = null, currency = "EUR")

        // then
        amounts(fuel, fuel).share(0.93) shouldBe "93%"
        amounts(fuel.copy(every = 12), fuel).share(0.93) shouldBe "93%"
        amounts(fuel.copy(amount = 90.0), fuel).share(0.93) shouldBe "****"
        new.share(0.93) shouldBe "****"

        // when
        AmountPrivacy.groups = setOf(AmountGroup.INCOME)

        // then
        amounts(fuel, fuel).share(0.93) shouldBe "****"

        // when
        AmountPrivacy.hidden = false

        // then
        new.share(0.93) shouldBe "93%"
    }

    @Test
    fun `a new item shows all of its amounts`() {
        with(SheetAmounts(loan.copy(id = null), saved = null, currency = "EUR")) {
            of(Field.Price) shouldBe "15,900.00 EUR"
            workedNumber(218.47, monthlyFrom) shouldBe "218.47"
            with(SheetAmounts(loan.copy(id = null).typingPayment(), saved = null, currency = "EUR")) {
                of(Field.Payment) shouldBe "214.97 EUR"
            }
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
