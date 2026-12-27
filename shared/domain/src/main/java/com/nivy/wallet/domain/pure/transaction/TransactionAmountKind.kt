package com.nivy.wallet.domain.pure.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Transaction
import com.nivy.data.model.getTransactionType
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountKind

/**
 * What this transaction's amount is, to hide it by: money in or money out by its type, or [AmountKind.Mixed]
 * for one that says a balance too, as the one an account's balance is adjusted with, its first one often, and
 * the one a loan came to its account with, which is as much as the loan.
 */
val Transaction.amountKind: AmountKind
    get() = transactionAmountKind(
        type = getTransactionType(),
        title = title?.value,
        isWholeLoan = metadata.loanId != null && metadata.loanRecordId == null,
    )

/**
 * [Transaction.amountKind] of one of a [type] and with a [title], from what's known of it on its own, as in
 * its editor; [isWholeLoan] says that a loan came with it.
 */
fun transactionAmountKind(type: TransactionType, title: String?, isWholeLoan: Boolean = false): AmountKind =
    if (title == AdjustTitle || isWholeLoan) AmountKind.Mixed else type.amountKind

/**
 * What the total of these is, to hide it by: of this [kind], or [AmountKind.Mixed] where nothing is in it but
 * what says a balance too, as in the month an account was added with what it held.
 */
fun List<Transaction>.totalKind(kind: AmountKind): AmountKind =
    if (isNotEmpty() && all { it.amountKind == AmountKind.Mixed }) AmountKind.Mixed else kind

/**
 * What the income of these less their expenses comes to, to hide it by: of this [kind], or [AmountKind.Mixed]
 * where all of the one or of the other says a balance too, as the net and the side that shows would tell it.
 */
fun List<Transaction>.netKind(kind: AmountKind): AmountKind =
    if (listOf(incomes(this), expenses(this)).any { it.totalKind(kind) == AmountKind.Mixed }) AmountKind.Mixed else kind
