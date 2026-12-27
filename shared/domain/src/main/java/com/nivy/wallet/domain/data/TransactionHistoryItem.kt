package com.nivy.wallet.domain.data

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.flowKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate

/** A row of a transaction history: a day's header or one of its transactions. */
@Immutable
sealed interface TransactionHistoryItem

/** A day's header: its [income] and its [expenses]; what it came to, one less the other, is of this [kind]. */
@Immutable
data class TransactionHistoryDateDivider(
    val date: LocalDate,
    val income: Double,
    val expenses: Double,
    val kind: AmountKind = flowKind(income, expenses),
) : TransactionHistoryItem

@Immutable
data class TransactionHistoryEntry(
    val transaction: Transaction,
    val tags: ImmutableList<Tag> = persistentListOf(),
) : TransactionHistoryItem
