package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.design.system.colors.Palette
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.loans.model.CreateLoanRecordData
import com.nivy.loans.model.EditLoanRecordData
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import java.util.UUID

/**
 * The question before a loan, or a payment of one, moves to an account in another currency: when it's asked,
 * and what it says changes.
 */
class LoanAccountQuestionTest : PageTapTest() {
    private var payment by mutableStateOf<LoanRecordModalData?>(null)
    private var loan by mutableStateOf<LoanModalData?>(null)

    /** The accounts of what the sheets saved. */
    private val saved = mutableListOf<Account?>()

    @Test
    fun `a payment moved to another currency than the loan's counts toward it at today's rate`() {
        // given
        payment = edit(LoanSamples.CarPayment, LoanSamples.Bank)

        // when
        on({ Payment() }, tap("Dollars"), tap("Save"))

        // then
        question() shouldBe "Dollars is in USD, so 400.00\u00A0EUR becomes 400.00\u00A0USD. " +
            "It counts toward the loan at today's rate. The loan's other payments don't change."
        saved.shouldBeEmpty()

        // when
        on({ Payment() }, tap("Dollars"), tap("Save"), tap("Change account"))

        // then
        saved shouldBe listOf(LoanSamples.Dollars)
        words shouldNotContain Question
    }

    @Test
    fun `a payment moved to the loan's own currency needs no rate`() {
        // given
        payment = edit(LoanSamples.CarInDollars, LoanSamples.Dollars)

        // when
        on({ Payment() }, tap("Bank"), tap("Save"))

        // then
        question() shouldBe "Bank is in EUR, so 200.00\u00A0USD becomes 200.00\u00A0EUR. " +
            "The loan's other payments don't change."
    }

    @Test
    fun `it names the amount typed, not the one saved`() {
        // given
        payment = edit(LoanSamples.CarPayment, LoanSamples.Bank)

        // when
        on({ Payment() }, tap("400.00 EUR"), *keys("75"), tap("Enter"), tap("Dollars"), tap("Save"))

        // then
        question().startsWith("Dollars is in USD, so 75.00\u00A0EUR becomes 75.00\u00A0USD.") shouldBe true
    }

    @Test
    fun `it's asked with no account before too, as once that's deleted`() {
        // given: they're in the main currency then
        payment = edit(LoanSamples.CarPayment, account = null)
        loan = edit(LoanSamples.Car, account = null)

        // when
        on({ Payment() }, tap("Dollars"), tap("Save"))

        // then
        words shouldContain Question

        // when
        on({ Loan() }, tap("Dollars"), tap("Save"))

        // then
        words shouldContain Question
        saved.shouldBeEmpty()
    }

    @Test
    fun `another account in the same currency is saved without it`() {
        // given
        payment = edit(LoanSamples.CarPayment, LoanSamples.Bank)
        loan = edit(LoanSamples.Car, LoanSamples.Bank)

        // when
        on({ Payment() }, tap("Cash"), tap("Save"))
        on({ Loan() }, tap("Cash"), tap("Save"))

        // then
        saved shouldBe listOf(Cash, Cash)
        read.none { Question in it } shouldBe true
    }

    @Test
    fun `a new loan and a new payment are added without it`() {
        // given
        payment = edit(payment = null, LoanSamples.Bank)
        loan = edit(loan = null, LoanSamples.Bank)

        // when: the payment starts on the number keys
        on({ Payment() }, *keys("5"), tap("Enter"), tap("Dollars"), tap("Add"))
        on({ Loan() }, tap("0.00 EUR"), *keys("5"), tap("Enter"), type("Car", field = 0), tap("Dollars"), tap("Add"))

        // then
        saved shouldBe listOf(LoanSamples.Dollars, LoanSamples.Dollars)
        read.none { Question in it } shouldBe true
    }

    @Test
    fun `a loan moved to another currency says its payments count at today's rate only when some are in another`() {
        // given
        val becomes = "Dollars is in USD, so 12,000.00\u00A0EUR becomes 12,000.00\u00A0USD."
        loan = edit(LoanSamples.Car, LoanSamples.Bank).copy(paymentCurrencies = persistentSetOf("EUR", "USD"))

        // when
        on({ Loan() }, tap("Dollars"), tap("Save"))

        // then
        question() shouldBe "$becomes Payments in other currencies count toward it at today's rate."

        listOf(persistentSetOf(), persistentSetOf("USD")).forEach { currencies ->
            // given
            loan = edit(LoanSamples.Car, LoanSamples.Bank).copy(paymentCurrencies = currencies)

            // when
            on({ Loan() }, tap("Dollars"), tap("Save"))

            // then
            question() shouldBe becomes
        }
        saved.shouldBeEmpty()

        // when
        on({ Loan() }, tap("Dollars"), tap("Save"), tap("Change account"))

        // then
        saved shouldBe listOf(LoanSamples.Dollars)
        words shouldNotContain Question
    }

    // What the question says, under its title.
    private fun question(): String = words[words.lastIndexOf(Question) + 1]

    private fun edit(payment: LoanRecord?, account: Account?) = LoanRecordModalData(
        loanRecord = payment,
        loanType = LoanType.BORROW,
        baseCurrency = account?.asset?.code ?: "EUR",
        loanAccountCurrencyCode = "EUR",
        selectedAccount = account,
    )

    private fun edit(loan: Loan?, account: Account?) = LoanModalData(
        loan = loan,
        baseCurrency = account?.asset?.code ?: "EUR",
        selectedAccount = account,
    )

    @Composable
    private fun BoxWithConstraintsScope.Payment() = LoanRecordModal(
        modal = payment,
        dateTime = LoanSamples.FixedTime.utcNow(),
        onSetDate = {},
        onSetTime = {},
        onCreate = { created: CreateLoanRecordData -> saved += created.account },
        onEdit = { edited: EditLoanRecordData -> saved += Accounts.find { it.id == edited.newLoanRecord.account } },
        onDelete = {},
        dismiss = {},
        accounts = Accounts,
    )

    @Composable
    private fun BoxWithConstraintsScope.Loan() = LoanModal(
        modal = loan,
        dateTime = LoanSamples.FixedTime.utcNow(),
        onSetDate = {},
        onSetTime = {},
        onCreateLoan = { saved += it.account },
        onEditLoan = { edited, _ -> saved += Accounts.find { it.id == edited.account } },
        accounts = Accounts,
        dismiss = {},
    )

    private fun on(sheet: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) {
            NivyPreview(timeProvider = LoanSamples.FixedTime) {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) { sheet() }
            }
        }

    private companion object {
        const val Question = "Change the account?"

        val Cash = previewAccount("Cash", color = Palette.Orange, icon = "cash", currency = "EUR", id = UUID(0, 12))
        val Accounts = persistentListOf(LoanSamples.Bank, LoanSamples.Dollars, Cash)
    }
}
