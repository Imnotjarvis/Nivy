package com.nivy.balance.usecase

import com.nivy.balance.detail.BudgetMonth
import com.nivy.balance.detail.CardCharges
import com.nivy.balance.detail.FreeToSpend
import com.nivy.balance.detail.Holding
import com.nivy.balance.detail.Holdings
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.MonthOutlook
import com.nivy.balance.detail.Pace
import com.nivy.balance.detail.PastMonth
import com.nivy.balance.detail.Unusual
import com.nivy.balance.detail.Upcoming
import com.nivy.balance.detail.freeToSpend
import com.nivy.balance.detail.habits
import com.nivy.balance.detail.monthOutlook
import com.nivy.balance.detail.unusual
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.data.model.expensesIn
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.leftOutOfStats
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.planned.DueMove
import com.nivy.domain.usecase.spending.leftOutFlow
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.domain.usecase.split.Carried
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month as PeriodMonth
import com.nivy.wallet.data.model.MonthBefore
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.monthBefore
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.chart.chartPoints
import com.nivy.wallet.domain.pure.chart.chartStep
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.forecast.lowestAhead
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.RunwayMonths
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.comparedKind
import com.nivy.wallet.domain.pure.spending.fixed
import com.nivy.wallet.domain.pure.spending.runway
import com.nivy.wallet.domain.pure.spending.totalKind
import com.nivy.wallet.domain.pure.spending.trackedWhole
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.domain.pure.transaction.netKind
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.domain.pure.util.roundNicely
import com.nivy.wallet.domain.pure.util.sizeEdges
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject
import kotlin.random.Random

/**
 * The Balance page's [MonthDetail] of a period, from the accounts in the balance, amounts in
 * the base currency. Its balance a step at a time is the wallet's, as the page's active balance
 * is, and ahead it adds what's due as the balance after planned payments does.
 */
class MonthDetailUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val countedDueUseCase: CountedDueUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val monthSplitUseCase: MonthSplitUseCase,
    private val carriedOverUseCase: CarriedOverUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    suspend fun detail(period: TimePeriod, startDayOfMonth: Int, baseCurrency: String): MonthDetail =
        withContext(dispatchers.io) {
            val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
            val now = timeProvider.utcNow()
            val first = transactionRepository.findFirstPaidTime()?.localDate(timeConverter)
            val range = bounded(period.toRange(startDayOfMonth, timeConverter, timeProvider), first)
            val days = range.days(timeConverter)
            val today = timeProvider.localDateNow().takeIf { it in days }
            val elapsed = when {
                today != null -> days.takeWhile { !it.isAfter(today) }
                range.to().isBefore(now) -> days
                else -> emptyList()
            }
            val points = Points(days, elapsed)
            val actualPoints = points.actual
            val accounts = accountRepository.findAll()
            val categories = categoryRepository.findAll()
            val inBalance = accounts.filter { it.includeInBalance }
            val upToNow = minOf(range.to(), now)
            val month = Month(
                period = period,
                startDayOfMonth = startDayOfMonth,
                now = now,
                days = days,
                today = today,
                elapsed = elapsed,
                first = first,
                rates = rates,
                names = Names(accounts.associateBy { it.id }, categories.associateBy { it.id }),
                // What the detail looks back on, read once: the months before the period, to its end.
                paid = PaidTransactions(inBalance, lookBackFrom(period, startDayOfMonth, range), range.to()),
            )
            // Those left out of the statistics count in the balances only: the detail says what they were.
            val paidAll = month.paid.between(range.from(), upToNow)
            val paid = paidAll.countedInStats()
            val spends = month.purchases(paid)
            val spendsByPoint = points.within(spends)
            val income = paid.filterIsInstance<Income>().sumOf { rates.inBase(it.value) }
            val outgoing = paid.filterIsInstance<Expense>().sumOf { rates.inBase(it.value) }
            // Paid already but dated after now, as a card's purchases are until the card charges them: not spent
            // so far, they count with what's due, in what's ahead and in what's fixed.
            val datedAhead = month.paid.between(maxOf(range.from(), now.plusMillis(1)), range.to())
            // As the spending and the income count them: a loan's money is no purchase, but it came in.
            val left = paidAll.leftOutOfStats()
            val purchasesLeftOut = month.leftOutPurchases(left)
            val incomeLeftOut = left.filterIsInstance<Income>()

            // What's due in the accounts in the balance and counts from the current month's start, overdue
            // too, as the balance after planned payments has it.
            val currentStart = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
                .toRange(startDayOfMonth, timeConverter, timeProvider).from()
            val startOfToday = with(timeConverter) { timeProvider.localDateNow().atStartOfDay().toUTC() }
            val dueMoves = countedDueUseCase.balanceMovesBy(
                to = range.to(),
                monthStart = currentStart,
                startOfToday = startOfToday,
                accounts = inBalance.map { it.id }.toSet(),
                rates = rates,
            )
            val (startBalance, balances) = balances(range.from(), points, baseCurrency, now, dueMoves)

            val due = dueMoves.map { it.payment }.filterIsInstance<Expense>()
            val dueInPeriod = due.filter { range.includes(it.time) }
            // Coming up lists what's due in the period from today on, of every account, by its due day.
            val ahead = transactionRepository.findAllDueToBetween(maxOf(range.from(), startOfToday), range.to())
                .filter { !it.settled }.sortedBy { it.time }
            val before = month.before()
            val holdings = holdings(inBalance, rates)
            // The budgets count the month's expenses as Budgets does, of every account. Their limits are
            // a month's, as is the salary Free to spend spends from: neither is set against other periods.
            val budgets = budgetRepository.findAll().takeIf { period.month != null }.orEmpty()
            val inMonth = month.paid.ofEveryAccount(range.from(), range.to())
            val split = month.split(range, inMonth, accounts, categories, baseCurrency)
            val free = split?.freeToSpend(month.carriedInto(split, accounts, categories, baseCurrency))
            val outlook = month.outlook(points.step, balances, spends, due, datedAhead, free)
            val unusual = month.unusualSoFar(spends)

            MonthDetail(
                range = range.toCloseTimeRange(),
                days = days.toImmutableList(),
                step = points.step,
                points = points.starts.toImmutableList(),
                today = today,
                balances = balances.toImmutableList(),
                actualPoints = actualPoints,
                sinceStart = if (today != null && actualPoints > 0) {
                    balances[actualPoints - 1] - startBalance
                } else {
                    null
                },
                lowest = if (today != null) lowestAhead(points.closing, balances, actualPoints) else null,
                freeToSpend = free,
                needsSalary = split != null && split.salary <= 0 && !split.fromIncome && split.daysLeft > 0,
                budgets = budgets.map { budget ->
                    BudgetMonth(
                        name = budget.name.value,
                        limit = budget.amount.value,
                        spent = budget.expensesIn(inMonth).countedInStats().sumOf { rates.inBase(it.value) },
                    )
                }.toImmutableList(),
                comingUp = ahead.take(ComingUpListed).map { month.upcoming(it) }.toImmutableList(),
                moreComingUp = (ahead.size - ComingUpListed).coerceAtLeast(0),
                spentByPoint = spendsByPoint.map { inPoint -> inPoint.sumOf { it.amount } }.toImmutableList(),
                spentKindByPoint = spendsByPoint.map { it.totalKind(AmountKind.Spending) }.toImmutableList(),
                plannedDays = due.map { it.time.localDate(timeConverter) }
                    .filter { day -> today != null && day.isAfter(today) && day in days }
                    .toImmutableSet(),
                pace = before?.let { month.pace(it, spends, forecast = outlook != null) },
                habits = habits(
                    spends = spends,
                    elapsed = elapsed,
                    trackedSince = month.first,
                    income = income,
                    outgoing = outgoing,
                    plannedFixed = month.purchases(dueInPeriod + datedAhead).fixed().map { it.amount },
                    previous = before?.compared.orEmpty()
                        .groupBy { it.category }
                        .mapValues { (_, inCategory) -> inCategory.sumOf { it.amount } },
                    edges = sizeEdges(rates.factor(AssetCode.EUR) ?: 1.0),
                ),
                holdings = holdings,
                runway = runway(holdings.balance, month.monthlySpending()),
                outlook = outlook,
                unusual = unusual,
                leftOut = LeftOut(
                    spending = purchasesLeftOut.sumOf { it.amount },
                    income = incomeLeftOut.sumOf { rates.inBase(it.value) },
                ),
                spendingLeftOutKind = purchasesLeftOut.totalKind(AmountKind.Spending),
                incomeLeftOutKind = incomeLeftOut.totalKind(AmountKind.Income),
                savedKind = paid.netKind(AmountKind.Flow),
            )
        }

    /**
     * The [range] with both ends: without a first, from the [first] paid transaction's day, or today
     * with none; its last as [lastMoment] has it.
     */
    private fun bounded(range: FromToTimeRange, first: LocalDate?): FromToTimeRange {
        val from = range.from ?: startOf(first ?: timeProvider.localDateNow())
        return FromToTimeRange(from, range.copy(from = from).lastMoment(timeConverter, timeProvider))
    }

    /**
     * The balance just before the period, which starts at [from], and each of the [points]' at its
     * closing day's end: the wallet's for those begun by today, to now at most; for those ahead, with
     * what's due by then, [dueMoves], added.
     */
    private suspend fun balances(
        from: Instant,
        points: Points,
        baseCurrency: String,
        now: Instant,
        dueMoves: List<DueMove>,
    ): Pair<Double, List<Double>> {
        val ends = points.closing.map(::endOf)
        val begun = ends.take(points.actual).map { minOf(it, now) }
        val ahead = ends.drop(points.actual)
        val wallet = walletBalanceUseCase.balances(baseCurrency, listOf(from.minusMillis(1)) + begun + ahead)
        val due = begun.map { 0.0 } + ahead.map { end -> dueMoves.filter { it.time <= end }.sumOf { it.amount } }
        return wallet.first() to wallet.drop(1).zip(due, Double::plus)
    }

    /**
     * Free to spend spends from the Budget tab's spending money: the current month's split, from its
     * [paid] transactions of every account, transfers too, as Budgets reads them. Only for a month,
     * the salary being a month's, while it runs.
     */
    private suspend fun Month.split(
        range: FromToTimeRange,
        paid: List<Transaction>,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): MonthSplit? {
        if (today == null || period.month == null) return null
        return monthSplitUseCase.split(
            range = range.toCloseTimeRange(),
            paid = paid,
            accounts = accounts,
            categories = categories,
            baseCurrency = baseCurrency,
        )
    }

    // What earlier months carry into the running one, whose [split] this is: asked for only with a
    // salary, without which there's nothing to spend.
    private suspend fun Month.carriedInto(
        split: MonthSplit,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): Carried? {
        if (split.salary <= 0) return null
        return carriedOverUseCase.carriedInto(
            running = YearMonth.from(split.firstDay),
            startDayOfMonth = startDayOfMonth,
            accounts = accounts,
            categories = categories,
            baseCurrency = baseCurrency,
        )
    }

    /**
     * The paid transactions, read once from [from] to [to] and then sliced in memory; a range
     * reaching outside it is read on its own. [between] slices those of the [accounts] in the
     * balance, as the stats screens count them, and [ofEveryAccount] those of every account, as
     * Budgets does.
     */
    private inner class PaidTransactions(
        accounts: List<Account>,
        private val from: Instant,
        private val to: Instant,
    ) {
        private val ids = accounts.map { it.id }.toSet()
        private var held: List<Transaction>? = null

        suspend fun between(start: Instant, end: Instant): List<Transaction> =
            ofEveryAccount(start, end).filter { it.getFromAccount() in ids }

        suspend fun ofEveryAccount(start: Instant, end: Instant): List<Transaction> = when {
            end.isBefore(start) -> emptyList()
            start.isBefore(from) || end.isAfter(to) -> read(start, end)
            else -> (held ?: read(from, to).also { held = it }).filter { it.time in start..end }
        }

        private suspend fun read(start: Instant, end: Instant): List<Transaction> =
            transactionRepository.findAllBetween(start, end).filter { it.settled }
    }

    // Where the months before [period] that the detail looks back on begin.
    private fun lookBackFrom(period: TimePeriod, startDayOfMonth: Int, range: FromToTimeRange): Instant {
        val month = period.month ?: return range.from()
        val year = period.year ?: timeProvider.localDateNow().year
        return month.incrementMonthPeriod(-PastMonthsCounted.toLong(), year)
            .toRange(startDayOfMonth, timeConverter, timeProvider)
            .from()
    }

    // The month before [period], as [monthBefore] sets one against it, with its purchases.
    private suspend fun Month.before(): Before? {
        val before = monthBefore(period, startDayOfMonth, timeConverter, timeProvider) ?: return null
        suspend fun FromToTimeRange.purchases() = purchases(paid.between(from(), to()))
        return Before(before, purchases = before.whole.purchases(), compared = before.then.purchases())
    }

    /**
     * What the month's [spends] came to by each day, over all of the month [before]'s, set against what
     * counts of that one: all of it once this month is finished, and while it runs, to the day as far into
     * it as today. A shorter month has no such day: it's set against all of it too, unless there's a
     * [forecast], which then says where the spending is heading instead.
     */
    private fun Month.pace(before: Before, spends: List<Flow>, forecast: Boolean): Pace {
        val beforeDays = before.month.whole.days(timeConverter)
        return Pace(
            current = spentOn(elapsed, spends).runningReduceOrEmpty().toImmutableList(),
            previous = spentOn(beforeDays, before.purchases).runningReduceOrEmpty().toImmutableList(),
            previousMonth = PeriodMonth.fromMonthValue(before.month.month.monthValue),
            comparedTo = before.month.then.to().localDate(timeConverter)
                .takeUnless { forecast && elapsed.size > beforeDays.size },
            kind = spends.comparedKind(before.compared, AmountKind.Spending),
        )
    }

    /**
     * While the month runs, to its today, what it likely holds still: from the everyday spending
     * since the first paid transaction's day, the [spends] so far, the purchases [due] and those paid
     * already but [datedAhead].
     */
    private suspend fun Month.outlook(
        step: ChartStep,
        balances: List<Double>,
        spends: List<Flow>,
        due: List<Transaction>,
        datedAhead: List<Transaction>,
        free: FreeToSpend?,
    ): MonthOutlook? {
        // It goes a day at a time.
        if (today == null || first == null || step != ChartStep.Day) return null
        val planned = purchases(due + datedAhead)
        // A card charges once a month: what one charged in the month up to a day ahead is what it charges by then.
        val charged = purchases(
            (paid.between(startOf(today.minusMonths(1)), now) + datedAhead).filter { it.byCard }
        ).chosen()
        return monthOutlook(
            days = days,
            actualDays = elapsed.size,
            balances = balances,
            spentSoFar = spends.sumOf { it.amount },
            planned = days.drop(elapsed.size - 1).map(planned::spentBy),
            history = everydayHistory(today, first, byCard = false),
            cards = CardCharges(
                history = everydayHistory(today, first, byCard = true),
                known = days.drop(elapsed.size).map { day ->
                    charged.filter { it.day > minOf(today, day.minusMonths(1)) }.spentBy(day)
                },
            ),
            free = free,
            // The same runs all day, so the figures hold still while the day's data does.
            random = Random(today.toEpochDay()),
        )
    }

    // While the month runs, to its today, what stands out in its [spends] so far against the months
    // since the first paid transaction's day.
    private suspend fun Month.unusualSoFar(spends: List<Flow>): Unusual? {
        if (today == null || first == null) return null
        return unusual(
            spends = spends,
            elapsed = elapsed.size,
            past = pastMonths(first),
            atLeast = roundNicely(UnusualEuros * (rates.factor(AssetCode.EUR) ?: 1.0)),
        )
    }

    /**
     * The everyday purchases' total on each day of the last weeks before [today], from the [first]
     * paid transaction's day on, days without any at nothing: those cards charged that day, [byCard],
     * or the others. A planned payment's bill, or a loan's money, isn't everyday spending.
     */
    private suspend fun Month.everydayHistory(
        today: LocalDate,
        first: LocalDate,
        byCard: Boolean,
    ): Map<LocalDate, Double> {
        val from = maxOf(today.minusDays(HistoryDays), first)
        val counted = paid.between(startOf(from), startOf(today).minusMillis(1)).filter { it.byCard == byCard }
        val byDay = purchases(counted).chosen()
            .groupBy { it.day }
            .mapValues { (_, inDay) -> inDay.sumOf { it.amount } }
        return generateSequence(from) { it.plusDays(1) }.takeWhile { it.isBefore(today) }
            .associateWith { byDay[it] ?: 0.0 }
    }

    // The months before [period], oldest first, those that began on or after the [first] paid
    // transaction's day: each one's days and purchases.
    private suspend fun Month.pastMonths(first: LocalDate): List<PastMonth> {
        val month = period.month ?: return emptyList()
        val year = period.year ?: timeProvider.localDateNow().year
        val ranges = (PastMonthsCounted downTo 1)
            .map { back ->
                month.incrementMonthPeriod(-back.toLong(), year).toRange(startDayOfMonth, timeConverter, timeProvider)
            }
            .filter { trackedWhole(it.from().localDate(timeConverter), first) }
        if (ranges.isEmpty()) return emptyList()
        val spends = purchases(paid.between(ranges.first().from(), ranges.last().to()))
        return ranges.map { range ->
            val days = range.days(timeConverter)
            val inMonth = days.toSet()
            PastMonth(days, spends.filter { it.day in inMonth })
        }
    }

    // What went out in each of the last months before the current one, those tracked whole.
    private suspend fun Month.monthlySpending(): List<Double> {
        val current = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
        val month = current.month ?: return emptyList()
        val year = current.year ?: timeProvider.localDateNow().year
        return (1..RunwayMonths)
            .map { back ->
                month.incrementMonthPeriod(-back.toLong(), year).toRange(startDayOfMonth, timeConverter, timeProvider)
            }
            .filter { trackedWhole(it.from().localDate(timeConverter), first) }
            .map { range ->
                paid.between(range.from(), range.to()).countedInStats().filterIsInstance<Expense>()
                    .sumOf { rates.inBase(it.value) }
            }
    }

    private suspend fun holdings(accounts: List<Account>, rates: BaseCurrencyRates): Holdings {
        val held = accounts.map { account ->
            Holding(account, rates.inBase(accountBalanceUseCase.balance(account).balance.toDouble(), account.asset))
        }
        return Holdings(
            assets = held.filter { it.amount > 0 }.sortedByDescending { it.amount }.toImmutableList(),
            debts = held.filter { it.amount < 0 }.sortedBy { it.amount }.toImmutableList(),
            balance = held.sumOf { it.amount },
        )
    }

    private suspend fun Month.upcoming(transaction: Transaction) = Upcoming(
        day = transaction.time.localDate(timeConverter),
        title = transaction.title?.value,
        category = transaction.category?.let(names.categories::get),
        account = names.accounts[transaction.getFromAccount()],
        type = when (transaction) {
            is Income -> TransactionType.INCOME
            is Expense -> TransactionType.EXPENSE
            is Transfer -> TransactionType.TRANSFER
        },
        amount = when (transaction) {
            is Transfer -> rates.inBase(transaction.fromValue)
            else -> rates.signed(transaction)
        },
    )

    private fun endOf(day: LocalDate): Instant = with(timeConverter) { day.atTime(LocalTime.MAX).toUTC() }

    private fun startOf(day: LocalDate): Instant = with(timeConverter) { day.atStartOfDay().toUTC() }

    // The purchases among the [transactions], as flows in the base currency.
    private suspend fun Month.purchases(transactions: List<Transaction>): List<Flow> =
        transactions.mapNotNull { it.toFlow(rates, timeConverter, names.categories, names.accounts) }
            .filter { it.purchase }

    // The purchases the [transactions] left out of the statistics would have been, as [purchases] counts them.
    private suspend fun Month.leftOutPurchases(transactions: List<Transaction>): List<Flow> =
        transactions.mapNotNull { it.leftOutFlow(rates, timeConverter, names.categories, names.accounts) }
            .filter { it.purchase }

    /**
     * The period's [days] a [step] apart: each point's first day, [starts], and its [closing] day, the
     * day before the next one's or the period's last; the [actual] ones begun by the last [elapsed] day.
     */
    private class Points(days: List<LocalDate>, elapsed: List<LocalDate>) {
        val step: ChartStep = chartStep(days.first()..days.last())
        val starts: List<LocalDate> = chartPoints(days.first()..days.last(), step)
        val closing: List<LocalDate> = starts.indices.map { index ->
            starts.getOrNull(index + 1)?.minusDays(1) ?: days.last()
        }
        val actual: Int = elapsed.lastOrNull()?.let { last -> starts.count { it <= last } } ?: 0

        // Those of the [spends] in each point.
        fun within(spends: List<Flow>): List<List<Flow>> = starts.indices.map { index ->
            spends.filter { it.day in starts[index]..closing[index] }
        }
    }

    // The [month] before the period's, all its [purchases], and those of them [compared] with this one's.
    private class Before(val month: MonthBefore, val purchases: List<Flow>, val compared: List<Flow>)

    private class Names(val accounts: Map<AccountId, Account>, val categories: Map<CategoryId, Category>)

    /**
     * What a period's detail is made from, gathered once, [now]: its [days], [today] when it's one of
     * them and those [elapsed] so far; the [first] paid transaction's day, with which the history
     * the forecasts draw on starts, the days before it untracked; the rates and names its amounts
     * and rows take; and the [paid] transactions it looks back on.
     */
    private class Month(
        val period: TimePeriod,
        val startDayOfMonth: Int,
        val now: Instant,
        val days: List<LocalDate>,
        val today: LocalDate?,
        val elapsed: List<LocalDate>,
        val first: LocalDate?,
        val rates: BaseCurrencyRates,
        val names: Names,
        val paid: PaidTransactions,
    )

    private companion object {
        const val ComingUpListed = 5

        // The outlook draws on the days of the last 13 weeks; unusual spending is set against the
        // last 12 months, by 10 euros or more.
        const val HistoryDays = 91L
        const val PastMonthsCounted = 12
        const val UnusualEuros = 10.0
    }
}

/**
 * When the range ends, never before it starts: one with only a first day at today's end, or at that
 * day's when it's still to come.
 */
internal fun FromToTimeRange.lastMoment(timeConverter: TimeConverter, timeProvider: TimeProvider): Instant =
    with(timeConverter) {
        val lastDay = maxOf(timeProvider.localDateNow(), from().toLocalDate())
        maxOf(to ?: lastDay.atTime(LocalTime.MAX).toUTC(), from())
    }

// Whether a credit card pays it, on the day the card charges it.
private val Transaction.byCard: Boolean get() = metadata.creditCard != null

// What these purchases come to by [day], its own included.
private fun List<Flow>.spentBy(day: LocalDate): Double = filter { !it.day.isAfter(day) }.sumOf { it.amount }

// What the [spends] came to on each of the [days].
private fun spentOn(days: List<LocalDate>, spends: List<Flow>): List<Double> =
    days.map { day -> spends.filter { it.day == day }.sumOf { it.amount } }

private fun List<Double>.runningReduceOrEmpty(): List<Double> = if (isEmpty()) this else runningReduce(Double::plus)
