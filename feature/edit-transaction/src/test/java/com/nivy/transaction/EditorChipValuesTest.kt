package com.nivy.transaction

import com.nivy.base.model.TransactionType
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Before
import org.junit.Test
import java.util.Locale

class EditorChipValuesTest {
    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `an account without credit cards has no card chip`() {
        SampleExpense.cardChoice() shouldBe null
    }

    @Test
    fun `the card chip shows the card chosen and when it charges`() {
        val paid = SampleExpense.copy(
            creditCards = persistentListOf(SampleVisa),
            creditCard = SampleVisa,
            chargeDate = SampleCharge,
            canMoveChargeEarlier = true,
        )

        paid.cardChoice() shouldBe CardChoiceShown(
            cards = persistentListOf(SampleVisa),
            selected = SampleVisa,
            chargeDate = SampleCharge,
            canMoveEarlier = true,
        )
    }

    @Test
    fun `a transfer between two currencies shows one of its own in the other's`() {
        SampleTransfer.rateLabel() shouldBe "1 EUR = 1.08 USD"
    }

    @Test
    fun `a rate not known yet shows as a question mark`() {
        val unknown = SampleTransfer.copy(
            customExchangeRateState = SampleTransfer.customExchangeRateState.copy(exchangeRate = null),
        )

        unknown.rateLabel() shouldBe "1 EUR = ? USD"
    }

    @Test
    fun `a transfer in one currency, or what isn't a transfer, has no rate`() {
        val oneCurrency = SampleTransfer.copy(
            customExchangeRateState = SampleTransfer.customExchangeRateState.copy(showCard = false),
        )

        oneCurrency.rateLabel() shouldBe null
        SampleTransfer.copy(transactionType = TransactionType.EXPENSE).rateLabel() shouldBe null
    }

    @Test
    fun `the date shows unless it's a payment to come`() {
        SampleExpense.showsDate shouldBe true
        SampleExpense.copy(dateTime = null).showsDate shouldBe true
        SampleExpense.copy(dateTime = null, dueDate = SampleDue).showsDate shouldBe false
        SampleExpense.copy(dueDate = SampleDue).showsDate shouldBe true
    }

    @Test
    fun `only a transaction without a date that isn't planned can be planned instead`() {
        SampleExpense.copy(dateTime = null).canBecomePlanned shouldBe true
        SampleExpense.canBecomePlanned shouldBe false
        SampleExpense.copy(dateTime = null, dueDate = SampleDue).canBecomePlanned shouldBe false
    }
}
