package com.nivy.transaction

import arrow.core.None
import arrow.core.Some
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class RateCardTest {
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        // 1 EUR = 2 USD
        coEvery { convert(any<PositiveValue>(), Usd) } answers {
            Some(PositiveValue(PositiveDouble.unsafe(firstArg<PositiveValue>().amount.value * 2.0), Usd))
        }
    }
    private val card = RateCard(TransferExchangeRate(exchangeUseCase))

    @Test
    fun `a new transfer opened on its destination shows the market rate`() = runTest {
        card.show(transfer(amount = 0.0, toAmount = 0.0), account = Bank, toAccount = Dollars, currency = "EUR")

        card.state.showCard shouldBe true
        card.state.exchangeRate shouldBe 2.0
    }

    @Test
    fun `a transfer with its amounts shows the rate between them`() = runTest {
        card.show(transfer(amount = 100.0, toAmount = 230.0), account = Bank, toAccount = Dollars, currency = "EUR")

        card.state.exchangeRate shouldBe 2.3
        card.state.convertedAmount shouldBe 230.0
    }

    @Test
    fun `a transfer to come shows the day's rate, and what arrives by it`() = runTest {
        // given: planned at 1.10
        val due = transfer(amount = 100.0, toAmount = 110.0).copy(dueDate = Instant.EPOCH)

        // when
        card.show(due, account = Bank, toAccount = Dollars, currency = "EUR")

        // then
        card.state.exchangeRate shouldBe 2.0
        card.state.convertedAmount shouldBe 200.0
        card.state.needsRateToPay shouldBe false
    }

    @Test
    fun `without the day's rate, a transfer to come shows the one it was planned at`() = runTest {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        val due = transfer(amount = 100.0, toAmount = 125.0).copy(dueDate = Instant.EPOCH)

        // when
        card.show(due, account = Bank, toAccount = Dollars, currency = "EUR")

        // then: it needs one to be paid
        card.state.exchangeRate shouldBe 1.25
        card.state.convertedAmount shouldBe 125.0
        card.state.needsRateToPay shouldBe true

        // when: another amount leaves
        card.update(from = Bank, to = Dollars, amount = { 200.0 }, exchangeRate = null, resetRate = false)

        // then
        card.state.convertedAmount shouldBe 250.0
        card.state.needsRateToPay shouldBe true

        // when: a rate is typed, the same as it happens
        card.update(from = Bank, to = Dollars, amount = { 200.0 }, exchangeRate = 1.25, resetRate = false)

        // then
        card.state.needsRateToPay shouldBe false
    }

    @Test
    fun `the amount entered is converted at the rate shown`() = runTest {
        card.show(transfer(amount = 0.0, toAmount = 0.0), account = Bank, toAccount = Dollars, currency = "EUR")

        card.update(from = Bank, to = Dollars, amount = { 100.0 }, exchangeRate = null, resetRate = false)

        card.state.exchangeRate shouldBe 2.0
        card.state.convertedAmount shouldBe 200.0
    }

    private fun transfer(amount: Double, toAmount: Double) = TransactionDraft(
        accountId = Bank.id.value,
        type = TransactionType.TRANSFER,
        amount = amount,
        toAccountId = Dollars.id.value,
        toAmount = toAmount,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")
        val Bank = account("Bank", Eur)
        val Dollars = account("Dollars", Usd)

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}
