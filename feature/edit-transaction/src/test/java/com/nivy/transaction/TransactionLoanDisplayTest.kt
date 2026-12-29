package com.nivy.transaction

import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.LoanId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.LoanRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewLoan
import com.nivy.wallet.ui.previewLoanRecord
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What the editor knows of a transaction's loan: whether it's a payment, and which currencies are in it. */
class TransactionLoanDisplayTest {
    private val pounds = previewAccount("Pounds", Palette.Blue, currency = "GBP")
    private val dollars = previewAccount("Dollars", Palette.Green, currency = "USD")
    private val loan = previewLoan("Car", amount = 1_000.0, color = Palette.Blue, type = LoanType.BORROW)
        .copy(account = pounds.id)

    private val loanRepository = mockk<LoanRepository> {
        coEvery { findById(any()) } returns null
        coEvery { findById(loan.id) } returns loan
        coEvery { findRecordsByLoanId(loan.id) } returns listOf(paidFrom(dollars), paidFrom(dollars), paidFrom(null))
    }
    private val loanTransactions = mockk<LoanTransactionsUseCase> {
        coEvery { currencyOf(null) } returns AssetCode.unsafe("EUR")
        coEvery { currencyOf(pounds.id) } returns pounds.asset
        coEvery { currencyOf(dollars.id) } returns dollars.asset
    }
    private val display = TransactionLoanDisplay(loanRepository, loanTransactions)

    @Test
    fun `a loan's transaction has its currency and its payments', and says whether it's a payment`() = runTest {
        val loansOwn = display.getDisplayLoanHelper(transaction(loan.id))
        loansOwn.isLoan shouldBe true
        loansOwn.isLoanRecord shouldBe false
        loansOwn.loanName shouldBe "Car"
        loansOwn.currency shouldBe "GBP"
        loansOwn.paymentCurrencies shouldBe setOf("USD", "EUR")

        display.getDisplayLoanHelper(transaction(loan.id, record = UUID.randomUUID())) shouldBe
            loansOwn.copy(isLoanRecord = true)
    }

    @Test
    fun `a transaction of no loan, or of one deleted since, has none`() = runTest {
        display.getDisplayLoanHelper(transaction(loan = null)) shouldBe EditTransactionDisplayLoan()
        display.getDisplayLoanHelper(transaction(LoanId(UUID.randomUUID()))) shouldBe EditTransactionDisplayLoan()
    }

    private fun paidFrom(account: Account?) = previewLoanRecord(
        amount = 100.0,
        dateTime = Instant.parse("2026-11-07T12:00:00Z"),
        type = LoanRecordType.DECREASE,
    ).copy(account = account?.id)

    private fun transaction(loan: LoanId?, record: UUID? = null) = TransactionDraft(
        accountId = pounds.id.value,
        type = TransactionType.EXPENSE,
        amount = 1_000.0,
        loanId = loan?.value,
        loanRecordId = record,
    )
}
