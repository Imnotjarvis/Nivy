package com.nivy.reports.usecase

import androidx.compose.runtime.Immutable
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.data.model.Transaction
import com.nivy.data.model.countedInStats
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.reports.ReportFilter
import com.nivy.wallet.domain.pure.data.IncomeExpenseTransferPair
import com.nivy.wallet.domain.pure.data.PeriodMonth
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.data.wholeMonth
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.domain.pure.transaction.incomes
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import java.time.YearMonth
import javax.inject.Inject

/** What a report's charts draw, added up as its totals are: what was paid and isn't left out of the statistics. */
class ReportChartsUseCase @Inject constructor(
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The charts of what the [filter] found [paid]. Their months start on [startDayOfMonth], from the first
     * that has anything, or where the period starts in it, to the running one or where the period ended.
     */
    suspend fun charts(
        filter: ReportFilter,
        paid: List<Transaction>,
        baseCurrency: String,
        startDayOfMonth: Int,
    ): ReportCharts = withContext(dispatchers.io) {
        val counted = paid.countedInStats()
        val range = filter.period?.toRange(startDayOfMonth, timeConverter, timeProvider)
        if (range == null || counted.isEmpty()) return@withContext ReportCharts()

        suspend fun sums(transactions: List<Transaction>) =
            transactionsIncomeExpenseUseCase.incomeExpense(transactions, baseCurrency, filter.accounts)

        val names = filter.categories.associate { it.id to it.name.value }
        val categories = counted.groupBy { it.category }
            .map { (id, own) -> CategorySpend(names[id], sums(own).expense.toDouble()) }
            .filter { it.amount > 0 }
            .sortedByDescending { it.amount }

        val today = timeProvider.localDateNow()
        val days = counted.map { it.time.localDate(timeConverter) }
        val firstMonth = wholeMonth(monthOf(days.min(), startDayOfMonth), startDayOfMonth).monthFirst
        val months = periodMonths(
            first = maxOf(firstMonth, range.from?.localDate(timeConverter) ?: firstMonth),
            last = maxOf(days.max(), minOf(today, range.to?.localDate(timeConverter) ?: today)),
            startDayOfMonth = startDayOfMonth,
        )
        val byYear = months.size > MonthsUpTo
        fun barOf(month: YearMonth) = if (byYear) month.withMonth(1) else month
        fun look(bar: List<PeriodMonth>) = when {
            bar.last().monthLast >= today -> BarLook.NotFinishedYet
            bar.any { it.cut } || (byYear && bar.size < MonthsAYear) -> BarLook.PartOf
            else -> BarLook.Whole
        }
        val byBar = counted.groupBy { barOf(monthOf(it.time.localDate(timeConverter), startDayOfMonth)) }

        ReportCharts(
            categories = categories.toImmutableList(),
            months = months.groupBy { barOf(it.month) }.map { (month, bar) ->
                val own = byBar[month].orEmpty()
                ReportMonth(
                    month = month,
                    sums = sums(own),
                    look = look(bar),
                    incomeKind = incomes(own).totalKind(AmountKind.Income),
                    expensesKind = expenses(own).totalKind(AmountKind.Spending),
                )
            }.toImmutableList(),
            byYear = byYear,
        )
    }
}

/**
 * A report's expenses by category, the largest first, and what came in and went out in each of its [months], or
 * in each year, [byYear], where they're too many.
 */
@Immutable
data class ReportCharts(
    val categories: ImmutableList<CategorySpend> = persistentListOf(),
    val months: ImmutableList<ReportMonth> = persistentListOf(),
    val byYear: Boolean = false,
)

/** A [month]'s [sums], or its year's where it's by year, how their bars are drawn, and what to hide them by. */
@Immutable
data class ReportMonth(
    val month: YearMonth,
    val sums: IncomeExpenseTransferPair,
    val look: BarLook,
    val incomeKind: AmountKind = AmountKind.Income,
    val expensesKind: AmountKind = AmountKind.Spending,
)

// Up to three years a month at a time, as Budgets' range; past them, a year at a time.
private const val MonthsUpTo = 36
private const val MonthsAYear = 12
