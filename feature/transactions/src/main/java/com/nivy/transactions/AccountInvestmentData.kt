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
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.monthOf
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.Serializable
import java.time.YearMonth
import javax.inject.Inject

/** An investment account's money in, gain, values and value chart, as its page shows them. */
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
        valuesExpanded: Boolean,
    ): InvestmentData {
        val transactions = accountTransactionsUseCase.transactions(
            accountId = account.id.value,
            range = ClosedTimeRange.allTimeNivy(timeProvider)
        )
        val values = accountValueRepository.findByAccount(account.id).reversed().map { value ->
            ValueEntry(
                value = value,
                invested = transactions.filter { it.time <= value.time }
                    .sumOf { AccountValueFunctions.balance(it, account.id.value) }
                    .toDouble() - (value.cash?.value ?: 0.0),
            )
        }
        return InvestmentData(
            chart = valueChart(account, values.lastOrNull()?.value, periodState.startDayOfMonth)
                .map { ValuePoint(Month.fromMonthValue(it.month.monthValue), it.value, it.invested) }
                .toImmutableList(),
            invested = invested(balance, gain, cash),
            gain = gain,
            cash = cash,
            transfersIn = transactions.count {
                it is Transfer && it.toAccount == account.id && it.fromAccount != account.id
            },
            values = values.toImmutableList(),
            valuesExpanded = valuesExpanded,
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
            val period = TimePeriod(month = Month.fromMonthValue(month.monthValue), year = month.year)
            val end = minOf(period.toRange(startDayOfMonth, timeConverter, timeProvider).toCloseTimeRange().to, now)
            if (end < firstValue.time) return@mapNotNull null
            val output = accountBalanceUseCase.balance(account = account, range = ClosedTimeRange.to(end))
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
