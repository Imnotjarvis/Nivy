package com.nivy.domain.usecase.insights

import com.nivy.base.model.LoanType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.countedInStats
import com.nivy.data.model.expensesIn
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.PeriodMonth
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.monthsIn
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.Weekend
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.fixed
import com.nivy.wallet.domain.pure.spending.median
import com.nivy.wallet.domain.pure.spending.noSpendDays
import com.nivy.wallet.domain.pure.spending.trackedSince
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject

/**
 * The [InsightsPayload] of a period: the totals the screens count, from the same building blocks.
 * Income and spending by bucket as Balance's month counts them (paid, of the accounts in the
 * balance, none left out of the statistics, in the base currency through [BaseCurrencyRates]);
 * habits by Spending.kt's rules, as Balance's habit tiles; budgets as Budgets counts them over a
 * period; this month's salary split from [MonthSplitUseCase]; the balance from
 * [WalletBalanceUseCase]; loans by `Loan.progress`. An amount without a rate counts as nothing.
 */
class InsightsPayloadUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The days a period from [from] to [to] sends: from where tracking started, the first paid
     * transaction's day, when it starts before, or has no start, as all time; to today without an
     * end.
     */
    suspend fun period(from: Instant?, to: Instant?): InsightsPeriod = withContext(dispatchers.io) {
        val today = timeProvider.localDateNow()
        val tracked = transactionRepository.findFirstPaidTime()?.localDate()
        val first = listOfNotNull(from?.localDate(), tracked).maxOrNull() ?: today
        InsightsPeriod(first = first, last = to?.localDate() ?: today)
    }

    /**
     * The payload of the [period]'s days gone by today, a total a bucket as [grouping] says, its
     * months starting on [startDayOfMonth], amounts in [baseCurrency].
     */
    suspend fun payload(
        period: InsightsPeriod,
        grouping: InsightsGrouping,
        startDayOfMonth: Int,
        baseCurrency: String,
    ): InsightsPayload = withContext(dispatchers.io) {
        val today = timeProvider.localDateNow()
        val dateFormat = appPreferences.dateFormat.first()
        val names = BucketNames(today, dateFormat)
        val last = minOf(period.last, today)
        val buckets = insightsBuckets(period.first, last, grouping, startDayOfMonth, today, dateFormat)
        val context = Context(
            baseCurrency = baseCurrency,
            rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency)),
            accounts = accountRepository.findAll(),
            categories = categoryRepository.findAll().associateBy { it.id },
            startDayOfMonth = startDayOfMonth,
            today = today,
            names = names,
        )
        val paid = if (buckets.isEmpty()) {
            emptyList()
        } else {
            val inBalance = context.accounts.filter { it.includeInBalance }.map { it.id }.toSet()
            val to = minOf(endOf(last), timeProvider.utcNow())
            transactionRepository.paidBetween(startOf(period.first), to, inBalance)
        }
        val sums = context.sums(paid, buckets, grouping)
        val purchases = paid.mapNotNull {
            it.toFlow(context.rates, timeConverter, context.categories, context.accounts.associateBy { a -> a.id })
        }.filter { it.purchase }
        val days = generateSequence(period.first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
        val tracked = days.trackedSince(transactionRepository.findFirstPaidTime()?.localDate())
        val wholeMonths = periodMonths(period.first, last, startDayOfMonth).filter { !it.cut && it.monthLast < today }
        InsightsPayload(
            today = today,
            currency = baseCurrency,
            period = period,
            grouping = grouping,
            buckets = buckets,
            income = sums.income,
            spending = sums.spending,
            categories = sums.categories,
            habits = habits(purchases, buckets, tracked, grouping, context),
            budgets = context.budgets(period, wholeMonths),
            split = context.split(),
            planned = context.planned(),
            loans = context.loans(),
            balance = Balance(
                now = cents(walletBalanceUseCase.balance(baseCurrency).toDouble()),
                monthlySpending = wholeMonths.takeIf { it.isNotEmpty() }?.let { months ->
                    cents(months.sumOf { month -> sums.spendingIn(month) } / months.size)
                },
            ),
        )
    }

    /**
     * The habits of the [purchases], as Balance's habit tiles count them: those by choice, the
     * fixed ones, and the [tracked] days without one by choice. None without spending.
     */
    private fun habits(
        purchases: List<Flow>,
        buckets: List<InsightsBucket>,
        tracked: List<LocalDate>,
        grouping: InsightsGrouping,
        context: Context,
    ): Habits? {
        if (purchases.sumOf { it.amount } <= 0 || tracked.isEmpty()) return null
        val chosen = purchases.chosen()
        val chosenSpent = chosen.sumOf { it.amount }
        val counted = buckets.filter { it.counted }.map { it.key }.toSet()
        val byWeekday = DayOfWeek.entries.map { day -> chosen.filter { it.made.dayOfWeek == day }.sumOf { it.amount } }
        return Habits(
            purchases = chosen.size,
            purchasesAverage = counted.takeIf { it.isNotEmpty() }?.let { keys ->
                chosen.count { bucketKey(it.day, grouping, context.startDayOfMonth) in keys }.toDouble() / keys.size
            },
            typical = median(chosen.map { it.amount })?.let(::cents),
            weekendShare = share(chosen.filter { it.made.dayOfWeek in Weekend }.sumOf { it.amount }, chosenSpent),
            busiest = DayOfWeek.entries[byWeekday.indexOf(byWeekday.max())].takeIf { chosenSpent > 0 }
                ?.let(context.names::weekday),
            trackedDays = tracked.size,
            noSpendDays = noSpendDays(tracked, chosen),
            fixed = cents(purchases.fixed().sumOf { it.amount }),
            chosen = cents(chosenSpent),
            biggest = chosen.maxByOrNull { it.amount }?.let {
                BiggestPurchase(cents(it.amount), it.category?.name?.value ?: Unspecified, context.names.day(it.day))
            },
        )
    }

    // The [paid] transactions' income and spending in each of the [buckets], and each category's.
    private suspend fun Context.sums(
        paid: List<Transaction>,
        buckets: List<InsightsBucket>,
        grouping: InsightsGrouping,
    ): Sums {
        val index = buckets.withIndex().associate { (i, bucket) -> bucket.key to i }
        val income = DoubleArray(buckets.size)
        val spending = DoubleArray(buckets.size)
        val byCategory = mutableMapOf<CategoryId?, DoubleArray>()
        val byMonth = mutableMapOf<YearMonth, Double>()
        paid.forEach { transaction ->
            val day = transaction.time.localDate()
            val i = index[bucketKey(day, grouping, startDayOfMonth)] ?: return@forEach
            when (transaction) {
                is Income -> income[i] += rates.inBase(transaction.value)
                is Expense -> {
                    val amount = rates.inBase(transaction.value)
                    spending[i] += amount
                    byCategory.getOrPut(transaction.category) { DoubleArray(buckets.size) }[i] += amount
                    val month = monthOf(day, startDayOfMonth)
                    byMonth[month] = (byMonth[month] ?: 0.0) + amount
                }
                else -> Unit
            }
        }
        val categorySpending = byCategory.entries
            .map { (id, values) -> (id?.let(categories::get)?.name?.value ?: Unspecified) to values.map(::cents) }
            .filter { (_, values) -> values.sum() > 0 }
            .sortedByDescending { (_, values) -> values.sum() }
            .mapIndexed { i, (name, values) -> CategorySpending(id = "c.${i + 1}", name = name, values = values) }
        return Sums(income.map(::cents), spending.map(::cents), categorySpending, byMonth)
    }

    /**
     * The budgets over the [period], as Budgets counts them: the expenses of every account, each
     * budget allowing its amount for each of the period's months; over in the [wholeMonths]
     * finished, when they spent more than its amount.
     */
    private suspend fun Context.budgets(period: InsightsPeriod, wholeMonths: List<PeriodMonth>): Budgets? {
        val budgets = budgetRepository.findAll().sortedBy { it.orderNum }
        if (budgets.isEmpty() || period.days == 0L) return null
        val expenses = transactionRepository.findAllBetween(startOf(period.first), endOf(period.last))
            .filter { it.settled }
        val months = monthsIn(period.first, period.last, startDayOfMonth)
        return Budgets(
            months = wholeMonths.size,
            items = budgets.mapIndexed { i, budget ->
                suspend fun spent(within: List<Transaction>) =
                    budget.expensesIn(within).countedInStats().sumOf { rates.inBase(it.value) }
                BudgetFigures(
                    id = "budget.${i + 1}",
                    name = categoryNames(budget) ?: AllSpending,
                    limit = cents(budget.amount.value * months),
                    spent = cents(spent(expenses)),
                    overMonths = wholeMonths.count { month ->
                        spent(expenses.filter { it.time.localDate() in month.first..month.last }) > budget.amount.value
                    },
                )
            },
        )
    }

    // The [budget]'s categories' names, as a list in words; null for one with none picked,
    // sent as All spending.
    private fun Context.categoryNames(budget: Budget): String? =
        budget.categories.mapNotNull { categories[it]?.name?.value }.takeIf { it.isNotEmpty() }?.let(::inWords)

    /** This month's salary split, as Budgets splits it; none without a salary. */
    private suspend fun Context.split(): SalarySplit? {
        val month = thisMonth()
        val range = ClosedTimeRange(startOf(month.monthFirst), endOf(month.monthLast))
        val paid = transactionRepository.findAllBetween(range.from, range.to).filter { it.settled }
        val split = monthSplitUseCase.split(
            range = range,
            paid = paid,
            accounts = accounts,
            categories = categories.values.toList(),
            baseCurrency = baseCurrency,
        )
        if (split.salary <= 0) return null
        return SalarySplit(
            month = monthName(month),
            salary = cents(split.salary),
            bills = cents(split.bills.total),
            setAside = cents(split.setAside),
            investments = cents(split.investments.total),
            spendingMoney = cents(split.free),
        )
    }

    /**
     * What's planned from tomorrow to this month's last day, as Balance counts what's planned by
     * then; none when nothing is.
     */
    private suspend fun Context.planned(): Planned? {
        val until = thisMonth().monthLast
        val tomorrow = today.plusDays(1)
        // On the month's last day nothing's left of it.
        val due = if (tomorrow.isAfter(until)) {
            emptyList()
        } else {
            transactionRepository.findAllDueToBetween(startOf(tomorrow), endOf(until)).filter { !it.settled }
        }
        val out = due.filterIsInstance<Expense>().mapNotNull { rates.inBaseOrNull(it.value) }
        val coming = due.filterIsInstance<Income>().mapNotNull { rates.inBaseOrNull(it.value) }
        return if (out.isEmpty() && coming.isEmpty()) {
            null
        } else {
            Planned(names.day(until), out.size, cents(out.sum()), coming.size, cents(coming.sum()))
        }
    }

    /** What's left of the open loans, in the base currency, as Loans' tiles count them. */
    private suspend fun Context.loans(): OpenLoans? {
        var loans = OpenLoans(owe = 0.0, oweCount = 0, owed = 0.0, owedCount = 0)
        val currencies = accounts.associate { it.id to it.asset }
        loanRepository.findAll().forEach { loan ->
            val progress = loan.progress(loanRepository.findRecordsByLoanId(loan.id))
            if (progress.paidOff) return@forEach
            // Each loan is in its account's currency.
            val left = rates.inBase(progress.left, loan.account?.let(currencies::get) ?: AssetCode.unsafe(baseCurrency))
            loans = when (loan.type) {
                LoanType.BORROW -> loans.copy(owe = loans.owe + left, oweCount = loans.oweCount + 1)
                LoanType.LEND -> loans.copy(owed = loans.owed + left, owedCount = loans.owedCount + 1)
            }
        }
        return loans.takeIf { it.oweCount + it.owedCount > 0 }
            ?.let { it.copy(owe = cents(it.owe), owed = cents(it.owed)) }
    }

    private fun Context.thisMonth(): PeriodMonth = periodMonths(today, today, startDayOfMonth).single()

    // A month's name, as a bucket of it is named.
    private fun Context.monthName(month: PeriodMonth): String = if (startDayOfMonth == 1) {
        names.month(month.monthFirst)
    } else {
        names.days(month.monthFirst, month.monthLast)
    }

    private fun startOf(day: LocalDate): Instant = with(timeConverter) { day.atStartOfDay().toUTC() }

    private fun endOf(day: LocalDate): Instant = with(timeConverter) { day.atTime(LocalTime.MAX).toUTC() }

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }

    /** What a payload is made with, read once. */
    private class Context(
        val baseCurrency: String,
        val rates: BaseCurrencyRates,
        val accounts: List<Account>,
        val categories: Map<CategoryId, Category>,
        val startDayOfMonth: Int,
        val today: LocalDate,
        val names: BucketNames,
    )

    /** The sums by bucket, each category's, and the spending in each month. */
    private class Sums(
        val income: List<Double>,
        val spending: List<Double>,
        val categories: List<CategorySpending>,
        private val byMonth: Map<YearMonth, Double>,
    ) {
        fun spendingIn(month: PeriodMonth): Double = byMonth[month.month] ?: 0.0
    }

    private companion object {
        // What the app calls spending without a category.
        const val Unspecified = "Unspecified"

        // A budget with no category picked, which Budgets counts all spending in.
        const val AllSpending = "All spending"
    }
}

/** Names as a list in words: "Groceries", "Groceries and Eating out", "Rent, Groceries and Eating out". */
internal fun inWords(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names.single()
    else -> "${names.dropLast(1).joinToString(", ")} and ${names.last()}"
}
