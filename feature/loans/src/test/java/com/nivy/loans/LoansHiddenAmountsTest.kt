package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.LoanType
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.loans.loandetails.PaymentDeleteModal
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import com.nivy.loans.loan.UI as LoansPage
import com.nivy.loans.loandetails.UI as LoanPage

/**
 * While the app hides its amounts, none reads on the loans list, on a loan's page or in their dialogs,
 * except the one typed in a dialog.
 */
class LoansHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the loans list hides its totals and each loan's amounts, the paid back ones' too`() {
        amountsLeftOn {
            On { LoansPage(state = LoanSamples.listState(), paidBackUnfolded = true) }
        } shouldBe emptySet()

        // The loans are still there, the last of those paid back too.
        words shouldContain "Bike"
        words.any { "****" in it } shouldBe true
    }

    @Test
    fun `a loan's page hides its payments, and what one in another currency counts as`() {
        val state = LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords)

        amountsLeftOn { On { LoanPage(state = state) } } shouldBe emptySet()

        words shouldContain "October's interest"
        words.any { "**** USD" in it } shouldBe true
    }

    @Test
    fun `a lent loan's page hides what it got back`() {
        val state = LoanSamples.pageState(LoanSamples.Laptop, listOf(LoanSamples.LaptopGotBack))

        amountsLeftOn { On { LoanPage(state = state) } } shouldBe emptySet()
    }

    @Test
    fun `a loan's dialog hides its saved amount`() {
        amountsLeftOn { On { LoanDialog(LoanSamples.Car) } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `an amount typed in a loan's dialog shows, and hides again as it's typed back`() {
        AmountPrivacy.hidden = true

        // when
        typed("7", "7") { LoanDialog(LoanSamples.Mum) }

        // then
        words shouldContain "77.00 EUR"

        // when
        typed("5", "0", "0") { LoanDialog(LoanSamples.Mum) }

        // then
        words shouldNotContain "500.00 EUR"
        said shouldContain "Hidden"
    }

    @Test
    fun `a new loan's amount of 0 shows, and so does the one typed`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough { On { LoanDialog(loan = null) } }

        // then
        words shouldContain "0.00 EUR"

        // when
        tapThrough(tap("0.00 EUR"), tap("7"), tap("7"), tap("Enter")) { On { LoanDialog(loan = null) } }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `a payment's dialog hides its saved amount, also as it's asked whether to delete it`() {
        amountsLeftOn { On { PaymentDialog(LoanSamples.CarPayment) } } shouldBe emptySet()
        said shouldContain "Hidden"

        amountsLeftOn {
            On {
                PaymentDialog(LoanSamples.CarPayment)
                PaymentDeleteModal(
                    visible = true,
                    record = LoanSamples.CarPayment,
                    currency = "EUR",
                    dismiss = {},
                    onDelete = {},
                )
            }
        } shouldBe emptySet()
        words.any { "**** EUR" in it.replace('\u00A0', ' ') } shouldBe true
    }

    @Test
    fun `an amount typed in a payment's dialog shows`() {
        AmountPrivacy.hidden = true

        typed("7", "7") { PaymentDialog(LoanSamples.CarPayment) }

        words shouldContain "77.00 EUR"
    }

    @Test
    fun `a new payment's amount shows as it's typed`() {
        AmountPrivacy.hidden = true

        // The keypad opens over it by itself.
        tapThrough(tap("7"), tap("7"), tap("Enter")) { On { PaymentDialog(payment = null) } }

        words shouldContain "77.00 EUR"
    }

    private fun typed(vararg keys: String, dialog: @Composable BoxWithConstraintsScope.() -> Unit) =
        tapThrough(tapNamed("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter")) { On(dialog) }

    @Composable
    private fun BoxWithConstraintsScope.LoanDialog(loan: Loan?) = LoanModal(
        modal = LoanModalData(
            loan = loan,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
            autoFocusKeyboard = false,
        ),
        dateTime = LoanSamples.FixedTime.utcNow(),
        onSetDate = {},
        onSetTime = {},
        onCreateLoan = {},
        onEditLoan = { _, _ -> },
        accounts = LoanSamples.Accounts,
        dismiss = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.PaymentDialog(payment: LoanRecord?) = LoanRecordModal(
        modal = LoanRecordModalData(
            loanRecord = payment,
            loanType = LoanType.BORROW,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
        ),
        dateTime = LoanSamples.FixedTime.utcNow(),
        onSetDate = {},
        onSetTime = {},
        onCreate = {},
        onEdit = {},
        onDelete = {},
        dismiss = {},
        accounts = LoanSamples.Accounts,
    )

    @Composable
    private fun On(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        NivyPreview(timeProvider = LoanSamples.FixedTime) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }
}
