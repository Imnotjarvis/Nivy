package com.nivy.budgets.split

import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The [MonthSplit] of the month a range covers, from the salary and what's set aside in the
 * settings, and from the month's transactions.
 */
class MonthSplitUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
) {
    /**
     * The split of the month [range] covers. [paid] are the transactions paid in it, of every
     * account, as Budgets already read them; the planned ones still due in it are read here.
     */
    @Suppress("UnusedParameter", "UNUSED_PARAMETER")
    suspend fun split(
        range: FromToTimeRange,
        paid: List<Transaction>,
        accounts: List<Account>,
        categories: List<Category>,
        baseCurrency: String,
    ): MonthSplit = withContext(dispatchers.io) {
        // Placeholder until the numbers are built: an empty month of the stored salary.
        val days = range.days(timeConverter)
        MonthSplit(
            salary = appPreferences.salary(),
            bills = Bills(paid = 0.0, due = persistentListOf()),
            investments = Investments(moved = 0.0, planned = 0.0, accounts = persistentListOf()),
            setAside = appPreferences.settings()?.bufferAmount ?: 0.0,
            firstDay = days.first(),
            days = days.size,
            current = timeProvider.localDateNow() in days,
            spentByDay = persistentListOf(),
            whereItWent = persistentListOf(),
        )
    }
}
