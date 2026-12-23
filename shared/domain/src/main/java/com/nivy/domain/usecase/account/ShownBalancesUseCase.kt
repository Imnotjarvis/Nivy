package com.nivy.domain.usecase.account

import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import javax.inject.Inject

/**
 * What accounts hold, to write beside their names where one is chosen: their balances now, as Accounts
 * shows them.
 */
class ShownBalancesUseCase @Inject constructor(
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val timeProvider: TimeProvider,
) {
    suspend fun shownBalances(accounts: List<Account>): Map<AccountId, Double> =
        accountBalanceUseCase.balances(accounts, listOf(timeProvider.utcNow()))
            .associate { (now) -> now.account.id to now.balance.toDouble() }
}
