package com.nivy.simulator.item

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
    fun `a payment too low to pay the loan back has no rate`() {
        val loan = ItemDraft.of(SimulatorSample.Items.first()).copy(payment = 150.0)

        loan.workedRate.shouldBeNull()
        loan.kind().shouldBeNull()
    }
}
