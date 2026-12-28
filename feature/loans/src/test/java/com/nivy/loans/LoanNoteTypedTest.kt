package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanType
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import org.junit.Test

/** What's typed in a loan's dialogs stays in sight as the phone's keyboard opens over them. */
class LoanNoteTypedTest : FingerTest() {
    private var keyboard by mutableStateOf(0.dp)
    private var open by mutableStateOf(true)

    @Test
    fun `a loan's note is over Save as it's typed`() = touches({ Phone { EditLoan() } }) {
        // when
        touch(listOf(part("Details").center))
        openKeyboard()

        // then
        part("Details").bottom shouldBeLessThan part("Save").top
    }

    @Test
    fun `a payment's note is over Save as it's typed`() = touches({ Phone { EditPayment() } }) {
        // when
        touch(listOf(part("Note").center))
        openKeyboard()

        // then
        part("Note").bottom shouldBeLessThan part("Save").top
    }

    @Test
    fun `a color's code is over Save as it's typed`() = touches({ Phone { EditLoan() } }) {
        // when
        touch(listOf(part("Color").center))
        rest()
        touch(listOf(Offset(Middle, Low), Offset(Middle, High)), legFrames = 5)
        rest()
        touch(listOf(part("color_code").center))
        openKeyboard()

        // then
        part("color_code").bottom shouldBeLessThan part("Save").top
    }

    @Test
    fun `a loan's name stays where it is as it's typed`() = touches({ Phone { EditLoan() } }) {
        // given
        val there = part("Loan type").top

        // when
        touch(listOf(part("Loan type").center - Offset(0f, NameOverType)))
        openKeyboard()

        // then
        part("Loan type").top shouldBeGreaterThan there - 1f
    }

    @Test
    fun `opened again after its note was typed in, a loan's name stays where it is too`() {
        touches({ Phone { EditLoan() } }) {
            // given
            touch(listOf(part("Details").center))
            open = false
            rest()
            open = true
            rest()
            val there = part("Loan type").top

            // when
            touch(listOf(part("Loan type").center - Offset(0f, NameOverType)))
            openKeyboard()

            // then
            part("Loan type").top shouldBeGreaterThan there - 1f
        }
    }

    // Open, and what it covers scrolled over it.
    private suspend fun Finger.openKeyboard() {
        keyboard = 300.dp
        repeat(2) { rest() }
    }

    @Composable
    private fun Phone(dialog: @Composable BoxWithConstraintsScope.() -> Unit) = PhoneWindow(keyboard = keyboard) {
        NivyPreview(timeProvider = LoanSamples.FixedTime, content = dialog)
    }

    @Composable
    private fun BoxWithConstraintsScope.EditLoan() = LoanModal(
        modal = LoanModalData(loan = LoanSamples.Car, baseCurrency = "EUR", selectedAccount = LoanSamples.Bank)
            .takeIf { open },
        dateTime = LoanSamples.FixedTime.utcNow(),
        onSetDate = {},
        onSetTime = {},
        onCreateLoan = {},
        onEditLoan = { _, _ -> },
        accounts = LoanSamples.Accounts,
        dismiss = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.EditPayment() = LoanRecordModal(
        modal = LoanRecordModalData(
            loanRecord = LoanSamples.LaptopGotBack,
            loanType = LoanType.LEND,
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

    private companion object {
        // Down the screen's middle, in pixels, two a dp.
        const val Middle = 411f
        const val Low = 1_200f
        const val High = 200f

        // From the title of the loan's type up to its name.
        const val NameOverType = 130f
    }
}
