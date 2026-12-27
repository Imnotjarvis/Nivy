package com.nivy.domain.usecase.account

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.utils.AmountKind
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

class AccountIncomeExpenseUseCase @Inject constructor(
    private val accountTransactionsUseCase: AccountTransactionsUseCase,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * What came into and went out of [account] in [range], in its own currency; transfers too when
     * [includeTransfersInCalc].
     */
    suspend fun incomeExpense(
        account: Account,
        range: ClosedTimeRange,
        includeTransfersInCalc: Boolean = false,
    ): IncomeExpensePair = withContext(dispatchers.io) {
        val transactions = accountTransactionsUseCase.transactions(
            accountId = account.id.value,
            range = range,
        )
        incomeExpenseOf(account, transactions, includeTransfersInCalc)
    }

    /**
     * What [transactions], as [AccountTransactionsUseCase] reads them, brought into and took out of
     * [account], in its own currency; transfers too when [includeTransfersInCalc].
     */
    fun incomeExpenseOf(
        account: Account,
        transactions: List<Transaction>,
        includeTransfersInCalc: Boolean,
    ): IncomeExpensePair {
        val id = account.id.value
        val into = listOfNotNull(
            AccountValueFunctions::income,
            AccountValueFunctions::transferIncome.takeIf { includeTransfersInCalc },
        )
        val outOf = listOfNotNull(
            AccountValueFunctions::expense,
            AccountValueFunctions::transferExpense.takeIf { includeTransfersInCalc },
        )
        fun Transaction.sum(values: List<(Transaction, UUID) -> BigDecimal>) = values.sumOf { it(this, id) }

        return IncomeExpensePair(
            income = transactions.sumOf { it.sum(into) },
            expense = transactions.sumOf { it.sum(outOf) },
            incomeKind = transactions.filter { it.sum(into).signum() != 0 }.totalKind(AmountKind.Income),
            expenseKind = transactions.filter { it.sum(outOf).signum() != 0 }.totalKind(AmountKind.Spending),
        )
    }
}
