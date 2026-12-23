package com.nivy.transaction

import com.nivy.data.db.dao.read.LoanDao
import com.nivy.wallet.data.EditTransactionDisplayLoan
import javax.inject.Inject

/** What the editor shows of the loan a transaction belongs to. */
class TransactionLoanDisplay @Inject constructor(
    private val loanDao: LoanDao,
) {
    internal suspend fun getDisplayLoanHelper(trans: TransactionDraft): EditTransactionDisplayLoan {
        val loan = trans.loanId?.let { loanDao.findById(it) } ?: return EditTransactionDisplayLoan()
        return EditTransactionDisplayLoan(
            isLoan = true,
            isLoanRecord = trans.loanRecordId != null,
            loanName = loan.name,
        )
    }
}
