package com.nivy.domain.usecase.loan

import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.domain.pure.loan.LoanProgress

/** What's left of the open loans, in the base currency, borrowed ([owe]) and lent ([owed]), each with how many. */
data class OpenLoans(val owe: Double = 0.0, val oweCount: Int = 0, val owed: Double = 0.0, val owedCount: Int = 0)

/**
 * What's left of those of the [loans] not paid back yet, each with its progress, for Loans' tiles and
 * for Insights. A loan is in its account's currency, one of all the [accounts], the archived ones too,
 * and without an account in the base currency.
 */
suspend fun BaseCurrencyRates.openLoans(loans: List<Pair<Loan, LoanProgress>>, accounts: List<Account>): OpenLoans {
    val currencies = accounts.associate { it.id to it.asset }
    return loans.filterNot { (_, progress) -> progress.paidOff }.fold(OpenLoans()) { sum, (loan, progress) ->
        val left = loan.account?.let(currencies::get)?.let { inBase(progress.left, it) } ?: progress.left
        when (loan.type) {
            LoanType.BORROW -> sum.copy(owe = sum.owe + left, oweCount = sum.oweCount + 1)
            LoanType.LEND -> sum.copy(owed = sum.owed + left, owedCount = sum.owedCount + 1)
        }
    }
}
