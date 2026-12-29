package com.nivy.transaction

import com.nivy.data.model.LoanId
import com.nivy.data.repository.LoanRepository
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.wallet.data.EditTransactionDisplayLoan
import kotlinx.collections.immutable.toImmutableSet
import javax.inject.Inject

/** What the editor shows of the loan a transaction belongs to. */
class TransactionLoanDisplay @Inject constructor(
    private val loanRepository: LoanRepository,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
) {
    internal suspend fun getDisplayLoanHelper(trans: TransactionDraft): EditTransactionDisplayLoan {
        val loan = trans.loanId?.let { loanRepository.findById(LoanId(it)) } ?: return EditTransactionDisplayLoan()
        return EditTransactionDisplayLoan(
            isLoan = true,
            isLoanRecord = trans.loanRecordId != null,
            loanName = loan.name.value,
            currency = loanTransactionsUseCase.currencyOf(loan.account).code,
            paymentCurrencies = loanRepository.findRecordsByLoanId(loan.id)
                .map { loanTransactionsUseCase.currencyOf(it.account).code }
                .toImmutableSet(),
        )
    }
}
