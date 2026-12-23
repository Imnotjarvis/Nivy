package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.CreditCard
import com.nivy.domain.usecase.creditcard.chargeDateTime
import com.nivy.domain.usecase.creditcard.minChargeShift
import com.nivy.wallet.ui.edit.core.CardCharge
import java.time.Instant
import java.time.LocalDateTime

/**
 * When the card charges the expense or transfer, moved by [chargeShift] months, and whether it can move
 * a month earlier without falling on or before the [purchase]. Null when it isn't paid with a card, and
 * for one that's planned.
 */
internal fun cardCharge(
    transactionType: TransactionType,
    dueDate: Instant?,
    creditCard: CreditCard?,
    chargeShift: Int,
    purchase: () -> LocalDateTime,
): CardCharge? {
    if (transactionType == TransactionType.INCOME || dueDate != null || creditCard == null) return null
    val bought = purchase()
    return CardCharge(
        day = creditCard.chargeDateTime(bought, chargeShift).toLocalDate(),
        canMoveEarlier = chargeShift > creditCard.minChargeShift(bought),
    )
}
