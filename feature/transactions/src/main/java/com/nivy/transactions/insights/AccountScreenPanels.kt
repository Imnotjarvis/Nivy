package com.nivy.transactions.insights

import com.nivy.base.model.AccountType
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.pickable
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.transactions.AccountInvestmentData
import com.nivy.transactions.NextDaysLoader
import com.nivy.transactions.hasNextDays
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

/**
 * The account page's panels in Insights' answers, each of one account that isn't archived: the next 30
 * days of the one closest to going below zero, and the value of the largest investment, month by month.
 * Both are worked out from the accounts' balances now, as their pages work them out, whatever days are
 * asked.
 */
class AccountScreenPanels @Inject constructor(
    private val accountRepository: AccountRepository,
    private val accountBalanceUseCase: AccountBalanceUseCase,
    private val exchangeUseCase: ExchangeUseCase,
    private val nextDaysLoader: NextDaysLoader,
    private val accountInvestmentData: AccountInvestmentData,
) : ScreenPanels {
    override val panels: List<ScreenPanel<*>> = listOf(NextDays, AccountValue)

    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val accounts = accountRepository.findAll().pickable()
        val rates = BaseCurrencyRates(exchangeUseCase, base = AssetCode.unsafe(asked.currency))
        return listOfNotNull(
            nextDays(accounts, rates)?.let(NextDays::ready),
            accountValue(accounts, rates, asked.startDayOfMonth)?.let(AccountValue::ready),
        )
    }

    // The next days of the [accounts] that have any, the one shown picked of them.
    private suspend fun nextDays(accounts: List<Account>, rates: BaseCurrencyRates): NextDaysShown? {
        val withDays = accounts.filter { hasNextDays(it.type) }.mapNotNull { account ->
            val balance = accountBalanceUseCase.balance(account).balance.toDouble()
            nextDaysLoader.load(account, balance)?.let { days ->
                AccountDays(account, days, rates.inBaseOrNull(days.closes[days.lowest], account.asset))
            }
        }
        return nextDaysShown(withDays)
    }

    // The value of the largest investment of the [accounts] that has a line to draw.
    private suspend fun accountValue(
        accounts: List<Account>,
        rates: BaseCurrencyRates,
        startDayOfMonth: Int,
    ): AccountValueShown? {
        val investments = accounts.filter { it.type == AccountType.INVESTMENT }.map { account ->
            val balance = accountBalanceUseCase.balance(account)
            InvestmentWorth(balance, rates.inBaseOrNull(balance.balance.toDouble(), account.asset))
        }
        return largestFirst(investments).firstNotNullOfOrNull { worth ->
            val account = worth.balance.account
            accountValueShown(worth.balance, accountInvestmentData.valueChart(account, startDayOfMonth))
        }
    }

    internal companion object {
        /** An account's next 30 days, as an answer keeps and draws them. */
        val NextDays = ScreenPanel(PanelKind.NextDays, NextDaysShown.serializer()) { LentNextDays(it) }

        /** An investment's value month by month, as an answer keeps and draws it. */
        val AccountValue = ScreenPanel(PanelKind.AccountValue, AccountValueShown.serializer()) { LentAccountValue(it) }
    }
}

/** The account page's panels, among those the screens lend Insights. */
@Module
@InstallIn(SingletonComponent::class)
interface AccountScreenPanelsModule {
    @Binds
    @IntoSet
    fun bindScreenPanels(panels: AccountScreenPanels): ScreenPanels
}
