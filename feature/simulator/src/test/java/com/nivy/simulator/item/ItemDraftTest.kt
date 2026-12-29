package com.nivy.simulator.item

import arrow.core.left
import com.nivy.simulator.SimulatorSample
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

class ItemDraftTest {
    private val draft = SimulatorSample.draft()

    @Test
    fun `a new item needs a name and an amount above nothing`() {
        draft.name().shouldBeNull()
        draft.kind().shouldBeNull()

        val tyres = draft.copy(title = "  Winter tyres ", amount = 420.0)

        tyres.name()?.value shouldBe "Winter tyres"
        tyres.kind().shouldNotBeNull()
    }

    @Test
    fun `a repeating amount can't end before it starts`() {
        val insurance = draft.copy(type = ItemType.Repeating, title = "Car insurance", amount = 480.0, every = 12)

        insurance.copy(until = YearMonth.of(2027, 2)).kind().shouldBeNull()
        insurance.copy(until = YearMonth.of(2027, 3)).kind().shouldNotBeNull()
    }

    @Test
    fun `a financing must leave something to pay back each month`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first())

        loan.kind().shouldNotBeNull()
        loan.copy(downPayment = 15_900.0).kind().shouldBeNull()
        loan.copy(downPayment = 9_400.0, finalPayment = 6_500.0).kind().shouldBeNull()
        loan.copy(payments = 0).kind().shouldBeNull()
    }

    @Test
    fun `each kind of item reads back as it was saved`() {
        SimulatorSample.Items.forEach { item ->
            val read = ItemDraft.of(item)

            read.kind() shouldBe item.kind
            read.name() shouldBe item.title
            read.on shouldBe item.on
            read.id shouldBe item.id
        }
    }

    @Test
    fun `typing the payment starts from the one the rate makes, and works the same rate out`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first())

        val typed = loan.typingPayment()

        // 11,000 borrowed over 60 payments at 6.45%
        typed.payment shouldBe 214.97
        typed.workedRate.shouldNotBeNull() shouldBe (0.0645 plusOrMinus 0.0001)
    }

    @Test
    fun `typing the payment of a loan at no interest keeps it at 0 percent`() {
        // given a phone at the rate a new financing starts with
        val phone = draft.copy(type = ItemType.Financing, title = "Phone", price = 1_200.0, payments = 12)

        // when
        val typed = phone.typingPayment()

        // then
        typed.payment shouldBe 100.0
        typed.kind() shouldBe phone.kind()
    }

    @Test
    fun `typing the rate again keeps the one the payment works out to`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first()).copy(payment = 230.0)

        val typed = loan.typingRate()

        typed.payment.shouldBeNull()
        typed.rate shouldBe loan.workedRate
        typed.rate shouldBe (0.0931 plusOrMinus 0.0001)
    }

    @Test
    fun `a payment too low to pay the loan back has no rate, nor has one higher than any rate asks`() {
        // given 11,000 borrowed over 60 payments
        val loan = ItemDraft.of(SimulatorSample.Items.first())

        listOf(150.0 to NoRate.PaymentTooLow, 20_000.0 to NoRate.PaymentTooHigh).forEach { (payment, why) ->
            val typed = loan.copy(payment = payment)

            typed.rateOf(payment) shouldBe why.left()
            typed.workedRate.shouldBeNull()
            typed.kind().shouldBeNull()
        }
    }

    @Test
    fun `a payment that only just pays the loan back has a rate of 0, and a cent less is too low`() {
        // given 11,000 over 60 payments, 183.33 each to the cent, which come to 20 cents less
        val loan = ItemDraft.of(SimulatorSample.Items.first())

        loan.rateOf(183.33).getOrNull() shouldBe 0.0
        loan.rateOf(183.32) shouldBe NoRate.PaymentTooLow.left()
        // With a final payment, 4,500 are left for the 60, 75 each.
        loan.copy(finalPayment = 6_500.0).rateOf(75.0).getOrNull() shouldBe 0.0
        loan.copy(finalPayment = 6_500.0).rateOf(74.99) shouldBe NoRate.PaymentTooLow.left()
    }

    @Test
    fun `without a price, something to borrow or a payment, that's why there's no rate, in this order`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first())
        val noPrice = loan.copy(price = 0.0, downPayment = 0.0)

        // No payment pays back nothing, at a rate of 0: it isn't one.
        noPrice.rateOf(0.0) shouldBe NoRate.NoPrice.left()
        noPrice.rateOf(250.0) shouldBe NoRate.NoPrice.left()
        noPrice.copy(downPayment = 4_900.0).rateOf(250.0) shouldBe NoRate.NoPrice.left()
        // The down payment is the price, or more.
        loan.copy(downPayment = 15_900.0).rateOf(0.0) shouldBe NoRate.NothingToBorrow.left()
        loan.copy(downPayment = 16_000.0).rateOf(250.0) shouldBe NoRate.NothingToBorrow.left()
        loan.rateOf(0.0) shouldBe NoRate.NoPayment.left()
    }

    @Test
    fun `typing the rate again before there's a price keeps the rate there was`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first()).copy(price = 0.0, downPayment = 0.0)

        loan.typingPayment().typingRate() shouldBe loan
    }
}
