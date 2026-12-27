package com.nivy.wallet.domain.logic

import com.nivy.data.model.Transaction
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.NoTransferExchangeRate
import com.nivy.ui.R

/**
 * Pays what's [due], as a tap on a page's Pay or Get asks; false when it couldn't be. A transfer without the
 * exchange rate it needs stays due, and the message asks for one, as the editor does.
 */
suspend fun UserWrites.pay(due: Transaction, dueTransactionsUseCase: DueTransactionsUseCase): Boolean = try {
    save(R.string.msg_change_not_saved) { dueTransactionsUseCase.pay(due) }
} catch (ignored: NoTransferExchangeRate) {
    refuse(R.string.msg_enter_exchange_rate)
    false
}
