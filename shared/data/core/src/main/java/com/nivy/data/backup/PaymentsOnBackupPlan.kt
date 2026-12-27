package com.nivy.data.backup

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.TransactionEntity
import java.util.UUID

/**
 * This unpaid payment of the plan [here] as the backup's [plan] has it: what the one here gave it is the
 * backup's, and what was changed on it by hand stays, as when a plan is changed in the app
 * (PlannedPaymentsGenerator). An account and its card are one choice, and the same number on an account in
 * another currency is another amount. A transfer that would go to the account it leaves has the backup's type
 * and accounts.
 *
 * @param planned the backup's own unpaid payments of the plan, for the rate of its transfers.
 * @param currencies each account's.
 */
internal fun TransactionEntity.onBackupPlan(
    plan: PlannedPaymentRuleEntity,
    here: PlannedPaymentRuleEntity,
    planned: List<TransactionEntity>,
    currencies: Map<UUID, String?>,
): TransactionEntity {
    fun <T> kept(own: T, given: T, now: T): T = if (own == given) now else own

    val changed = copy(
        amount = if (currencies[accountId] == currencies[here.accountId]) {
            kept(amount, here.amount, now = plan.amount)
        } else {
            amount
        },
        categoryId = kept(categoryId, here.categoryId, now = plan.categoryId),
        title = kept(title, here.title, now = plan.title),
        description = kept(description, here.description, now = plan.description),
    )
    val keptType = kept(type, here.type, now = plan.type)
    val (from, card) = kept(
        accountId to creditCardId,
        here.accountId to here.creditCardId,
        now = plan.accountId to plan.creditCardId,
    )
    val to = kept(toAccountId, here.toAccountId, now = plan.toAccountId)
        .takeIf { keptType == TransactionType.TRANSFER }
    val moved = if (from == to) {
        changed.copy(
            type = plan.type,
            accountId = plan.accountId,
            toAccountId = plan.toAccountId,
            creditCardId = plan.creditCardId,
        )
    } else {
        changed.copy(
            type = keptType,
            accountId = from,
            toAccountId = to,
            creditCardId = card.takeUnless { keptType == TransactionType.INCOME },
        )
    }
    return moved.copy(toAmount = moved.arriving(listOf(this) + planned))
}

// What this transfer brings, at the rate of the first of [transfers] between its accounts. Null without one,
// or for an income or an expense: a transfer that doesn't say brings what leaves.
private fun TransactionEntity.arriving(transfers: List<TransactionEntity>): Double? {
    val same = transfers.firstOrNull { it.accountId == accountId && it.toAccountId == toAccountId && it.amount > 0 }
    return same?.toAmount?.let { if (same.amount == amount) it else it / same.amount * amount }
}
