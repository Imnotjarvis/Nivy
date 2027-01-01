package com.nivy.domain.usecase.wallet

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.getFromValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.wallet.domain.pure.account.filterExcluded
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.domain.pure.transaction.incomes
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.utils.AmountKind
import kotlinx.coroutines.withContext
import javax.inject.Inject

class WalletIncomeExpenseUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val dispatchers: DispatchersProvider,
) {
    /** What came in and went out of the [accounts] in the balance in [range], in the [baseCurrency]. */
    suspend fun incomeExpense(
        baseCurrency: String,
        accounts: List<Account>,
        range: ClosedTimeRange,
    ): IncomeExpensePair = withContext(dispatchers.io) {
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        val inBalance = filterExcluded(accounts).map { it.id }.toSet()
        val paid = transactionRepository.paidBetween(range.from, range.to, inBalance)
        val incomes = incomes(paid)
        val expenses = expenses(paid)
        IncomeExpensePair(
            income = incomes.sumOf { rates.inBase(it.getFromValue()) }.toBigDecimal(),
            expense = expenses.sumOf { rates.inBase(it.getFromValue()) }.toBigDecimal(),
            incomeKind = incomes.totalKind(AmountKind.Income),
            expenseKind = expenses.totalKind(AmountKind.Spending),
        )
    }
}
