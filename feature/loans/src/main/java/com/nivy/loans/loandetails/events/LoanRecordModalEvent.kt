package com.nivy.loans.loandetails.events

import com.nivy.data.model.LoanRecord
import com.nivy.loans.loan.data.DisplayLoanRecord

sealed interface LoanRecordModalEvent : LoanDetailsScreenEvent {
    data class OnClickLoanRecord(val displayLoanRecord: DisplayLoanRecord) : LoanRecordModalEvent

    /**
     * Saves the open dialog's [loanRecord], new or edited. The page gives it its loan, and works out what it
     * counts for there: for an edited one at the rate it had, or at today's with [reCalculateLoanAmount].
     */
    data class OnSaveLoanRecord(
        val loanRecord: LoanRecord,
        val createLoanRecordTransaction: Boolean,
        val reCalculateLoanAmount: Boolean,
    ) : LoanRecordModalEvent

    data class OnDeleteLoanRecord(val loanRecord: LoanRecord) : LoanRecordModalEvent
    data object OnDismissLoanRecord : LoanRecordModalEvent

    data object OnChangeDate : LoanRecordModalEvent
    data object OnChangeTime : LoanRecordModalEvent
}
