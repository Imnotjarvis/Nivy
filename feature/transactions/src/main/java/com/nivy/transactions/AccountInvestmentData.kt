package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountValue
import com.nivy.data.model.Transfer
import com.nivy.data.repository.AccountValueRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.domain.usecase.account.invested
import com.nivy.transactions.investment.Move
import com.nivy.transactions.investment.entriesOf
import com.nivy.transactions.investment.toUpdate
import com.nivy.transactions.investment.valueHistory
import com.nivy.transactions.investment.yearReturns
import com.nivy.transactions.investment.yearlyReturn
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.period
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.Serializable
import java.time.YearMonth
import javax.inject.Inject

/** An investment account's money in, gain, values and history, as its page shows them, and its value chart. */
class AccountInvestmentData @Inject constructor(
    private val periodState: PeriodState,
    private val accountTransactionsUseCase: AccountTransactionsUseCase,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val accountValueRepository: AccountValueRepository,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) {
    // What [account]'s transactions put in and invested, at each value entered too, and the transfers into it.
    suspend fun investmentData(
        account: Account,
        balance: Double,
        gain: Double?,
        cash: Double?,
    ): InvestmentData {
        val now = timeProvider.utcNow()
        val transactions = accountTransactionsUseCase.transactions(
            accountId = account.id.value,
            range = ClosedTimeRange.to(now),
        )
        val values = accountValueRepository.findByAccount(account.id)
        val history = valueHistory(
            updates = values.map(AccountValue::toUpdate),
            moves = transactions.map {
                Move(it.time, AccountValueFunctions.balance(it, account.id.value).toDouble())
            },
            now = now,
        )
        val valued = history.takeIf { it.updates.isNotEmpty() }
        return InvestmentData(
            chart = valueChart(account, values.firstOrNull(), periodState.startDayOfMonth)
                .map { ValuePoint(Month.fromMonthValue(it.month.monthValue), it.value, it.invested) }
                .toImmutableList(),
            invested = invested(balance, gain, cash),
            gain = gain,
            cash = cash,
            transfersIn = transactions.count {
                it is Transfer && it.toAccount == account.id && it.fromAccount != account.id
            },
            values = history.entriesOf(values).asReversed().toImmutableList(),
            history = valued,
            yearly = valued?.yearlyReturn(timeConverter),
            years = valued?.yearReturns(timeConverter) ?: persistentListOf(),
        )
    }

    /**
     * The [account]'s value and the money invested at the end of each of its last months, as its balance has
     * them then: from the month of its first value, before which there's no value to show, to the running
     * one, as it is now. Months start on [startDayOfMonth].
     */
    suspend fun valueChart(account: Account, startDayOfMonth: Int): List<MonthValue> =
        valueChart(account, accountValueRepository.findByAccount(account.id).firstOrNull(), startDayOfMonth)

    // The chart of an account whose first value is read already.
    private suspend fun valueChart(
        account: Account,
        firstValue: AccountValue?,
        startDayOfMonth: Int,
    ): List<MonthValue> {
        if (firstValue == null) return emptyList()
        val running = monthOf(timeProvider.localDateNow(), startDayOfMonth)
        val now = timeProvider.utcNow()
        return (ChartMonths - 1 downTo 0L).mapNotNull { monthsAgo ->
            val month = running.minusMonths(monthsAgo)
            val range = month.period().toRange(startDayOfMonth, timeConverter, timeProvider)
            val end = minOf(range.toCloseTimeRange().to, now)
            if (end < firstValue.time) return@mapNotNull null
            val output = accountBalanceUseCase.balance(account = account, at = end)
            val value = output.balance.toDouble()
            MonthValue(
                month = month,
                value = value,
                invested = invested(value, output.gain?.toDouble(), output.cash?.toDouble()),
            )
        }
    }
}

/** An account's [value] at the end of a [month], or now in the running one, and the money [invested] then. */
@Serializable
@Immutable
data class MonthValue(
    @Serializable(with = KSerializerYearMonth::class) val month: YearMonth,
    val value: Double,
    val invested: Double,
)

private const val ChartMonths = 12L
