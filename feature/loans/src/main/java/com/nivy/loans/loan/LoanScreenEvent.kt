package com.nivy.loans.loan

import com.nivy.data.model.Loan
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.wallet.domain.logic.model.CreateAccountData

sealed interface LoanScreenEvent {
    data class OnLoanCreate(val loan: Loan, val createLoanTransaction: Boolean) : LoanScreenEvent
    data class OnReordered(val reorderedList: List<DisplayLoan>) : LoanScreenEvent
    data class OnCreateAccount(val accountData: CreateAccountData) : LoanScreenEvent
    data class OnReOrderModalShow(val show: Boolean) : LoanScreenEvent
    data object OnAddLoan : LoanScreenEvent
    data object OnLoanModalDismiss : LoanScreenEvent
    data object OnChangeDate : LoanScreenEvent
    data object OnChangeTime : LoanScreenEvent
}
