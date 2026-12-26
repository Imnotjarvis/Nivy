package com.nivy.loans.loan

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.ThemeTones
import com.nivy.design.system.colors.shown
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewLoan
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDateTime

@Composable
fun LoanScreenUiTest(isDark: Boolean) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        UI(state = sampleLoanScreenState())
    }
}

private val Blue: Color get() = ThemeTones(light = Color(0xFF34698F), dark = Color(0xFF93BEDB)).tone.shown()

/**
 * A loan lent and still open, and one paid back, as the screenshots show them. Its colors are the
 * theme's at the call.
 */
internal fun sampleLoanScreenState() = LoanScreenState(
    completedLoans = persistentListOf(
        DisplayLoan(
            loan = previewLoan(
                name = "Loan 2",
                amount = 7000.0,
                color = Blue,
                type = LoanType.LEND,
                dateTime = testDateTime,
                icon = "bank",
            ),
            loanTotalAmount = 7000.0,
            amountPaid = 7000.0,
            currencyCode = "INR",
            percentPaid = 1.0,
            paidOff = true,
        ),
    ),
    pendingLoans = persistentListOf(
        DisplayLoan(
            loan = previewLoan(
                name = "Loan 3",
                amount = 7000.0,
                color = Blue,
                type = LoanType.LEND,
                dateTime = testDateTime,
                icon = "bank",
            ),
            loanTotalAmount = 7000.0,
            amountPaid = 5600.0,
            currencyCode = "INR",
            percentPaid = 0.8
        ),
    ),
    accounts = persistentListOf(),
    baseCurrency = "INR",
    totalOwe = 0.0,
    totalOwed = 1400.0,
    oweCount = 0,
    owedCount = 1,
    loanModalData = null,
    reorderModalVisible = false,
    dateTime = Instant.now()
)

private val testDateTime = LocalDateTime.of(2023, 4, 20, 0, 35)
