package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.LoanType
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

/**
 * The date picked for a new loan, and for a new payment, stays until its dialog's gone, though the page
 * goes back to now as it closes.
 */
class LoanDialogsTapTest : PageTapTest() {
    private var time by mutableStateOf(October1)
    private var loan by mutableStateOf<LoanModalData?>(
        LoanModalData(loan = null, baseCurrency = "EUR", selectedAccount = LoanSamples.Bank, autoFocusKeyboard = false)
    )
    private var payment by mutableStateOf<LoanRecordModalData?>(
        LoanRecordModalData(
            loanRecord = null,
            loanType = LoanType.BORROW,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
        )
    )

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a new loan keeps its date as its dialog closes`() {
        // when
        on({ NewLoan() }, look, closeSheet())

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

    @Composable
    private fun BoxWithConstraintsScope.NewLoan() = LoanModal(
        modal = loan,
        dateTime = time,
        onSetDate = {},
        onSetTime = {},
        onCreateLoan = {},
        onEditLoan = { _, _ -> },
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
        onCreate = {},
        onEdit = {},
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
