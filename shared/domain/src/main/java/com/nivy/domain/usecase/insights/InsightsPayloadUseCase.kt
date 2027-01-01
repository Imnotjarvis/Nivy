package com.nivy.domain.usecase.insights

import com.nivy.base.model.LoanType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.countedInStats
import com.nivy.data.model.expensesIn
import com.nivy.data.model.getFromValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.domain.usecase.split.Carried
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.PeriodMonth
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.data.monthsIn
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.forecast.lowestAhead
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.RunwayMonths
import com.nivy.wallet.domain.pure.spending.Weekend
import com.nivy.wallet.domain.pure.spending.categoryShifts
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.fixed
import com.nivy.wallet.domain.pure.spending.median
import com.nivy.wallet.domain.pure.spending.noSpendDays
import com.nivy.wallet.domain.pure.spending.runway
import com.nivy.wallet.domain.pure.spending.trackedSince
import com.nivy.wallet.domain.pure.spending.trackedWhole
import com.nivy.wallet.utils.withDayOfMonthSafe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * The [InsightsPayload] of a period: the totals the screens count, from the same building blocks.
 * Income and spending by bucket as Balance's month counts them (paid, of the accounts in the
 * balance, none left out of the statistics, in the base currency through [BaseCurrencyRates]);
 * habits by Spending.kt's rules, as Balance's habit tiles and Trends' months, over the period and
 * by bucket; budgets as Budgets counts them over a period, and by bucket. Then, as of today whatever
 * the period: this month so far as Balance's pace counts it; the categories that changed the most
 * over the months before it, by Trends' [categoryShifts]; its salary split from [MonthSplitUseCase],
 * with what's spent and left of its spending money, and what earlier months went over from
 * [CarriedOverUseCase]; the balance from [WalletBalanceUseCase], how long it lasts by Balance's
 * [runway], and each day of it to the month's end as Balance's month counts it, with its
 * [lowestAhead]; loans by `Loan.progress`. An amount without a rate counts as nothing, and the
 * payload says which currencies have none and what of the period they left out.
 */
class InsightsPayloadUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val countedDueUseCase: CountedDueUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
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
        val tracked = transactionRepository.findFirstPaidTime()?.localDate(timeConverter)
        val first = listOfNotNull(from?.localDate(timeConverter), tracked).maxOrNull() ?: today
        InsightsPeriod(first = first, last = to?.localDate(timeConverter) ?: today)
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
        val accounts = accountRepository.findAll()
        val context = Context(
            baseCurrency = baseCurrency,
            rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency)),
            accounts = accounts,
            categories = categoryRepository.findAll().associateBy { it.id },
            startDayOfMonth = startDayOfMonth,
            today = today,
            names = names,
        )
        val paid = if (buckets.isEmpty()) emptyList() else context.paidBetween(period.first, last)
        val sums = context.sums(paid, buckets, grouping)
        val purchases = context.purchases(paid)
        val days = generateSequence(period.first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
        val trackedFrom = transactionRepository.findFirstPaidTime()?.localDate(timeConverter)
        val tracked = days.trackedSince(trackedFrom)
        val wholeMonths = periodMonths(period.first, last, startDayOfMonth).filter { !it.cut && it.monthLast < today }
        val balance = walletBalanceUseCase.balance(baseCurrency).toDouble()
        val payload = InsightsPayload(
            today = today,
            currency = baseCurrency,
            monthStartDay = startDayOfMonth,
            period = period,
            grouping = grouping,
            buckets = buckets,
            income = sums.income,
            spending = sums.spending,
            bucketHabits = bucketHabits(purchases, buckets, grouping, startDayOfMonth),
            categories = sums.categories,
            habits = habits(purchases, buckets, tracked, grouping, context),
            budgets = context.budgets(period, wholeMonths, buckets, grouping),
            accounts = AccountCounts(inBalance = context.inBalance.size, all = accounts.size),
            missingRates = null,
            soFar = context.soFar(trackedFrom),
            shifts = context.shifts(trackedFrom),
            split = context.split(),
            planned = context.planned(),
            ahead = context.ahead(now = balance),
            loans = context.loans(),
            balance = Balance(now = cents(balance), runway = runway(balance, context.monthlySpending(trackedFrom))),
        )
        // What had no rate, once every amount is counted.
        payload.copy(missingRates = context.missingRates(paid, buckets, grouping))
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

    /**
     * Each bucket's habits of the [purchases] in it, as Trends counts a month's: those by choice, how
     * many, the typical one and what they came to, and the fixed ones'.
     */
    private fun bucketHabits(
        purchases: List<Flow>,
        buckets: List<InsightsBucket>,
        grouping: InsightsGrouping,
        startDayOfMonth: Int,
    ): BucketHabits {
        val byBucket = purchases.groupBy { bucketKey(it.day, grouping, startDayOfMonth) }
        val inBuckets = buckets.map { byBucket[it.key].orEmpty() }
        return BucketHabits(
            purchases = inBuckets.map { it.chosen().size },
            typical = inBuckets.map { inBucket -> median(inBucket.chosen().map { it.amount })?.let(::cents) },
            fixed = inBuckets.map { inBucket -> cents(inBucket.fixed().sumOf { it.amount }) },
            chosen = inBuckets.map { inBucket -> cents(inBucket.chosen().sumOf { it.amount }) },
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
        paid.forEach { transaction ->
            val key = bucketKey(transaction.time.localDate(timeConverter), grouping, startDayOfMonth)
            val i = index[key] ?: return@forEach
            when (transaction) {
                is Income -> income[i] += rates.inBase(transaction.value)
                is Expense -> {
                    val amount = rates.inBase(transaction.value)
                    spending[i] += amount
                    byCategory.getOrPut(transaction.category) { DoubleArray(buckets.size) }[i] += amount
                }
                else -> Unit
            }
        }
        val categorySpending = byCategory.entries
            .map { (id, values) -> id?.let(categories::get) to values.map(::cents) }
            .filter { (_, values) -> values.sum() > 0 }
            .sortedByDescending { (_, values) -> values.sum() }
            .mapIndexed { i, (category, values) ->
                CategorySpending(
                    id = "c.${i + 1}",
                    name = category?.name?.value ?: Unspecified,
                    values = values,
                    color = category?.color,
                    category = category?.id,
                )
            }
        return Sums(income.map(::cents), spending.map(::cents), categorySpending)
    }

    /**
     * The budgets over the [period], as Budgets counts them: the expenses of every account, each
     * budget allowing its amount for each of the period's months; over in the [wholeMonths]
     * finished, when they spent more than its amount. What each spent in each of the [buckets] is
     * counted the same way. What a card charges on a day after today, which the period can reach,
     * counts in the bucket that day falls in, the running month's or year's, as Budgets counts it;
     * a day after today has no bucket of its own.
     */
    private suspend fun Context.budgets(
        period: InsightsPeriod,
        wholeMonths: List<PeriodMonth>,
        buckets: List<InsightsBucket>,
        grouping: InsightsGrouping,
    ): Budgets? {
        val budgets = budgetRepository.findAll().sortedBy { it.orderNum }
        if (budgets.isEmpty() || period.days == 0L) return null
        val expenses = transactionRepository.findAllBetween(startOf(period.first), endOf(period.last))
            .filter { it.settled }
        val inBuckets = expenses.groupBy { bucketKey(it.time.localDate(timeConverter), grouping, startDayOfMonth) }
        val inMonths = expenses.groupBy { monthOf(it.time.localDate(timeConverter), startDayOfMonth) }
        val months = monthsIn(period.first, period.last, startDayOfMonth)
        return Budgets(
            months = wholeMonths.size,
            items = budgets.mapIndexed { i, budget ->
                suspend fun spent(within: List<Transaction>) =
                    budget.expensesIn(within).countedInStats().sumOf { rates.inBase(it.value) }
                BudgetFigures(
                    id = "budget.${i + 1}",
                    name = categoryNames(budget) ?: AllSpending,
                    amount = cents(budget.amount.value),
                    limit = cents(budget.amount.value * months),
                    spent = cents(spent(expenses)),
                    overMonths = wholeMonths.count { spent(inMonths[it.month].orEmpty()) > budget.amount.value },
                    byBucket = buckets.map { cents(spent(inBuckets[it.key].orEmpty())) },
                    everyAccount = budget.accounts.isEmpty(),
                )
            },
        )
    }

    // The [budget]'s categories' names, as a list in words; null for one with none picked,
    // sent as All spending.
    private fun Context.categoryNames(budget: Budget): String? =
        budget.categories.mapNotNull { categories[it]?.name?.value }.takeIf { it.isNotEmpty() }?.let(::inWords)

    /**
     * This month's salary split, as Budgets splits it, and what's spent and left of its spending
     * money, as the Budgets tab and the Balance screen's month count them: what earlier months went
     * over, where Budgets carries them over, takes from what's left. None without a salary.
     */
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
        val carried = carriedOverUseCase.carriedInto(
            running = month.month,
            startDayOfMonth = startDayOfMonth,
            accounts = accounts,
            categories = categories.values.toList(),
            baseCurrency = baseCurrency,
        )
        val before = carried?.amount ?: 0.0
        return SalarySplit(
            month = monthsName(month.monthFirst, month.monthLast),
            salary = cents(split.salary),
            bills = cents(split.bills.total),
            setAside = cents(split.setAside),
            investments = cents(split.investments.total),
            spendingMoney = cents(split.free),
            spent = cents(split.spent),
            chargedLater = cents(split.chargedLater),
            over = carried?.let { monthsOver(it, month) },
            left = cents(split.leftWith(before)),
            daysLeft = split.daysLeft,
            leftADay = split.leftADayWith(before)?.let(::cents),
        )
    }

    // How far the months [carried] into the running [month] went over, to the cent; null when they didn't.
    private fun Context.monthsOver(carried: Carried, month: PeriodMonth): MonthsOver? {
        val amount = cents(-carried.amount)
        if (amount <= 0) return null
        val firstDay = carried.first.atDay(1).withDayOfMonthSafe(startDayOfMonth)
        return MonthsOver(
            amount = amount,
            first = carried.first,
            last = month.month.minusMonths(1),
            name = monthsName(firstDay, month.monthFirst.minusDays(1)),
        )
    }

    /**
     * What's planned from tomorrow to this month's last day, of every account, each payment by the
     * day it counts on; none when nothing is.
     */
    private suspend fun Context.planned(): Planned? {
        val until = thisMonth().monthLast
        val tomorrow = today.plusDays(1)
        // On the month's last day nothing's left of it.
        val due = if (tomorrow.isAfter(until)) {
            emptyList()
        } else {
            countedDueUseCase.due(startOf(tomorrow), endOf(until))
        }
        val out = due.filterIsInstance<Expense>().mapNotNull { rates.inBaseOrNull(it.value) }
        val coming = due.filterIsInstance<Income>().mapNotNull { rates.inBaseOrNull(it.value) }
        return if (out.isEmpty() && coming.isEmpty()) {
            null
        } else {
            Planned(names.day(until), out.size, cents(out.sum()), coming.size, cents(coming.sum()))
        }
    }

    /**
     * The balance from today to this month's last day, as the Balance screen's month counts it:
     * today's is the wallet [now], and each day after it the one [balancesAhead] has. The lowest of
     * the days after today, by Balance's [lowestAhead]. None on the month's last day, or when no day
     * ahead differs from today.
     */
    private suspend fun Context.ahead(now: Double): BalanceAhead? {
        val month = thisMonth()
        val days = generateSequence(today) { it.plusDays(1) }.takeWhile { !it.isAfter(month.monthLast) }.toList()
        val balances = listOf(now) + balancesAhead(days.drop(1), month)
        // On the month's last day nothing's ahead of today, so nothing differs from it.
        if (balances.all { cents(it) == cents(now) }) return null
        val lowest = lowestAhead(days, balances, actualDays = 1)
        return BalanceAhead(
            until = names.day(month.monthLast),
            end = cents(balances.last()),
            lowest = lowest?.let { LowestBalance(cents(it.amount), names.day(it.day)) },
        )
    }

    /**
     * Each of the [days] ahead's balance at its end, as the Balance screen's month counts a day
     * ahead: the wallet then, which holds what's paid but charged on a later day, with what the planned
     * payments still due that count from the [month]'s first day to then, those overdue too, move it by.
     */
    private suspend fun Context.balancesAhead(days: List<LocalDate>, month: PeriodMonth): List<Double> {
        if (days.isEmpty()) return emptyList()
        val from = startOf(month.monthFirst)
        val due = countedDueUseCase.balanceMoves(from, endOf(month.monthLast), inBalance, rates)
        val ends = days.map { endOf(it) }
        return walletBalanceUseCase.balances(baseCurrency, ends).zip(ends) { wallet, end ->
            wallet + due.filter { !it.time.isAfter(end) }.sumOf { it.amount }
        }
    }

    /**
     * This month so far, as Balance's pace counts it: the purchases out of the accounts in the
     * balance from the month's first day to now, and the month before's to the same day of it, when
     * it has as many days and was tracked from its first, tracking having started on [trackedFrom].
     */
    private suspend fun Context.soFar(trackedFrom: LocalDate?): SoFar {
        val month = thisMonth()
        val before = monthsBefore(1).single()
        val sameDay = before.monthFirst.plusDays(ChronoUnit.DAYS.between(month.monthFirst, today))
        val tracked = trackedFrom != null && !trackedFrom.isAfter(before.monthFirst)
        return SoFar(
            first = month.monthFirst,
            last = today,
            spent = cents(spentBetween(month.monthFirst, today)),
            lastMonth = sameDay.takeIf { tracked && !it.isAfter(before.monthLast) }?.let { day ->
                SameDayLastMonth(before.monthFirst, day, names.day(day), cents(spentBetween(before.monthFirst, day)))
            },
        )
    }

    /**
     * The categories whose spending changed the most, as Trends counts its biggest changes: the
     * purchases out of the accounts in the balance in the 6 full months before this one, the last 3
     * against the 3 before, a month that began before tracking did, on [trackedFrom], left out. None
     * without 6 such months.
     */
    private suspend fun Context.shifts(trackedFrom: LocalDate?): Shifts? {
        val months = monthsBefore(2 * ChangeMonths)
        val purchases = purchases(paidBetween(months.first().monthFirst, months.last().monthLast))
        val shifts = categoryShifts(months.map { it.days() }, purchases, trackedFrom)
        return Shifts(
            before = shiftMonths(months.take(ChangeMonths)),
            after = shiftMonths(months.takeLast(ChangeMonths)),
            items = shifts.map { shift ->
                ShiftFigures(
                    name = shift.category?.name?.value ?: Unspecified,
                    before = cents(shift.before),
                    after = cents(shift.average),
                    change = shift.change,
                )
            },
        ).takeIf { shifts.isNotEmpty() }
    }

    // The [months], from the first's first day to the last's last, named as buckets of them are.
    private fun Context.shiftMonths(months: List<PeriodMonth>): ShiftMonths {
        val first = months.first().monthFirst
        val last = months.last().monthLast
        return ShiftMonths(first, last, monthsName(first, last))
    }

    // What the purchases out of the accounts in the balance came to from [first] to [last], to now at most.
    private suspend fun Context.spentBetween(first: LocalDate, last: LocalDate): Double =
        purchases(paidBetween(first, last)).sumOf { it.amount }

    /**
     * What went out of the accounts in the balance in each of the [RunwayMonths] months before this
     * one, the latest first, as Balance's runway counts it: every expense, in the base currency, a month
     * that began before tracking did, on [trackedFrom], left out.
     */
    private suspend fun Context.monthlySpending(trackedFrom: LocalDate?): List<Double> {
        val months = monthsBefore(RunwayMonths).filter { trackedWhole(it.monthFirst, trackedFrom) }
        if (months.isEmpty()) return emptyList()
        val expenses = paidBetween(months.first().monthFirst, months.last().monthLast).filterIsInstance<Expense>()
        return months.reversed().map { month ->
            expenses.filter { it.time.localDate(timeConverter) in month.monthFirst..month.monthLast }
                .sumOf { rates.inBase(it.value) }
        }
    }

    /**
     * The currencies without a rate among all the payload counted, the accounts in the balance's
     * too, and how many of the [paid] income and expenses in the [buckets] were in them, and where;
     * none when every currency has a rate.
     */
    private suspend fun Context.missingRates(
        paid: List<Transaction>,
        buckets: List<InsightsBucket>,
        grouping: InsightsGrouping,
    ): MissingRates? {
        accounts.filter { it.includeInBalance }.forEach { rates.factor(it.asset) }
        val missing = rates.missing
        if (missing.isEmpty()) return null
        val keys = buckets.map { it.key }.toSet()
        val leftOut = paid.filter { it is Income || it is Expense }
            .filter { it.getFromValue().asset in missing }
            .map { bucketKey(it.time.localDate(timeConverter), grouping, startDayOfMonth) }
            .filter { it in keys }
        return MissingRates(
            currencies = missing.map { it.code }.sorted(),
            leftOut = leftOut.size,
            buckets = buckets.map { it.key }.filter { it in leftOut },
        )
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

    // A month's days, from its first to its last.
    private fun PeriodMonth.days(): List<LocalDate> =
        generateSequence(monthFirst) { it.plusDays(1) }.takeWhile { !it.isAfter(monthLast) }.toList()

    // The [count] full months before this one, oldest first.
    private fun Context.monthsBefore(count: Int): List<PeriodMonth> {
        val month = thisMonth()
        val first = month.month.minusMonths(count.toLong()).atDay(1).withDayOfMonthSafe(startDayOfMonth)
        return periodMonths(first, month.monthFirst.minusDays(1), startDayOfMonth)
    }

    // The paid transactions of the accounts in the balance, as the stats screens count them, from
    // [first] to [last], to now at most.
    private suspend fun Context.paidBetween(first: LocalDate, last: LocalDate): List<Transaction> =
        transactionRepository.paidBetween(startOf(first), minOf(endOf(last), timeProvider.utcNow()), inBalance)

    // The purchases among the [transactions], as flows in the base currency.
    private suspend fun Context.purchases(transactions: List<Transaction>): List<Flow> =
        transactions.mapNotNull { it.toFlow(rates, timeConverter, categories, byId) }.filter { it.purchase }

    // Whole months by name, from the [first]'s first day to the [last] day of the last, one alone as a
    // bucket of it is: "November", "June to October", or their days where months start on another day.
    private fun Context.monthsName(first: LocalDate, last: LocalDate): String = when {
        startDayOfMonth != 1 -> names.days(first, last)
        YearMonth.from(first) == YearMonth.from(last) -> names.month(first)
        else -> "${names.month(first)} to ${names.month(last)}"
    }

    private fun startOf(day: LocalDate): Instant = with(timeConverter) { day.atStartOfDay().toUTC() }

    private fun endOf(day: LocalDate): Instant = with(timeConverter) { day.atTime(LocalTime.MAX).toUTC() }

    /** What a payload is made with, read once: the accounts, by id, and those [inBalance]. */
    private class Context(
        val baseCurrency: String,
        val rates: BaseCurrencyRates,
        val accounts: List<Account>,
        val categories: Map<CategoryId, Category>,
        val startDayOfMonth: Int,
        val today: LocalDate,
        val names: BucketNames,
    ) {
        val byId: Map<AccountId, Account> = accounts.associateBy { it.id }
        val inBalance: Set<AccountId> = accounts.filter { it.includeInBalance }.map { it.id }.toSet()
    }

    /** The sums by bucket, and each category's. */
    private class Sums(val income: List<Double>, val spending: List<Double>, val categories: List<CategorySpending>)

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
