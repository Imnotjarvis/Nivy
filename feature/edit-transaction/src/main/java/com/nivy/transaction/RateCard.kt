package com.nivy.transaction

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.data.model.Account
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.wallet.domain.data.CustomExchangeRateState

/**
 * The rate card a transfer opens with: the rate of its two amounts, shown if the currencies differ.
 * A transfer without amounts yet, as a new one opened on its destination, has no rate of its own.
 */
private fun displayedExchangeRateState(
    transaction: TransactionDraft,
    account: Account?,
    toAccount: Account?,
    currency: String,
): CustomExchangeRateState = if (transaction.toAccountId == null) {
    CustomExchangeRateState()
} else {
    val toAccountCurrency = toAccount?.asset?.code
    CustomExchangeRateState(
        showCard = toAccountCurrency != account?.asset?.code,
        exchangeRate = (transaction.toAmount / transaction.amount).takeIf { it.isFinite() && it > 0 },
        convertedAmount = transaction.toAmount,
        toCurrencyCode = toAccountCurrency,
        fromCurrencyCode = currency
    )
}

/**
 * The rate of a transfer to another currency, and the amount the other account receives, as the editor shows
 * them, kept as the transfer's accounts and amount change.
 */
@Stable
internal class RateCard(private val exchangeUseCase: ExchangeUseCase) {
    var state by mutableStateOf(CustomExchangeRateState())
        private set

    /**
     * The card [transaction] from [account] to [toAccount] opens with: at the rate of its two
     * amounts, or at the market's while it has none. One still to pay is at the market's too, as it's
     * paid at the day's rate (`DueTransactionsUseCase`). Without one it's at the rate it was planned at,
     * until one is entered to pay it.
     */
    suspend fun show(transaction: TransactionDraft, account: Account?, toAccount: Account?, currency: String) {
        val own = displayedExchangeRateState(transaction, account, toAccount, currency)
        state = own
        if (own.showCard && (own.exchangeRate == null || transaction.dueDate != null)) {
            update(
                from = account,
                to = toAccount,
                amount = { transaction.amount },
                exchangeRate = null,
                resetRate = true,
            )
            if (state.exchangeRate == null && own.exchangeRate != null) state = own.copy(asPlanned = true)
        }
    }

    /**
     * The card for a transfer from [from] to [to]; false when there's none, as when one of them isn't chosen
     * or both have the same currency. The rate is the [exchangeRate] entered, else, but for a [resetRate], the
     * card's own for the same two currencies, else the market's. [amount] is read once the rate is known.
     */
    suspend fun update(
        from: Account?,
        to: Account?,
        amount: () -> Double,
        exchangeRate: Double?,
        resetRate: Boolean,
    ): Boolean {
        if (from == null || to == null || from.asset == to.asset) {
            state = CustomExchangeRateState()
            return false
        }
        val samePair = state.fromCurrencyCode == from.asset.code && state.toCurrencyCode == to.asset.code
        val ownRate = state.exchangeRate?.takeIf { samePair && !resetRate }
        val rate = exchangeRate
            ?: ownRate
            ?: exchangeUseCase.convert(PositiveValue(PositiveDouble.unsafe(1.0), from.asset), to = to.asset)
                .getOrNull()?.amount?.value
        state = CustomExchangeRateState(
            showCard = true,
            toCurrencyCode = to.asset.code,
            fromCurrencyCode = from.asset.code,
            exchangeRate = rate,
            convertedAmount = rate?.let { it * amount() },
            asPlanned = exchangeRate == null && ownRate != null && state.asPlanned,
        )
        return true
    }
}
