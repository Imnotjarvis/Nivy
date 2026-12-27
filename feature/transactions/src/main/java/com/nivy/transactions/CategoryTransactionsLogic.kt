package com.nivy.transactions

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getToAccount
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.transaction.TransactionAmountsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.domain.usecase.transaction.asTheyAreNow
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.transaction.filterOverdue
import com.nivy.wallet.domain.pure.transaction.filterUpcoming
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.utils.nivyMinTime
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** Totals, history and due transactions of one category, or of the transactions without one. */
class CategoryTransactionsLogic @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val currencyRepository: CurrencyRepository,
    private val transactionAmountsUseCase: TransactionAmountsUseCase,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val timeProvider: TimeProvider,
) {
    /** Income minus expenses of [transactions], in the base currency, those left out of the statistics left out. */
    suspend fun balanceOf(transactions: List<Transaction>): Double =
        transactionAmountsUseCase.balance(transactions.countedInStats(), currencyRepository.getBaseCurrency())

    /** What [transactions] add up to in the base currency, those left out of the statistics left out. */
    suspend fun countedTotal(transactions: List<Transaction>): Double = dueTotal(transactions.countedInStats())

    /** What due [transactions] add up to, those left out of the statistics too: they reach the balance all the same. */
    suspend fun dueTotal(transactions: List<Transaction>): Double =
        transactionAmountsUseCase.total(transactions, currencyRepository.getBaseCurrency())

    /**
     * What [transactions]' income and expenses brought in and took out, each on its [day], in the base
     * currency: those left out of the statistics left out.
     */
    internal suspend fun flows(transactions: List<Transaction>, day: (Instant) -> LocalDate): List<Flow> {
        val counted = transactions.countedInStats().filter { it is Income || it is Expense }
        val amounts = transactionAmountsUseCase.amounts(counted, currencyRepository.getBaseCurrency())
        return counted.zip(amounts) { transaction, amount ->
            if (transaction is Income) {
                Flow(day(transaction.time), income = amount)
            } else {
                Flow(day(transaction.time), expense = amount)
            }
        }
    }

    /** The [category]'s transactions in [range], or those without one, in [accounts]: in all when it's empty. */
    suspend fun inPeriod(category: Category?, range: FromToTimeRange, accounts: Set<UUID>): List<Transaction> =
        when (category) {
            null -> transactionRepository.findAllUnspecifiedAndBetween(range.from(), range.to())
            else -> transactionRepository.findAllByCategoryAndBetween(category.id.value, range.from(), range.to())
        }.inAccounts(accounts)

    /** Those of the [transactions] a pie chart gave its slice's page, as [inPeriod] would have read them. */
    suspend fun among(transactions: List<Transaction>, category: Category?, accounts: Set<UUID>): List<Transaction> =
        asTheyAreNow(transactions).filter { it !is Transfer && it.category == category?.id }.inAccounts(accounts)

    /** The [transactions] a pie chart gave its slice's page, one deleted from it since left out. */
    suspend fun asTheyAreNow(transactions: List<Transaction>): List<Transaction> =
        transactionRepository.asTheyAreNow(transactions)

    suspend fun upcoming(category: Category?, range: FromToTimeRange, accounts: Set<UUID>): List<Transaction> =
        due(category, from = range.upcomingFrom(timeProvider), to = range.to())
            .filterUpcoming(timeProvider).inAccounts(accounts)

    /** All that's overdue, of the months before the [range] too, as Home lists it. */
    suspend fun overdue(category: Category?, range: FromToTimeRange, accounts: Set<UUID>): List<Transaction> =
        due(category, from = nivyMinTime(), to = range.overdueTo(timeProvider))
            .filterOverdue(timeProvider).inAccounts(accounts)

    private suspend fun due(category: Category?, from: Instant, to: Instant): List<Transaction> = when (category) {
        null -> transactionRepository.findAllDueToBetweenByCategoryUnspecified(from, to)
        else -> transactionRepository.findAllDueToBetweenByCategory(from, to, category.id)
    }

    /** [transactions] as the history shows them, with their days' dividers: only what already happened. */
    suspend fun withDateDividers(transactions: List<Transaction>): List<TransactionHistoryItem> =
        transactionsWithDateDividersUseCase.withDateDividers(
            baseCurrency = currencyRepository.getBaseCurrency().code,
            transactions = transactions.filter { it.settled }
        )

    // Those that leave or reach one of the [accounts], as TransactionsInRangeUseCase reads them for the page
    // that opens this one.
    private fun List<Transaction>.inAccounts(accounts: Set<UUID>): List<Transaction> = filter {
        accounts.isEmpty() || it.getFromAccount().value in accounts || it.getToAccount()?.value in accounts
    }
}
