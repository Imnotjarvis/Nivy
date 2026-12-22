package com.nivy.domain.usecase.wallet

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import javax.inject.Inject

class WalletBalanceUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val dispatchers: DispatchersProvider,
) {
    /** The balances of the accounts in the balance, in the [baseCurrency]. */
    suspend fun balance(
        baseCurrency: String,
        range: ClosedTimeRange? = null,
    ): BigDecimal = withContext(dispatchers.io) {
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        accountRepository.findAll()
            .filter { it.includeInBalance }
            .sumOf { account ->
                val balance = accountBalanceUseCase.balance(account = account, range = range).balance
                rates.inBase(balance.toDouble(), account.asset)
            }
            .toBigDecimal()
    }

    /** The [balance] at each of the [times], in their order, with what moved it read once. */
    suspend fun balances(
        baseCurrency: String,
        times: List<Instant>,
    ): List<Double> = withContext(dispatchers.io) {
        val rates = BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(baseCurrency))
        val held = accountBalanceUseCase.balances(accountRepository.findAll().filter { it.includeInBalance }, times)
        times.indices.map { index ->
            held.sumOf { rates.inBase(it[index].balance.toDouble(), it[index].account.asset) }
        }
    }
}
