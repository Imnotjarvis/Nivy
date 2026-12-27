package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.Locale

class TransactionRowValuesTest {
    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a transfer between two currencies shows one of its own in the other's`() {
        HolidayMoney.rateLabel() shouldBe "1\u00A0EUR =\u00A01.08\u00A0USD"
    }

    @Test
    fun `a rate has the digits that tell it, however small, and no more towards a crypto`() {
        rateRow("JPY", "EUR", 0.0061) shouldBe "1 JPY = 0.0061 EUR"
        rateRow("VND", "EUR", 0.0000331267) shouldBe "1 VND = 0.000033127 EUR"
        rateRow("BTC", "USDT", 95_000.0) shouldBe "1 BTC = 95,000.00 USDT"
    }

    @Test
    fun `a rate not known yet shows as a question mark`() {
        WithoutRate.rateLabel() shouldBe "1\u00A0EUR =\u00A0?\u00A0USD"
    }

    @Test
    fun `a transfer in one currency, or what isn't a transfer, has no rate`() {
        InOneCurrency.rateLabel() shouldBe null
        HolidayMoney.copy(transactionType = TransactionType.EXPENSE).rateLabel() shouldBe null
    }

    @Test
    fun `a transfer between two currencies shows what the other account receives, of what's typed once it is`() {
        HolidayMoney.receivedLabel(typed = null, hidden = false) shouldBe "108.00 USD"
        HolidayMoney.receivedLabel(typed = 50.0, hidden = false) shouldBe "54.00 USD"
        HolidayMoney.receivedLabel(typed = 0.0, hidden = false) shouldBe "0.00 USD"
    }

    @Test
    fun `without a rate, or a second currency, what the other account receives doesn't show`() {
        WithoutRate.receivedLabel(typed = null, hidden = false) shouldBe null
        WithoutRate.receivedLabel(typed = 50.0, hidden = false) shouldBe null
        InOneCurrency.receivedLabel(typed = 50.0, hidden = false) shouldBe null
        HolidayMoney.copy(transactionType = TransactionType.EXPENSE)
            .receivedLabel(typed = 50.0, hidden = false) shouldBe null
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

    @Test
    fun `an amount is of its type's kind, but for one that tells a balance too`() {
        SampleExpense.amountKind shouldBe AmountKind.Spending
        HolidayMoney.amountKind shouldBe AmountKind.Spending
        Income.amountKind shouldBe AmountKind.Income
        LoanRecord.amountKind shouldBe AmountKind.Spending

        Income.copy(initialTitle = "Adjust balance").amountKind shouldBe AmountKind.Mixed
        Income.copy(displayLoanHelper = EditTransactionDisplayLoan(isLoan = true)).amountKind shouldBe
            AmountKind.Mixed
    }

    @Test
    fun `until it's read, an amount can be of any kind`() {
        SampleExpense.copy(loaded = false).amountKind shouldBe AmountKind.Mixed
    }

    // What the row of a transfer from one currency to another reads at a rate.
    private fun rateRow(from: String, to: String, rate: Double) = HolidayMoney.copy(
        currency = from,
        customExchangeRateState = HolidayMoney.customExchangeRateState.copy(
            fromCurrencyCode = from,
            toCurrencyCode = to,
            exchangeRate = rate,
        ),
    ).rateLabel()?.replace('\u00A0', ' ')

    private companion object {
        // As the rate is still read, and with no rate between the two.
        val WithoutRate = HolidayMoney.copy(
            customExchangeRateState = HolidayMoney.customExchangeRateState.copy(
                exchangeRate = null,
                convertedAmount = null,
            ),
        )
        val InOneCurrency = HolidayMoney.copy(
            customExchangeRateState = HolidayMoney.customExchangeRateState.copy(showCard = false),
        )
    }
}
