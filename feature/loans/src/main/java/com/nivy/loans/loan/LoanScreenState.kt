package com.nivy.loans.loan

import com.nivy.data.model.Account
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.loans.LoanModalData
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant

/**
 * The loans list: the loans paid back and the open ones, and what's left of the open ones, in the
 * [baseCurrency]: [totalOwe] of the [oweCount] borrowed and [totalOwed] of the [owedCount] lent.
 */
data class LoanScreenState(
    val baseCurrency: String,
    val completedLoans: ImmutableList<DisplayLoan>,
    val pendingLoans: ImmutableList<DisplayLoan>,
    val accounts: ImmutableList<Account>,
    val loanModalData: LoanModalData?,
    val reorderModalVisible: Boolean,
    val totalOwe: Double,
    val totalOwed: Double,
    val oweCount: Int,
    val owedCount: Int,
    val dateTime: Instant,
)
