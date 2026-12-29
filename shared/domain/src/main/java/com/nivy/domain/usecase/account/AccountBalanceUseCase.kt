package com.nivy.domain.usecase.account

import com.nivy.base.model.AccountType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountValue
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
        details(account, at ?: timeProvider.utcNow(), valuesOf(account)) { by ->
            transactionRepository.balance(account.id, startDate = nivyMinTime(), endDate = by)
        }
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
            times.map { time ->
                // Those by a time come first: the search gives how many they are.
                details(account, time, values) { by ->
                    sums[moved.binarySearch { if (it.time <= by) -1 else 1 }.inv()]
                }
            }
        }
    }

    // The [account]'s balance at [time], from the [values] entered and what its transactions come to by a time.
    private inline fun details(
        account: Account,
        time: Instant,
        values: List<AccountValue>,
        sumAt: (Instant) -> Double,
    ): AccountBalanceDetails {
        val balance = sumAt(time).toBigDecimal()
        val last = values.lastOrNull { it.time <= time }
            ?: return AccountBalanceDetails(account = account, balance = balance)
        val putInThen = sumAt(last.time).toBigDecimal()
        val gain = last.total.toBigDecimal() - putInThen
        // Where some of it was cash, money moved in since waits as cash too, until it's invested, and money
        // taken out comes from the cash, and from the investments once it's spent. With no cash then, all
        // that moves is invested: a cash of 0 is what an account without any was entered with.
        val cash = last.cash?.value?.takeIf { it > 0 }
            ?.let { (it.toBigDecimal() + balance - putInThen).max(BigDecimal.ZERO) }
        return AccountBalanceDetails(account = account, balance = balance + gain, gain = gain, cash = cash)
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
 * Of the money put into an investment account, what's invested: its [balance] less its [gain] and the
 * [cash] it holds, all as an [AccountBalanceDetails] has them.
 */
fun invested(balance: Double, gain: Double?, cash: Double?): Double = balance - (gain ?: 0.0) - (cash ?: 0.0)
