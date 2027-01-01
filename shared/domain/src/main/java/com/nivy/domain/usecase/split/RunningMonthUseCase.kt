package com.nivy.domain.usecase.split

import androidx.compose.runtime.Immutable
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.serialization.Serializable
import javax.inject.Inject

/**
 * The month running today and what's left of its spending money, for Home and its widget, Balance and
 * Insights. The Budget tab, which has other months too, puts its own together from the same split and
 * what it carries over.
 */
class RunningMonthUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) {
    /**
     * The running month, months starting on [startDayOfMonth]. [paid] are the transactions paid in it,
     * of every account, where they're read already. What earlier months carry into it is asked for only
     * with a salary, without which there's nothing to spend.
     */
    suspend fun running(startDayOfMonth: Int, paid: List<Transaction>? = null): RunningMonth {
        val today = timeProvider.localDateNow()
        val month = periodMonths(today, today, startDayOfMonth).single()
        val range = month.range(timeConverter)
        val split = monthSplitUseCase.split(range, paid ?: transactionRepository.findAllBetween(range.from, range.to))
        return RunningMonth(
            split = split,
            carried = if (split.salary > 0) carriedOverUseCase.carriedInto(month.month, startDayOfMonth) else null,
        )
    }

    /**
     * What's left to spend a day in the running month, for Home: the number Budgets' "Left a day" says.
     * Null without a salary, or while the month waits for the income its salary is taken from: there's
     * no spending money to tell of.
     */
    suspend fun leftADay(startDayOfMonth: Int): LeftADay? {
        // Without a salary, set or from the income, there's nothing to split, nor to read.
        if (!appPreferences.salaryFromIncome() && appPreferences.salary() <= 0) return null
        val month = running(startDayOfMonth)
        if (month.split.salary <= 0) return null
        return LeftADay(amount = month.leftADay ?: month.left, lastDay = month.split.daysLeft == 0)
    }
}

/** The month running today: its [split], and what earlier months [carried] into it, null when nothing is. */
data class RunningMonth(val split: MonthSplit, val carried: Carried?) {
    /** What's left of its spending money, as [MonthSplit.leftWith] what's carried. */
    val left: Double get() = split.leftWith(carried?.amount ?: 0.0)

    /** [left] for each day still to come: null on the month's last day. */
    val leftADay: Double? get() = split.leftADayWith(carried?.amount ?: 0.0)
}

/**
 * What's left to spend in the running month, [amount], below zero once nothing is: for each day
 * still to come, or, on the month's [lastDay], in all, for today.
 */
@Immutable
@Serializable
data class LeftADay(val amount: Double, val lastDay: Boolean)
