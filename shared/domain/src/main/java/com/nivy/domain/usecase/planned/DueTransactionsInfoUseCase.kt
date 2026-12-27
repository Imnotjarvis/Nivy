package com.nivy.domain.usecase.planned

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Transaction
import com.nivy.data.model.getFromValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.domain.pure.transaction.incomes
import com.nivy.wallet.domain.pure.transaction.startOfToday
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

class DueTransactionsInfoUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatchersProvider,
) {
    /** What's due in [range], today or later, and its income and expenses in the [baseCurrency]. */
    suspend fun upcoming(range: ClosedTimeRange, baseCurrency: String): DueTransactionsInfo =
        info(range, baseCurrency) { time, startOfToday -> !time.isBefore(startOfToday) }

    /** What was due before today, by [to], and its income and expenses in the [baseCurrency]. */
    suspend fun overdue(to: Instant, baseCurrency: String): DueTransactionsInfo =
        info(ClosedTimeRange.to(to), baseCurrency) { time, startOfToday ->
            time.isBefore(startOfToday)
        }

    // A payment stored as paid that still has its due date counts too: filterUpcoming and
    // filterOverdue would leave it out.
    private suspend fun info(
        range: ClosedTimeRange,
        baseCurrency: String,
        dueFilter: (time: Instant, startOfToday: Instant) -> Boolean,
    ): DueTransactionsInfo = withContext(dispatchers.io) {
        val startOfToday = startOfToday(timeProvider)
        val dueTrns = transactionRepository.findAllDueToBetween(range.from, range.to)
            .filter { dueFilter(it.time, startOfToday) }

        // What's due can be in different currencies.
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        DueTransactionsInfo(
            dueIncomeExpense = IncomeExpensePair(
                income = incomes(dueTrns).sumOf { rates.inBase(it.getFromValue()) }.toBigDecimal(),
                expense = expenses(dueTrns).sumOf { rates.inBase(it.getFromValue()) }.toBigDecimal(),
            ),
            dueTrns = dueTrns
        )
    }
}

data class DueTransactionsInfo(
    val dueIncomeExpense: IncomeExpensePair,
    val dueTrns: List<Transaction>
)
