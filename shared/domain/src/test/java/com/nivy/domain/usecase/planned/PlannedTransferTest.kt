package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.PositiveDouble
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** What a planned transfer into another currency brings, as the rate, or its account's currency, changes. */
class PlannedTransferTest : PlanTest() {
    @Test
    fun `once its accounts are in one currency, one to come brings what leaves, and one made keeps what it brought`() =
        runTest {
            // given: planned and paid at 1.25
            rate("USD", perEuro = 1.25)
            val savings = account("Savings", currency = "USD")
            val saving = transferPlan(to = savings)
            saving.pay("2026-11-01")

            // when: it was in euros all along
            correctCurrency(savings, "EUR")

            // then
            saving.payments().map { it.brings() } shouldBe listOf(20.0, 20.0)
            saving.paid().single().brings() shouldBe 25.0

            // when
            saving.pay("2026-12-01")

            // then
            saving.paid().last().brings() shouldBe 20.0
        }

    @Test
    fun `without a rate it stays due, and it's paid once there's one`() = runTest {
        // given
        val saving = transferPlan(to = account("Savings", currency = "USD"))
        val planned = saving.payments()

        // when
        shouldThrow<NoTransferExchangeRate> { saving.pay("2026-11-01") }

        // then: its plan is as it was too
        saving.payments() shouldBe planned
        saving.paid() shouldBe emptyList()

        // when
        rate("USD", perEuro = 1.25)
        saving.pay("2026-11-01")

        // then
        saving.paid().single().brings() shouldBe 25.0
        saving.payments() shouldBe planned.drop(1)

        // when
        undo()

        // then
        saving.payments() shouldBe planned
        saving.paid() shouldBe emptyList()
    }

    @Test
    fun `without a rate, one is paid with what its page says it brings`() = runTest {
        // given
        val saving = transferPlan(to = account("Savings", currency = "USD"))
        val planned = saving.payments()

        // when
        pay(planned.first(), brings = PositiveDouble.unsafe(30.0))

        // then
        saving.paid().single().brings() shouldBe 30.0

        // when
        undo()

        // then
        saving.payments() shouldBe planned
    }

    @Test
    fun `an automatic one waits for a rate, and the others are added meanwhile`() = runTest {
        // given: one between two currencies and one in euros
        val abroad = transferPlan(to = account("Savings", currency = "USD")).automatic()
        val atHome = transferPlan(to = account("Broker")).automatic()

        // when
        opens()

        // then
        abroad.paid() shouldBe emptyList()
        abroad.unpaid() shouldBe Dates.map(::at)
        atHome.paid().map { it.time } shouldBe listOf(at("2026-11-01"))

        // when: the app opens with rates, twice
        rate("USD", perEuro = 1.25)
        opens()
        opens()

        // then: once, on its due day
        abroad.paid().map { it.time to it.brings() } shouldBe listOf(at("2026-11-01") to 25.0)
        abroad.unpaid() shouldBe Dates.drop(1).map(::at)

        // when: taken back, it waits for a tap
        undo()
        opens()

        // then
        abroad.paid() shouldBe emptyList()
        abroad.unpaid() shouldBe Dates.map(::at)
    }

    // 20 euros a month from November to January.
    private suspend fun transferPlan(to: Account) = plan(from = Dates.first(), to = "2027-01-15")
        .edited { copy(type = TransactionType.TRANSFER, toAccount = to.id) }

    private suspend fun PlannedPaymentRule.automatic() = edited { copy(automatic = true) }

    private fun Transaction.brings() = (this as Transfer).toValue.amount.value

    private companion object {
        val Dates = listOf("2026-11-01", "2026-12-01", "2027-01-01")
    }
}
