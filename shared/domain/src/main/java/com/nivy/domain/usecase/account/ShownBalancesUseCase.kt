package com.nivy.domain.usecase.account

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.preferences.AppPreferences
import javax.inject.Inject

/**
 * What accounts hold, to write beside their names where one is chosen: their balances now, as Accounts
 * shows them, or none at all while "Hide balance" is on.
 */
class ShownBalancesUseCase @Inject constructor(
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
) {
    suspend fun shownBalances(accounts: List<Account>): Map<AccountId, Double> {
        if (appPreferences.hideCurrentBalance()) return emptyMap()
        return accountBalanceUseCase.balances(accounts, listOf(timeProvider.utcNow()))
            .associate { (now) -> now.account.id to now.balance.toDouble() }
    }
}
