package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewLoanRecord
import com.nivy.wallet.ui.theme.modal.LoanAccountChange
import com.nivy.wallet.ui.theme.modal.LoanAccountQuestion
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import com.nivy.loans.loandetails.UI as LoanPage

/**
 * The loan dialogs, with an account picked among three: a new loan and the car's being edited, a
 * payment of a borrowed loan and one of a lent loan, the question before a payment's currency changes with
 * its account, and the wait over a loan's dialog while its account change recalculates the payments; in light
 * and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class LoanDialogsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    private val bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR")
    private val accounts = listOf(
        previewAccount("Cash", color = Palette.Green, currency = "EUR"),
        bank,
        previewAccount("Savings", color = Palette.Orange, currency = "EUR"),
    )
    private val record = previewLoanRecord(amount = 50.0, dateTime = FixedTime.utcNow(), type = LoanRecordType.DECREASE)

    @Test
    fun `snapshot the new loan dialog`() = shot {
        LoanModal(
            modal = LoanModalData(loan = null, baseCurrency = "EUR", selectedAccount = bank),
            dateTime = FixedTime.utcNow(),
            onSetDate = {},
            onSetTime = {},
            onCreateLoan = {},
            onEditLoan = { _, _ -> },
            accounts = accounts,
            dismiss = {},
        )
    }

    // A record being edited: a new one opens the keypad over the dialog.
    @Test
    fun `snapshot the loan record dialog`() = shot {
        LoanRecordModal(
            modal = LoanRecordModalData(
                loanRecord = record,
                loanType = LoanType.BORROW,
                baseCurrency = "EUR",
                selectedAccount = bank,
            ),
            dateTime = FixedTime.utcNow(),
            onSetDate = {},
            onSetTime = {},
            onCreate = {},
            onEdit = {},
            onDelete = {},
            dismiss = {},
            accounts = accounts,
        )
    }

    // The car's loan being edited: its amount, name, type and account as saved.
    @Test
    fun `snapshot the edit loan dialog`() = shot {
        LoanModal(
            modal = LoanModalData(
                loan = LoanSamples.Car.copy(account = bank.id),
                baseCurrency = "EUR",
                selectedAccount = bank,
            ),
            dateTime = FixedTime.utcNow(),
            onSetDate = {},
            onSetTime = {},
            onCreateLoan = {},
            onEditLoan = { _, _ -> },
            accounts = accounts,
            dismiss = {},
        )
    }

    // The money got back for the laptop lent, being edited.
    @Test
    fun `snapshot the payment dialog for a lent loan`() = shot {
        LoanRecordModal(
            modal = LoanRecordModalData(
                loanRecord = LoanSamples.LaptopGotBack.copy(account = bank.id),
                loanType = LoanType.LEND,
                baseCurrency = "EUR",
                selectedAccount = bank,
            ),
            dateTime = FixedTime.utcNow(),
            onSetDate = {},
            onSetTime = {},
            onCreate = {},
            onEdit = {},
            onDelete = {},
            dismiss = {},
            accounts = accounts,
        )
    }

    // Saved with an account in dollars picked, which the dialog is in by then: what that changes, before it does.
    @Test
    fun `snapshot the question before a payment changes currency`() = shot {
        LoanRecordModal(
            modal = LoanRecordModalData(
                loanRecord = record,
                loanType = LoanType.BORROW,
                baseCurrency = "USD",
                selectedAccount = LoanSamples.Dollars,
            ),
            dateTime = FixedTime.utcNow(),
            onSetDate = {},
            onSetTime = {},
            onCreate = {},
            onEdit = {},
            onDelete = {},
            dismiss = {},
            accounts = persistentListOf(bank, LoanSamples.Dollars),
        )
        LoanAccountQuestion(
            change = LoanAccountChange(
                account = LoanSamples.Dollars,
                amount = record.amount.value,
                currency = "EUR",
                isAmountHidden = false,
                isPayment = true,
                atRate = true,
            ),
            dismiss = {},
            onConfirm = {},
        )
    }

    // The car moved to an account in dollars, which its dialog is in by then: it stays open while the payments
    // are recalculated.
    @Test
    fun `snapshot the recalculating wait`() = shot {
        val page = LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords, waiting = true)
        val dialog = LoanModalData(LoanSamples.Car, baseCurrency = "USD", selectedAccount = LoanSamples.Dollars)
        LoanPage(state = page.copy(loanModalData = dialog))
    }

    // The dialogs show the loan's date: on a stopped clock, one that stays the same.
    private fun shot(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val dark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                content()
            }
        }
}

/** November 7, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
