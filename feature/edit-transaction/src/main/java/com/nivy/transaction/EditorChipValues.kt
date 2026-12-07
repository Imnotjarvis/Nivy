package com.nivy.transaction

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.data.model.CreditCard
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.formatDecimals
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDateTime

/** What the card chip shows and its menu offers: kept whole while the chip closes. */
@Immutable
internal data class CardChoiceShown(
    val cards: ImmutableList<CreditCard>,
    val selected: CreditCard?,
    val chargeDate: LocalDateTime?,
    val canMoveEarlier: Boolean,
)

/** The card chip, for an account with credit cards; none otherwise. */
internal fun EditTransactionViewState.cardChoice(): CardChoiceShown? =
    if (creditCards.isEmpty()) {
        null
    } else {
        CardChoiceShown(
            cards = creditCards,
            selected = creditCard,
            chargeDate = chargeDate,
            canMoveEarlier = canMoveChargeEarlier,
        )
    }

/**
 * A transfer's rate between two currencies, "1 EUR = 1.08 USD", in as many decimals as the other
 * currency has; "?" while there's none. Null when the transfer has one currency, or isn't one.
 */
internal fun EditTransactionViewState.rateLabel(): String? {
    if (!showsRateCard) return null
    val to = customExchangeRateState.toCurrencyCode ?: currency
    val rate = customExchangeRateState.exchangeRate?.formatDecimals(NivyCurrency.getDecimalPlaces(to)) ?: "?"
    return "1 $currency = $rate $to"
}

/** A transfer between two currencies shows the rate it's made at. */
internal val EditTransactionViewState.showsRateCard: Boolean
    get() = transactionType == TransactionType.TRANSFER && customExchangeRateState.showCard

/** When it was made shows, unless it's a payment to come. */
internal val EditTransactionViewState.showsDate: Boolean
    get() = dueDate == null || dateTime != null

/** A transaction without a date yet, and not planned, can be planned instead. */
internal val EditTransactionViewState.canBecomePlanned: Boolean
    get() = dueDate == null && dateTime == null
