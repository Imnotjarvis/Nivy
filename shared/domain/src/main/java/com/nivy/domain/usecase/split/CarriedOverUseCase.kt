package com.nivy.domain.usecase.split

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.utils.withDayOfMonthSafe
import kotlinx.coroutines.withContext
import java.time.YearMonth
import javax.inject.Inject

/**
 * What months didn't spend of their spending money, for the running one to carry over, from the
 * month picked in Budgets. Its "Spending money left" and "Left a day" count it, and Home's.
 */
class CarriedOverUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * What the months from [since] up to [until], [until] left out, didn't spend, each split as the
     * Budget tab splits a month: their left added up, below zero once they went over by more than the
     * others kept. Never from before the first recorded month: with what was carried, the month it was
     * really counted from. Null without a transaction, or without a month before [until] to count.
     */
    suspend fun carried(
        since: YearMonth,
        until: YearMonth,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): Carried? = withContext(dispatchers.io) {
        val firstDay = transactionRepository.findFirstPaidTime()?.let { with(timeConverter) { it.toLocalDate() } }
            ?: return@withContext null
        val first = maxOf(since, monthOf(firstDay, startDayOfMonth))
        if (first >= until) return@withContext null
        fun start(month: YearMonth) = month.atDay(1).withDayOfMonthSafe(startDayOfMonth)
        val months = periodMonths(start(first), start(until).minusDays(1), startDayOfMonth)
        val splits = monthSplitUseCase.splits(
            months = months.map { it.range(timeConverter) },
            accounts = accounts,
            categories = categories,
            baseCurrency = baseCurrency,
        )
        Carried(amount = splits.sumOf { it.left }, first = first)
    }
}

/** What the months carried over didn't spend, [amount], counted from the month [first]. */
data class Carried(val amount: Double, val first: YearMonth)
