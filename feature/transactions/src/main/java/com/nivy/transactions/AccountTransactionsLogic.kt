package com.nivy.transactions

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.transaction.TransactionAmountsUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.utils.nivyMinTime
import javax.inject.Inject

/** Due transactions of one account, with totals in the base currency as the screen labels them. */
class AccountTransactionsLogic @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionAmountsUseCase: TransactionAmountsUseCase,
    private val timeProvider: TimeProvider
) {
    suspend fun upcoming(
        account: Account,
        range: FromToTimeRange
    ): List<Transaction> = transactionRepository.findAllDueToBetweenByAccount(
        accountId = account.id,
        startDate = range.upcomingFrom(timeProvider),
        endDate = range.to()
    ).filterUpcoming(timeProvider)

    /** All that's overdue on the [account], of the months before the [range] too, as Home lists it. */
    suspend fun overdue(
        account: Account,
        range: FromToTimeRange
    ): List<Transaction> = transactionRepository.findAllDueToBetweenByAccount(
        accountId = account.id,
        startDate = nivyMinTime(),
        endDate = range.overdueTo(timeProvider)
    ).filterOverdue(timeProvider)

    suspend fun total(transactions: List<Transaction>): Double =
        transactionAmountsUseCase.total(transactions, currencyRepository.getBaseCurrency())
}
