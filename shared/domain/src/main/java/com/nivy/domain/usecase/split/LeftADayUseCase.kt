package com.nivy.domain.usecase.split

import androidx.compose.runtime.Immutable
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * What's left to spend a day in the month running today, for Home: the number Budgets' "Left a day"
 * says, from the same split and what it carries over ([MonthSplit.leftADayWith]).
 */
class LeftADayUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * What's left a day in the running month, months starting on [startDayOfMonth]. Null without a
     * salary, or while the month waits for the income its salary is taken from: there's no spending
     * money to tell of.
     */
    suspend fun leftADay(
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): LeftADay? = withContext(dispatchers.io) {
        // Without a salary, set or from the income, there's nothing to split, nor to read.
        if (!appPreferences.salaryFromIncome() && appPreferences.salary() <= 0) return@withContext null
        val today = timeProvider.localDateNow()
        val month = periodMonths(today, today, startDayOfMonth).single()
        val range = month.range(timeConverter)
        val split = monthSplitUseCase.split(
            range = range,
            paid = transactionRepository.findAllBetween(range.from, range.to),
            accounts = accounts,
            categories = categories,
            baseCurrency = baseCurrency,
        )
        if (split.salary <= 0) return@withContext null
        val carried = appPreferences.carrySince()?.let { since ->
            carriedOverUseCase.carried(
                since = since,
                until = month.month,
                startDayOfMonth = startDayOfMonth,
                accounts = accounts,
                categories = categories,
                baseCurrency = baseCurrency,
            )
        }?.amount ?: 0.0
        LeftADay(
            amount = split.leftADayWith(carried) ?: split.leftWith(carried),
            lastDay = split.daysLeft == 0,
        )
    }
}

/**
 * What's left to spend in the running month, [amount], below zero once nothing is: for each day
 * still to come, or, on the month's [lastDay], in all, for today.
 */
@Immutable
data class LeftADay(val amount: Double, val lastDay: Boolean)
