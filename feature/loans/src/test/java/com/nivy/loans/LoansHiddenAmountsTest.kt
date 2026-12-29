package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.LoanType
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.loans.loandetails.LoanDetailsScreenState
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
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
 * except the one typed in a dialog. While it hides only some, what's left of a loan is a balance, what's
 * paid is spending or, on one lent, income, and what the loan came to hides with any of them.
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
    fun `the loans list hides what's left with the balances, and what's paid with what the payments are`() {
        listHiding(BALANCES) shouldBe BorrowedPaid + LentPaid
        listHiding(INCOME) shouldBe Left + BorrowedPaid
        listHiding(SPENDING) shouldBe Left + LentPaid
        listHiding(BALANCES, INCOME) shouldBe BorrowedPaid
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
    fun `a loan's page hides each amount by what it is, and the share paid with any`() {
        val state = LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords)
        val left = setOf("12,415.80 EUR")
        val paidBack = setOf("584.20 EUR", "35.00 EUR", "400.00 EUR", "200.00 USD", "Counts as 184.20 EUR")
        val borrowedMore = setOf("1,000.00 EUR")

        pageHiding(state, BALANCES) shouldBe paidBack + borrowedMore
        pageHiding(state, INCOME) shouldBe left + paidBack
        pageHiding(state, SPENDING) shouldBe left + borrowedMore
        pageHiding(state, BALANCES, INCOME) shouldBe paidBack
    }

    @Test
    fun `a lent loan's page hides what it got back with the income`() {
        val state = LoanSamples.pageState(LoanSamples.Laptop, listOf(LoanSamples.LaptopGotBack))
        val left = setOf("600.00 EUR")
        val gotBack = setOf("300.00 EUR")

        pageHiding(state, BALANCES) shouldBe gotBack
        pageHiding(state, INCOME) shouldBe left
        pageHiding(state, SPENDING) shouldBe left + gotBack
    }

    @Test
    fun `with everything hidden, a loan's page keeps the share paid`() {
        val state = LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords)

        pageHiding(state, *AmountGroup.entries.toTypedArray()) shouldBe setOf("4% of **** EUR")
    }

    @Test
    fun `a loan's dialog hides its saved amount`() {
        amountsLeftOn { On { LoanDialog(LoanSamples.Car) } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a loan's dialog hides its saved amount with any of them`() {
        AmountGroup.entries.forEach { group ->
            amountsLeftOn(hiding = setOf(group)) { On { LoanDialog(LoanSamples.Car) } } shouldBe emptySet()
        }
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
    fun `a payment's dialog hides its saved amount`() {
        amountsLeftOn { On { PaymentDialog(LoanSamples.CarPayment) } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a payment's dialog hides its saved amount by what the payment is now`() {
        val payment = @Composable { On { PaymentDialog(LoanSamples.CarPayment) } }

        amountsLeftOn(hiding = setOf(BALANCES), page = payment) shouldBe setOf("400.00 EUR")
        amountsLeftOn(hiding = setOf(SPENDING), page = payment) shouldBe emptySet()
        amountsLeftOn(hiding = setOf(INCOME), page = payment) shouldBe setOf("400.00 EUR")

        // when: it comes in instead
        amountsLeftOn(tap("Borrowed more"), hiding = setOf(INCOME), page = payment)

        // then
        said shouldContain "Hidden"
        words shouldNotContain "400.00 EUR"
    }

    @Test
    fun `the question before another currency hides the amount as its dialog does, and shows one typed`() {
        // when
        amountsLeftOn(tap("Dollars"), tap("Save")) { On { PaymentDialog(LoanSamples.CarPayment) } } shouldBe emptySet()

        // then
        words.any { "so **** EUR becomes **** USD" in it.withPlainSpaces() } shouldBe true

        // when
        amountsLeftOn(tap("Dollars"), tap("Save")) { On { LoanDialog(LoanSamples.Car) } } shouldBe emptySet()

        // then
        words.any { "so **** EUR becomes **** USD" in it.withPlainSpaces() } shouldBe true

        // when: only what isn't the payment's hides
        amountsLeftOn(tap("Dollars"), tap("Save"), hiding = setOf(INCOME)) {
            On { PaymentDialog(LoanSamples.CarPayment) }
        }

        // then
        words.any { "so 400.00 EUR becomes 400.00 USD" in it.withPlainSpaces() } shouldBe true

        // when
        AmountPrivacy.hidden = true
        tapThrough(tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter"), tap("Dollars"), tap("Save")) {
            On { PaymentDialog(LoanSamples.CarPayment) }
        }

        // then
        words.any { "so 77.00 EUR becomes 77.00 USD" in it.withPlainSpaces() } shouldBe true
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

    private fun String.withPlainSpaces() = replace('\u00A0', ' ')

    // What can still be read on the loans list with only these groups hidden.
    private fun listHiding(vararg groups: AmountGroup) = amountsLeftOn(hiding = groups.toSet(), shares = true) {
        On { LoansPage(state = LoanSamples.listState(), paidBackUnfolded = true) }
    }

    // And on the page of a loan.
    private fun pageHiding(state: LoanDetailsScreenState, vararg groups: AmountGroup) =
        amountsLeftOn(hiding = groups.toSet(), shares = true) { On { LoanPage(state = state) } }

    private fun typed(vararg keys: String, dialog: @Composable BoxWithConstraintsScope.() -> Unit) =
        tapThrough(tapNamed("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter")) { On(dialog) }

    @Composable
    private fun BoxWithConstraintsScope.LoanDialog(loan: Loan?) = LoanModal(
        modal = LoanModalData(
            loan = loan,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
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

    private companion object {
        // On the loans list: the two totals and what's left of each open loan, and what was paid back of those
        // borrowed and of the one lent.
        val Left = setOf("7,700.00 EUR", "600.00 EUR", "7,200.00 EUR", "500.00 EUR")
        val BorrowedPaid = setOf("4,800.00 of **** EUR paid back", "0.00 of **** EUR paid back")
        val LentPaid = setOf("300.00 of **** EUR paid back")
    }
}
