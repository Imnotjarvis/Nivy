package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getToAccount
import com.nivy.data.model.getTransactionType
import com.nivy.data.repository.mapper.TransactionMapper
import java.time.Instant
import java.util.UUID

/**
 * The transaction the screen edits. Unlike [Transaction] it can be incomplete,
 * like a new one without an amount yet.
 */
internal data class TransactionDraft(
    val accountId: UUID,
    val type: TransactionType,
    val amount: Double,
    val toAccountId: UUID? = null,
    val toAmount: Double = amount,
    val title: String? = null,
    val description: String? = null,
    val dateTime: Instant? = null,
    val categoryId: UUID? = null,
    val dueDate: Instant? = null,
    val recurringRuleId: UUID? = null,
    val paidFor: Instant? = null,
    val loanId: UUID? = null,
    val loanRecordId: UUID? = null,
    val chargeShift: Int = 0,
    val creditCardId: UUID? = null,
    // The day its credit card charges it, as it was saved: it shows when it was made. Null for a new
    // one, and once a change has it dated by its card's days as they are now. A transfer whose card
    // was removed has it too, as its money leaves its account then.
    val chargedAt: Instant? = null,
    // Left out of the statistics: kept as it was, so that saving the transaction again keeps it so.
    val leftOut: Boolean = false,
    val id: UUID = UUID.randomUUID(),
)

internal fun Transaction.toDraft(): TransactionDraft = TransactionDraft(
    accountId = getFromAccount().value,
    type = getTransactionType(),
    amount = getFromValue().amount.value,
    toAccountId = getToAccount()?.value,
    toAmount = (this as? Transfer)?.toValue?.amount?.value ?: getFromValue().amount.value,
    title = title?.value,
    description = description?.value,
    // A credit card expense shows when it was bought.
    dateTime = (metadata.purchaseDateTime ?: time).takeIf { settled },
    categoryId = category?.value,
    dueDate = time.takeUnless { settled },
    recurringRuleId = metadata.recurringRuleId,
    paidFor = metadata.paidForDateTime,
    loanId = metadata.loanId,
    loanRecordId = metadata.loanRecordId,
    chargeShift = metadata.chargeShift,
    creditCardId = metadata.creditCard?.value,
    chargedAt = time.takeIf { settled && metadata.purchaseDateTime != null },
    leftOut = metadata.leftOut,
    id = id.value,
)

/** The transaction to save, or null while the draft isn't a valid one. */
internal suspend fun TransactionDraft.toDomain(mapper: TransactionMapper): Transaction? {
    val entity = TransactionEntity(
        accountId = accountId,
        type = type,
        amount = amount,
        toAccountId = toAccountId,
        toAmount = toAmount,
        title = title,
        description = description,
        dateTime = chargedAt ?: dateTime,
        categoryId = categoryId,
        dueDate = dueDate,
        recurringRuleId = recurringRuleId,
        paidForDateTime = paidFor,
        loanId = loanId,
        loanRecordId = loanRecordId,
        purchaseDateTime = dateTime.takeIf { chargedAt != null },
        chargeShift = chargeShift,
        creditCardId = creditCardId,
        leftOut = leftOut,
        id = id,
    )
    return with(mapper) { entity.toDomain() }.getOrNull()
}
