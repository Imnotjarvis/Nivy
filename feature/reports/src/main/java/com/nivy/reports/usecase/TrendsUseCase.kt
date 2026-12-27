package com.nivy.reports.usecase

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.paidBetween
import com.nivy.domain.usecase.spending.toFlow
import com.nivy.reports.trends.AllMonthsAtMost
import com.nivy.reports.trends.MilestoneHorizon
import com.nivy.reports.trends.MonthSpan
import com.nivy.reports.trends.OutlookMonths
import com.nivy.reports.trends.RangeStart
import com.nivy.reports.trends.TrendsDetail
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.adjustedForInflation
import com.nivy.reports.trends.habitShifts
import com.nivy.reports.trends.netWorthOutlook
import com.nivy.reports.trends.trends
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.util.roundNicely
import com.nivy.wallet.domain.pure.util.smallPurchaseEdge
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlin.random.Random

/**
 * The [TrendsDetail] of a range of months up to the current one. Income, expenses and habits are
 * the paid transactions of the accounts in the balance, as Home counts them; the net worth and the
 * accounts' balances are every account's at each month's end, or now for the current month, as
 * the Accounts tab counts them: investment accounts at their value.
 */
class TrendsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val consumerPricesRepository: ConsumerPricesRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    suspend fun trends(range: TrendsRange, startDayOfMonth: Int, baseCurrency: AssetCode): TrendsDetail =
        withContext(dispatchers.io) {
            val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
            val now = timeProvider.utcNow()
            val today = timeProvider.localDateNow()
            val current = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
            val firstPaid = transactionRepository.findFirstPaidTime()
            fun month(back: Int): Pair<MonthSpan, FromToTimeRange> {
                val period = requireNotNull(current.month)
                    .incrementMonthPeriod(-back.toLong(), current.year ?: today.year)
                val bounds = period.toRange(startDayOfMonth, timeConverter, timeProvider)
                return MonthSpan(period, bounds.days(timeConverter), complete = bounds.to().isBefore(now)) to bounds
            }

            val count = range.months ?: monthsSince(firstPaid, ::month)
            val months = (count - 1 downTo 0).map(::month)
            // The categories' change looks at the 6 complete months before the current one.
            val changeMonths = (ChangeMonthsBack downTo 1).map(::month)
            val from = minOf(months.first().second.from(), changeMonths.first().second.from())

            val accounts = accountRepository.findAll()
            val included = accounts.filter { it.includeInBalance }.map { it.id }.toSet()
            val categories = categoryRepository.findAll().associateBy { it.id }
            val flows = transactionRepository.paidBetween(from, now, included)
                .mapNotNull { it.toFlow(rates, timeConverter, categories) }

            // Each account's balance at each month's end, or now for the current month: over the
            // range, and over the months before the current one the outlook draws on.
            val ends = (maxOf(count, OutlookMonths + 1) - 1 downTo 0).map(::month)
            val trackedSince = firstPaid?.let { with(timeConverter) { it.toLocalDate() } } ?: today
            // The complete months that began once the app was in use, whose changes the outlook
            // draws on, and the instant as far into each as now is into the current month.
            val outlookMonths = ends.indices.drop(1).filter { index ->
                val (span, _) = ends[index]
                span.complete && !span.days.first().isBefore(trackedSince)
            }.takeLast(OutlookMonths)
            val matching = matchingInstants(ends.map { it.second }, outlookMonths, now)
            val times = ends.map { (_, bounds) -> minOf(bounds.to(), now) } + matching.values
            val held = accountBalanceUseCase.balances(accounts, times).map { balances ->
                balances.map { rates.inBase(it.balance.toDouble(), it.account.asset) }
            }
            val balances = accounts.zip(held) { account, values ->
                account to values.take(ends.size).takeLast(count)
            }
            val total = times.indices.map { index -> held.sumOf { it[index] } }
            val worth = total.take(ends.size)
            val worthWithin = matching.keys.zip(total.drop(ends.size)).toMap()
            val perEuro = rates.factor(AssetCode.EUR) ?: 1.0
            // A range of so many months is measured from the end of the month before them, which the
            // outlook's ends hold, where the app was in use by then. All is from its first month's.
            val before = range.months?.let { ends.lastIndex - it }
                ?.takeIf { !ends[it].first.days.last().isBefore(trackedSince) }

            val detail = trends(
                range = range,
                months = months.map { it.first },
                changeMonths = changeMonths.map { it.first },
                flows = flows,
                netWorth = worth.takeLast(count),
                balances = balances,
                today = today,
                trackedSince = trackedSince,
                smallEdge = smallPurchaseEdge(perEuro),
            )
            // How the net worth moved in each of the outlook's months, and how much of that it still
            // moved after the matching instant: nothing when the month ended before it.
            val changes = outlookMonths.map { index -> worth[index] - worth[index - 1] }
            val rests = outlookMonths.map { index -> worthWithin[index]?.let { worth[index] - it } ?: 0.0 }
            // What's paid but dated after now, as a card's purchases are until the card charges them:
            // the rest of this month, then each month the milestone's runs reach.
            val known = transactionRepository.knownAhead(
                steps = (0..MilestoneHorizon).map { month(-it).second },
                months = outlookMonths.map { ends[it].second },
                matching = outlookMonths.map { matching[it] },
                now = now,
                accounts = accounts,
                rates = rates,
            )
            detail.copy(
                // The same runs all day, so the figures hold still while the day's data does.
                outlook = netWorthOutlook(
                    start = worth.last(),
                    changes = changes,
                    rests = rests,
                    now = current.yearMonth(today.year),
                    random = Random(today.toEpochDay()),
                    known = known,
                ),
                shifts = habitShifts(detail.months, months.map { it.first }, flows, roundNicely(ShiftEuros * perEuro))
                    .toImmutableList(),
                start = before?.let { RangeStart(ends[it].first.period, worth[it]) },
                // Italy's consumer prices are in euros.
                adjustedNetWorth = if (baseCurrency == AssetCode.EUR && range in AdjustedRanges) {
                    val dated = months.map { it.first.dated(today) }
                    adjustedForInflation(
                        netWorth = worth.takeLast(count),
                        months = dated,
                        pricesOf = before?.let { ends[it].first.dated(today) } ?: dated.first(),
                        prices = consumerPricesRepository.prices(),
                    )
                } else {
                    null
                },
            )
        }

    // The instant as far into each of the months [at], indices of [bounds], as [now] is into the
    // last of [bounds]: none for a month that ends before it.
    private fun matchingInstants(bounds: List<FromToTimeRange>, at: List<Int>, now: Instant): Map<Int, Instant> {
        val elapsed = Duration.between(bounds.last().from(), now)
        return at.mapNotNull { index ->
            bounds[index].from().plus(elapsed).takeIf { it.isBefore(bounds[index].to()) }?.let { index to it }
        }.toMap()
    }

    // The month its balance is dated in: its last day's, or today's for the current one. A month from
    // the 25th ends in the next one, so its balance goes by that one's prices.
    private fun MonthSpan.dated(today: LocalDate): YearMonth = YearMonth.from(minOf(days.last(), today))

    private fun TimePeriod.yearMonth(fallbackYear: Int): YearMonth =
        YearMonth.of(year ?: fallbackYear, requireNotNull(month).monthValue)

    // How many months back the first paid transaction is, the current month counted; at most
    // [AllMonthsAtMost].
    private fun monthsSince(first: Instant?, month: (Int) -> Pair<MonthSpan, FromToTimeRange>): Int {
        if (first == null) return 1
        return (1..AllMonthsAtMost).firstOrNull { count -> !month(count - 1).second.from().isAfter(first) }
            ?: AllMonthsAtMost
    }

    private companion object {
        // The last 3 full months against the 3 before, as Insights sends them too.
        const val ChangeMonthsBack = 2 * ChangeMonths

        // A habit shift moves a category by 10 euros a month or more.
        const val ShiftEuros = 10.0

        // Over a few months, prices move with the season and by too little to tell from it.
        val AdjustedRanges = setOf(TrendsRange.Year, TrendsRange.All)
    }
}
