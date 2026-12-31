package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.LoanType
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.assertSoftly
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/**
 * The date picked for a new loan, and for a new payment, stays until its dialog's gone, though the page
 * goes back to now as it closes. A loan being edited keeps its own, and one that has none keeps none.
 */
class LoanDialogsTapTest : PageTapTest() {
    private var time by mutableStateOf(October1)
    private var loan by mutableStateOf<LoanModalData?>(
        LoanModalData(loan = null, baseCurrency = "EUR", selectedAccount = LoanSamples.Bank)
    )
    private var payment by mutableStateOf<LoanRecordModalData?>(
        LoanRecordModalData(
            loanRecord = null,
            loanType = LoanType.BORROW,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
        )
    )

    /** The loans and the payments the dialogs saved. */
    private val loans = mutableListOf<Loan>()
    private val payments = mutableListOf<LoanRecord>()

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a new loan keeps its date as its dialog closes`() {
        // when
        on({ LoanDialog() }, look, closeSheet())

        // then
        lastOf("New loan") shouldBe seen
    }

    @Test
    fun `a new payment keeps its date as its dialog closes`() {
        // when: the amount pad, which opens over it, closed first
        on({ NewPayment() }, closeSheet(), look, closeSheet())

        // then
        lastOf("New payment") shouldBe seen
    }

    @Test
    fun `a new loan is saved with the page's date`() {
        // given: it starts at its amount
        loan = loan?.copy(autoOpenAmountModal = true)

        // when
        on({ LoanDialog() }, *keys("50"), tap("Enter"), type("Car", field = 0), tap("Add"))

        // then
        loans.map { it.dateTime } shouldBe listOf(LocalDateTime.of(2026, 10, 1, 9, 30))
    }

    @Test
    fun `a loan without a date reads No date, and is still without one once saved`() {
        // given
        val undated = LoanSamples.Car.copy(dateTime = null)
        loan = edit(undated)

        // when
        on({ LoanDialog() }, look, tap("Save"))

        // then
        assertSoftly {
            dateRow() shouldBe listOf("No date")
            loans shouldBe listOf(undated)
        }
    }

    @Test
    fun `a day picked for a loan without a date shows with its time, and is saved`() {
        // given
        val undated = LoanSamples.Car.copy(dateTime = null)
        val dated = undated.copy(dateTime = LocalDateTime.of(2026, 11, 20, 12, 0))
        loan = edit(undated)

        // when: the page puts the day picked in the loan
        on({ LoanDialog() }, { loan = loan?.copy(loan = dated) }, look, tap("Save"))

        // then
        dateRow() shouldBe listOf("Fri, Nov\u00A020", "12:00 PM")
        loans shouldBe listOf(dated)
    }

    @Test
    fun `a dialog tapped on Save or Add stays open, as typed, until its page closes it`() {
        // given
        loan = edit(LoanSamples.Car)

        // when
        on({ LoanDialog() }, type("Van", field = 0), tap("Save"))

        // then
        words shouldContainAll listOf("Edit loan", "Van")
        loans.map { it.name.value } shouldBe listOf("Van")

        // when: the payment starts on the number keys
        on({ NewPayment() }, *keys("50"), tap("Enter"), type("In cash", field = 0), tap("Add"))

        // then
        words shouldContainAll listOf("New payment", "50.00 EUR", "In cash")
    }

    @Test
    fun `what's open over a dialog as its save ends goes with it`() {
        // given
        loan = edit(LoanSamples.Car)

        // when
        on({ LoanDialog() }, tap("Save"), tap("Dollars"), tap("Save"), look, { loan = null })

        // then
        seen shouldContain "Change the account?"
        words.shouldBeEmpty()

        // when
        on({ NewPayment() }, look, { payment = null })

        // then
        seen shouldContain "Enter"
        words.shouldBeEmpty()
    }

    @Test
    fun `without an amount nothing is saved`() {
        // when: the payment starts on the number keys
        on({ LoanDialog() }, type("Car", field = 0), tap("Add"))
        on({ NewPayment() }, closeSheet(), tap("Add"))

        // then
        loans.shouldBeEmpty()
        payments.shouldBeEmpty()
    }

    // What the row of the loan's date reads, between the checkbox and the color.
    private fun dateRow() = seen.dropWhile { it != "Also add it to Bank's transactions" }.drop(1)
        .takeWhile { it != "Color" }

    private fun edit(loan: Loan) = LoanModalData(
        loan = loan,
        baseCurrency = "EUR",
        selectedAccount = LoanSamples.Bank,
    )

    @Composable
    private fun BoxWithConstraintsScope.LoanDialog() = LoanModal(
        modal = loan,
        dateTime = time,
        onSetDate = {},
        onSetTime = {},
        onSave = { loan, _ -> loans += loan },
        accounts = LoanSamples.Accounts,
        dismiss = {
            loan = null
            time = LoanSamples.FixedTime.utcNow()
        },
    )

    @Composable
    private fun BoxWithConstraintsScope.NewPayment() = LoanRecordModal(
        modal = payment,
        dateTime = time,
        onSetDate = {},
        onSetTime = {},
        onSave = { payment, _, _ -> payments += payment },
        onDelete = {},
        dismiss = {
            payment = null
            time = LoanSamples.FixedTime.utcNow()
        },
        accounts = LoanSamples.Accounts,
    )

    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) {
            NivyPreview(timeProvider = LoanSamples.FixedTime) {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) { dialog() }
            }
        }

    private companion object {
        /** October 1, 2026, 9:30 in UTC: more than a month before the samples' now. */
        val October1: Instant = Instant.parse("2026-10-01T09:30:00Z")
    }
}
