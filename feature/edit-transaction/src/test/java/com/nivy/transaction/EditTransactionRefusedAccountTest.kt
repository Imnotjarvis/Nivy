package com.nivy.transaction

import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.ui.R
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** A loan's transaction moved to an account with no rate to the loan's currency: it's back where it was. */
class EditTransactionRefusedAccountTest : EditTransactionViewModelFixture() {

    @Test
    fun `an account refused for want of a rate to the loan's currency isn't kept, so later changes are saved`() {
        // given: paid with a card, and moved a month later
        val payment = lunch().run {
            copy(
                account = bank.id,
                time = Instant.parse("2027-01-15T12:00:00Z"),
                metadata = metadata.copy(
                    loanId = UUID.randomUUID(),
                    purchaseDateTime = time,
                    chargeShift = 1,
                    creditCard = visa.id,
                ),
            )
        }
        coEvery { loanTransactionsUseCase.updateFromTransaction(match { it.getFromAccount() == dollars.id }) } throws
            NoLoanExchangeRate(listOf(Usd))
        open(payment)
        var before: EditTransactionViewState? = null
        viewModel.runTest { before = this }

        // when
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(dollars, creditCard = null))) {
            // then
            this shouldBe before?.copy(hasChanges = true)
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
        // Nor does the next new transaction start on it.
        coVerify(exactly = 0) { appPreferences.setLastSelectedAccountId(any()) }

        // when
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnTitleChanged("Dinner"))) {}

        // then
        saved() shouldBe payment.copy(title = NotBlankTrimmedString.unsafe("Dinner"))
    }

    @Test
    fun `a loan's transfer back on its account has the rate it was made at`() {
        // given: 25 EUR that brought 75 USD, not the market's 50
        val gbp = AssetCode.unsafe("GBP")
        val pounds = account("Pounds", gbp)
        coEvery { accountRepository.findById(pounds.id) } returns pounds
        coEvery { accountRepository.findAll() } returns listOf(bank, dollars, pounds)
        val transfer = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse("2026-11-10T12:00:00Z"),
            settled = true,
            metadata = lunch().metadata.copy(loanId = UUID.randomUUID()),
            fromAccount = bank.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(25.0), Eur),
            toAccount = dollars.id,
            toValue = PositiveValue(PositiveDouble.unsafe(75.0), Usd),
        )
        coEvery { loanTransactionsUseCase.updateFromTransaction(match { it.getFromAccount() == pounds.id }) } throws
            NoLoanExchangeRate(listOf(gbp))
        open(transfer)

        // when
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(pounds, creditCard = null))) {
            // then
            account shouldBe bank
            currency shouldBe "EUR"
            customExchangeRateState.fromCurrencyCode shouldBe "EUR"
            customExchangeRateState.exchangeRate shouldBe 3.0
            customExchangeRateState.convertedAmount shouldBe 75.0
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "GBP") }
    }

    @Test
    fun `an account picked while the one before it is refused stays`() {
        // given: it's refused once this completes
        val refused = CompletableDeferred<Unit>()
        val payment = lunch().run { copy(metadata = metadata.copy(loanId = UUID.randomUUID())) }
        coEvery {
            loanTransactionsUseCase.updateFromTransaction(match { it.getFromAccount() == dollars.id })
        } coAnswers {
            refused.await()
            throw NoLoanExchangeRate(listOf(Usd))
        }
        open(payment)
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(dollars, creditCard = null))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, creditCard = null))
        refused.complete(Unit)

        // then
        viewModel.runTest { account shouldBe bank }
        saved() shouldBe payment.copy(account = bank.id)
        coVerify(exactly = 1) { appPreferences.setLastSelectedAccountId(any()) }
        coVerify(exactly = 1) { appPreferences.setLastSelectedAccountId(bank.id.value.toString()) }
    }

    @Test
    fun `a title typed while an account is being refused is saved, on the account it's back on`() {
        // given: it's refused once this completes
        val refused = CompletableDeferred<Unit>()
        val payment = lunch().run { copy(metadata = metadata.copy(loanId = UUID.randomUUID())) }
        coEvery {
            loanTransactionsUseCase.updateFromTransaction(match { it.getFromAccount() == dollars.id })
        } coAnswers {
            refused.await()
            throw NoLoanExchangeRate(listOf(Usd))
        }
        open(payment)
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(dollars, creditCard = null))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Dinner"))
        refused.complete(Unit)

        // then: it's said once
        saved() shouldBe payment.copy(title = NotBlankTrimmedString.unsafe("Dinner"))
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
    }
}
