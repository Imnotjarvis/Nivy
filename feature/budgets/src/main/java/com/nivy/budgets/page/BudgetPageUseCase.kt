package com.nivy.budgets.page

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.budgets.buckets.yearMonth
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.range.monthPeriod
import com.nivy.budgets.range.spentOf
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.data.model.countedInStats
import com.nivy.data.model.expensesIn
import com.nivy.data.model.leftOutOfStats
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.monthsIn
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * A budget's page over a period: what it spent, counted as the Budget tab counts it, how that splits by
 * category and by account, what it spent a month at a time, and its expenses.
 */
class BudgetPageUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRangeUseCase: BudgetRangeUseCase,
    private val transactionsWithDateDividersUseCase: TransactionsWithDateDividersUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    suspend fun content(
        budget: Budget,
        period: TimePeriod,
        startDayOfMonth: Int,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: AssetCode,
    ): BudgetPageContent = withContext(dispatchers.io) {
        val range = budgetRangeUseCase.bounded(period, startDayOfMonth).toCloseTimeRange()
        val span = spanOf(period, range, startDayOfMonth)
        // Read once: the period's are among them.
        val transactions = transactionRepository.findAllBetween(span.from, span.to)
        val ofPeriod = transactions.filter { it.time in range.from..range.to }
        val expenses = budget.expensesIn(ofPeriod)
        val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
        BudgetPageContent(
            period = period,
            range = range,
            spent = rates.spentOf(budget, ofPeriod),
            limit = budget.limitOver(range, timeConverter, startDayOfMonth),
            leftOut = expenses.leftOutOfStats().sumOf { rates.inBase(it.value) },
            parts = budgetRangeUseCase.ofBudget(budget, span, transactions, rates, startDayOfMonth),
            categories = byCategory(expenses, categories, rates).toImmutableList(),
            accounts = byAccount(expenses, accounts, rates).toImmutableList(),
            paidFrom = expenses.map { it.account.value }.distinct().toImmutableList(),
            history = transactionsWithDateDividersUseCase.withDateDividers(baseCurrency.code, expenses)
                .toImmutableList(),
            baseData = AppBaseData(
                baseCurrency = baseCurrency.code,
                accounts = accounts.toImmutableList(),
                categories = categories.toImmutableList(),
            ),
        )
    }

    // What the page's chart is over: the [range] itself, or, on a month, the [MonthsShown] that end in
    // it, none of them before the first recorded one.
    private suspend fun spanOf(period: TimePeriod, range: ClosedTimeRange, startDayOfMonth: Int): ClosedTimeRange {
        val month = period.yearMonth() ?: return range
        val firstRecorded = budgetRangeUseCase.firstMonth(startDayOfMonth) ?: month
        val first = maxOf(month.minusMonths(MonthsShown - 1), minOf(firstRecorded, month))
        return ClosedTimeRange(
            from = monthPeriod(first).toRange(startDayOfMonth, timeConverter, timeProvider).from(),
            to = range.to,
        )
    }

    // An expense whose category is gone counts as without one, so that the parts add up to the total.
    private suspend fun byCategory(
        expenses: List<Expense>,
        categories: List<Category>,
        rates: BaseCurrencyRates,
    ): List<CategorySpent> {
        val named = categories.associateBy { it.id }
        val ofEach = expenses.groupBy { named[it.category] }
        return (categories + null).mapNotNull { category ->
            ofEach[category]?.let { CategorySpent(category, rates.spent(it), it.toImmutableList()) }
        }.filter { it.amount != 0.0 }.sortedByDescending { it.amount }
    }

    private suspend fun byAccount(
        expenses: List<Expense>,
        accounts: List<Account>,
        rates: BaseCurrencyRates,
    ): List<AccountSpent> {
        val ofEach = expenses.groupBy { it.account }
        return accounts.mapNotNull { account ->
            ofEach[account.id]?.let { AccountSpent(account, rates.spent(it)) }
        }.filter { it.amount != 0.0 }.sortedByDescending { it.amount }
    }

    // What the [expenses] count as spent, as [spentOf] counts a budget's.
    private suspend fun BaseCurrencyRates.spent(expenses: List<Expense>): Double =
        expenses.countedInStats().sumOf { inBase(it.value) }
}

/**
 * What the budget allows over [range]: its amount a month, for each of the range's months as Budgets'
 * range counts them from the day they start on, [startDayOfMonth], a month the range cuts for the share
 * of its days in it. Over a single month, the budget's amount.
 */
internal fun Budget.limitOver(range: ClosedTimeRange, converter: TimeConverter, startDayOfMonth: Int): Double =
    with(converter) {
        amount.value * monthsIn(range.from.toLocalDate(), range.to.toLocalDate(), startDayOfMonth)
    }

// The months a page's chart has when it's on a month: that one and the five before it.
private const val MonthsShown = 6L
