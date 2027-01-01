package com.nivy.domain.usecase.account

import com.nivy.base.model.AccountType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountValue
import com.nivy.data.model.BalanceChange
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.utils.nivyMinTime
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import javax.inject.Inject

/**
 * An account's balance: what its transactions add up to. An investment account's is its value
 * instead, once one was entered: the last value with its cash, and the money moved in or out since.
 */
class AccountBalanceUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountValueRepository: AccountValueRepository,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatchersProvider,
) {
    /** The [account]'s balance [at] a time, or now. */
    suspend fun balance(
        account: Account,
        at: Instant? = null,
    ): AccountBalanceDetails = withContext(dispatchers.io) {
        val time = at ?: timeProvider.utcNow()
        details(
            account = account,
            time = time,
            values = valuesOf(account),
            sumAt = { by -> transactionRepository.balance(account.id, startDate = nivyMinTime(), endDate = by) },
            changesAfter = { last ->
                transactionRepository.balanceChanges(last, time)
                    .filter { it.accountId == account.id.value && it.time > last }
            },
        )
    }

    /**
     * Each of the [accounts]' [balance] at each of the [times], in their order. What moved them is read
     * once: asked for one at a time, each goes through its account's history again.
     */
    suspend fun balances(
        accounts: List<Account>,
        times: List<Instant>,
    ): List<List<AccountBalanceDetails>> = withContext(dispatchers.io) {
        val (from, to) = ClosedTimeRange.to(times.maxOrNull() ?: return@withContext accounts.map { emptyList() })
        val changes = transactionRepository.balanceChanges(from, to).groupBy { it.accountId }
        accounts.map { account ->
            val moved = changes[account.id.value].orEmpty()
            val sums = moved.runningFold(0.0) { sum, change -> sum + change.amount }
            val values = valuesOf(account)

            // Those by a time come first: the search gives how many they are.
            fun countBy(time: Instant) = moved.binarySearch { if (it.time <= time) -1 else 1 }.inv()
            times.map { time ->
                details(
                    account = account,
                    time = time,
                    values = values,
                    sumAt = { by -> sums[countBy(by)] },
                    changesAfter = { last -> moved.subList(countBy(last), countBy(time)) },
                )
            }
        }
    }

    // The [account]'s balance at [time], from the [values] entered, what its transactions come to by a time, and its
    // changes after one, up to [time]. With a value, the balance and the cash count from the same changes: a
    // transaction saved between two reads is in both or in neither.
    private inline fun details(
        account: Account,
        time: Instant,
        values: List<AccountValue>,
        sumAt: (Instant) -> Double,
        changesAfter: (Instant) -> List<BalanceChange>,
    ): AccountBalanceDetails {
        val last = values.lastOrNull { it.time <= time }
            ?: return AccountBalanceDetails(account = account, balance = sumAt(time).toBigDecimal())
        val since = changesAfter(last.time)
        // With no cash then, all that moved since is invested: a cash of 0 is what an account without any was
        // entered with.
        val cash = last.cash?.value?.takeIf { it > 0 }
            ?.let { since.fold(it.toBigDecimal()) { cash, change -> cashAfter(cash, change.amount) } }
        val worth = last.total.toBigDecimal()
        return AccountBalanceDetails(
            account = account,
            balance = worth + since.sumOf { it.amount.toBigDecimal() },
            gain = worth - sumAt(last.time).toBigDecimal(),
            cash = cash,
        )
    }

    // The values entered, which only an investment account has.
    private suspend fun valuesOf(account: Account): List<AccountValue> =
        if (account.type == AccountType.INVESTMENT) accountValueRepository.findByAccount(account.id) else emptyList()
}

/**
 * @property gain for an investment account with a value entered, how much more (or less,
 * negative) it's worth than the money put in, which is [balance] less it.
 * @property cash of that money, what isn't invested, when the last value has some cash.
 */
data class AccountBalanceDetails(
    val account: Account,
    val balance: BigDecimal,
    val gain: BigDecimal? = null,
    val cash: BigDecimal? = null,
)

/**
 * An investment account's [cash] after an amount [moved] into it, or out of it below zero; only where its last value
 * had some. What's taken out beyond the cash comes from the investments, and what moves in later doesn't pay them back:
 * so take the moves one by one, the oldest first and, at one time, money in before money out.
 */
fun cashAfter(cash: BigDecimal, moved: Double): BigDecimal = (cash + moved.toBigDecimal()).max(BigDecimal.ZERO)

/**
 * Of the money put into an investment account, what's invested: its [balance] less its [gain] and the
 * [cash] it holds, all as an [AccountBalanceDetails] has them.
 */
fun invested(balance: Double, gain: Double?, cash: Double?): Double = balance - (gain ?: 0.0) - (cash ?: 0.0)
