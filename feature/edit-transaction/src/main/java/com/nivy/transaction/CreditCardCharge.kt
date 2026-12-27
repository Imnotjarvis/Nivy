package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.CreditCard
import com.nivy.domain.usecase.creditcard.chargeDateTime
import com.nivy.domain.usecase.creditcard.chargeShiftTo
import com.nivy.domain.usecase.creditcard.minChargeShift
import com.nivy.wallet.ui.edit.core.CardCharge
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * When the card charges the expense or transfer: [chargedOn], the day it was saved on, or else by the card's
 * days, moved by [chargeShift] months. And whether it can move a month earlier without falling on or before
 * the [purchase]. Null when it isn't paid with a card, and for one that's planned.
 */
internal fun cardCharge(
    transactionType: TransactionType,
    dueDate: Instant?,
    creditCard: CreditCard?,
    chargeShift: Int,
    chargedOn: LocalDate?,
    purchase: () -> LocalDateTime,
): CardCharge? {
    if (transactionType == TransactionType.INCOME || dueDate != null || creditCard == null) return null
    val bought = purchase()
    val day = chargedOn ?: creditCard.chargeDateTime(bought, chargeShift).toLocalDate()
    return CardCharge(
        day = day,
        canMoveEarlier = creditCard.chargeShiftTo(day, bought) > creditCard.minChargeShift(bought),
    )
}
