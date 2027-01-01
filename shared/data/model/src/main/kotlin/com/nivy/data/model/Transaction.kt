package com.nivy.data.model

import com.nivy.base.model.TransactionType
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.sync.Identifiable
import com.nivy.data.model.sync.UniqueId
import java.time.Instant
import java.util.UUID

@JvmInline
value class TransactionId(override val value: UUID) : UniqueId

sealed interface Transaction : Identifiable<TransactionId> {
    override val id: TransactionId
    val title: NotBlankTrimmedString?
    val description: NotBlankTrimmedString?
    val category: CategoryId?
    val time: Instant
    val settled: Boolean
    val metadata: TransactionMetadata
}

data class Income(
    override val id: TransactionId,
    override val title: NotBlankTrimmedString?,
    override val description: NotBlankTrimmedString?,
    override val category: CategoryId?,
    override val time: Instant,
    override val settled: Boolean,
    override val metadata: TransactionMetadata,
    val value: PositiveValue,
    val account: AccountId,
) : Transaction

data class Expense(
    override val id: TransactionId,
    override val title: NotBlankTrimmedString?,
    override val description: NotBlankTrimmedString?,
    override val category: CategoryId?,
    override val time: Instant,
    override val settled: Boolean,
    override val metadata: TransactionMetadata,
    val value: PositiveValue,
    val account: AccountId,
) : Transaction

data class Transfer(
    override val id: TransactionId,
    override val title: NotBlankTrimmedString?,
    override val description: NotBlankTrimmedString?,
    override val category: CategoryId?,
    override val time: Instant,
    override val settled: Boolean,
    override val metadata: TransactionMetadata,
    val fromAccount: AccountId,
    val fromValue: PositiveValue,
    val toAccount: AccountId,
    val toValue: PositiveValue,
) : Transaction

data class TransactionMetadata(
    val recurringRuleId: UUID?,
    val paidForDateTime: Instant?,
    // This refers to the loan id that is linked with a transaction
    val loanId: UUID? = null,
    // This refers to the loan record id that is linked with a transaction
    val loanRecordId: UUID?,
    // When a credit card expense was bought; its time is then the date the card charges it. A transfer
    // keeps it once its card is removed, as the account it went to has the money from then.
    val purchaseDateTime: Instant?,
    // The months the user moved a credit card expense's charge from its usual date: + later, - earlier.
    val chargeShift: Int = 0,
    // The credit card an expense is paid with; null when it's paid from the account.
    val creditCard: CreditCardId? = null,
    // Left out of the statistics: it still counts in its accounts' balances and shows in lists, but
    // no total or chart of income, spending or moves counts it, as a large one-off would skew them.
    val leftOut: Boolean = false,
)

/** The transactions the statistics count: all but those left out of them ([TransactionMetadata.leftOut]). */
fun <T : Transaction> Iterable<T>.countedInStats(): List<T> = filterNot { it.metadata.leftOut }

/** The transactions left out of the statistics ([TransactionMetadata.leftOut]), which still count in balances. */
fun <T : Transaction> Iterable<T>.leftOutOfStats(): List<T> = filter { it.metadata.leftOut }

/** The day a planned payment was due: a paid one keeps it in its metadata. Any other's own day. */
val Transaction.dueDate: Instant get() = metadata.paidForDateTime ?: time

fun Transaction.getTransactionType(): TransactionType = when (this) {
    is Expense -> TransactionType.EXPENSE
    is Income -> TransactionType.INCOME
    is Transfer -> TransactionType.TRANSFER
}

fun Transaction.getFromValue(): PositiveValue = when (this) {
    is Expense -> value
    is Income -> value
    is Transfer -> fromValue
}

fun Transaction.getFromAccount(): AccountId = when (this) {
    is Expense -> account
    is Income -> account
    is Transfer -> fromAccount
}

fun Transaction.getToAccount(): AccountId? = when (this) {
    is Expense -> null
    is Income -> null
    is Transfer -> toAccount
}

/** This transaction, of whatever kind, with a new [id], [time], [settled] or [metadata]. */
fun Transaction.copy(
    id: TransactionId = this.id,
    time: Instant = this.time,
    settled: Boolean = this.settled,
    metadata: TransactionMetadata = this.metadata,
): Transaction = when (this) {
    is Expense -> copy(id = id, time = time, settled = settled, metadata = metadata)
    is Income -> copy(id = id, time = time, settled = settled, metadata = metadata)
    is Transfer -> copy(id = id, time = time, settled = settled, metadata = metadata)
}
