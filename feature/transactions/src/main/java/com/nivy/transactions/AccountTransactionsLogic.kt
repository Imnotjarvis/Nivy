package com.nivy.transactions

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.transaction.TransactionAmountsUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext

/** Due transactions of one account, with totals in the base currency as the screen labels them. */
class AccountTransactionsLogic @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionAmountsUseCase: TransactionAmountsUseCase,
    private val timeProvider: TimeProvider
) {

    suspend fun calculateUpcomingIncome(
        account: Account,
        range: FromToTimeRange
    ): Double =
        upcoming(account, range = range)
            .filterIsInstance<Income>()
            .let { total(it) }

    suspend fun calculateUpcomingExpenses(
        account: Account,
        range: FromToTimeRange
    ): Double =
        upcoming(account = account, range = range)
            .filterIsInstance<Expense>()
            .let { total(it) }

    suspend fun calculateOverdueIncome(
        account: Account,
        range: FromToTimeRange
    ): Double =
        overdue(account, range = range)
            .filterIsInstance<Income>()
            .let { total(it) }

    suspend fun calculateOverdueExpenses(
        account: Account,
        range: FromToTimeRange
    ): Double =
        overdue(account, range = range)
            .filterIsInstance<Expense>()
            .let { total(it) }

    suspend fun upcoming(
        account: Account,
        range: FromToTimeRange
    ): List<com.nivy.data.model.Transaction> {
        return transactionRepository.findAllDueToBetweenByAccount(
            accountId = account.id,
            startDate = range.upcomingFrom(timeProvider),
            endDate = range.to()
        ).filterUpcoming(timeProvider)
    }

    suspend fun overdue(
        account: Account,
        range: FromToTimeRange
    ): List<com.nivy.data.model.Transaction> {
        return transactionRepository.findAllDueToBetweenByAccount(
            accountId = account.id,
            startDate = range.from(),
            endDate = range.overdueTo(timeProvider)
        ).filterOverdue(timeProvider)
    }

    private suspend fun total(transactions: List<com.nivy.data.model.Transaction>): Double =
        transactionAmountsUseCase.total(transactions, currencyRepository.getBaseCurrency())
}

/**
 * Loads the [account]'s due transactions in [range], and their totals, into [state], read on [io]. A
 * budget's page lists only what the budget spent: none then, nor any left from another page.
 */
internal suspend fun AccountTransactionsLogic.loadDue(
    state: CategoryLoadState,
    account: Account,
    range: FromToTimeRange,
    budgetPage: Boolean,
    io: CoroutineContext,
): Unit = with(state) {
    suspend fun <T> due(none: T, read: suspend () -> T): T = if (budgetPage) none else withContext(io) { read() }

    upcomingIncome.doubleValue = due(0.0) { calculateUpcomingIncome(account, range) }
    upcomingExpenses.doubleValue = due(0.0) { calculateUpcomingExpenses(account, range) }
    upcoming.value = due(persistentListOf()) { upcoming(account, range).toImmutableList() }

    overdueIncome.doubleValue = due(0.0) { calculateOverdueIncome(account, range) }
    overdueExpenses.doubleValue = due(0.0) { calculateOverdueExpenses(account, range) }
    overdue.value = due(persistentListOf()) { overdue(account, range).toImmutableList() }
}
