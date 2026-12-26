package com.nivy.domain.usecase.spending

import androidx.compose.runtime.Immutable
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.Transaction
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.domain.pure.spending.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The transactions behind a stats page's [Figure], found by the rules the page counted it by: the paid
 * ones of the accounts in the balance, up to now, none left out of the statistics; for the fixed costs,
 * those still due too, and those paid that a card charges later in the range. They come to the figure
 * that was tapped, or to what it is by now, read again after one of them changed.
 */
class FigureTransactionsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val countedDueUseCase: CountedDueUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val appPreferences: AppPreferences,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    suspend fun transactions(figure: Figure, baseCurrency: AssetCode): FigureTransactions =
        withContext(dispatchers.io) {
            val rates = BaseCurrencyRates(exchangeUseCase, baseCurrency)
            val accounts = accountRepository.findAll()
            val categories = categoryRepository.findAll().associateBy { it.id }
            val byId = accounts.associateBy { it.id }
            suspend fun List<Transaction>.counted(): List<Pair<Transaction, Flow>> = mapNotNull { transaction ->
                transaction.toFlow(rates, timeConverter, categories, byId)
                    ?.takeIf(figure::counts)
                    ?.let { transaction to it }
            }

            // The fixed costs count what's ahead in the range: before a bill is paid, and once it is.
            val ahead = figure.kind == FigureKind.Fixed
            val to = if (ahead) figure.range.to else minOf(figure.range.to, timeProvider.utcNow())
            val inBalance = accounts.filter { it.includeInBalance }.map { it.id }.toSet()
            val paid = transactionRepository.paidBetween(figure.range.from, to, inBalance).counted()
            val due = if (ahead) dueIn(figure.range, inBalance, rates) else emptyList()
            val planned = due.counted()
            FigureTransactions(
                paid = paid.map { it.first },
                planned = planned.map { it.second }.sortedBy { it.day },
                total = (paid + planned).sumOf { it.second.amount },
                biggest = (paid + planned).map { it.second }.maxByOrNull { it.amount },
            )
        }

    // What the Balance page counts as fixed before it's paid: what counts in the [range], from the running month's
    // start, of the accounts [inBalance], each on its due day, as its page has it, and not on the day a card
    // charges it.
    private suspend fun dueIn(
        range: ClosedTimeRange,
        inBalance: Set<AccountId>,
        rates: BaseCurrencyRates,
    ): List<Transaction> {
        val today = timeProvider.localDateNow()
        val month = periodMonths(today, today, appPreferences.startDayOfMonth()).single()
        val startOfToday = with(timeConverter) { today.atStartOfDay().toUTC() }
        val monthStart = month.range(timeConverter).from
        return countedDueUseCase.balanceMovesBy(range.to, monthStart, startOfToday, inBalance, rates)
            .filter { !it.time.isBefore(range.from) }
            .map { (payment) -> payment.copy(time = payment.metadata.purchaseDateTime ?: payment.time) }
    }
}

/**
 * What a figure counts: the transactions [paid], those [planned] and still due, soonest first, what they
 * come to together, in the base currency, and the [biggest] of them; null without any.
 */
@Immutable
data class FigureTransactions(
    val paid: List<Transaction>,
    val planned: List<Flow>,
    val total: Double,
    val biggest: Flow?,
) {
    val count: Int get() = paid.size + planned.size
}
