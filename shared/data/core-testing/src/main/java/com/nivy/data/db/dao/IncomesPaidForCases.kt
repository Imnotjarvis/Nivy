package com.nivy.data.db.dao

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import org.jetbrains.annotations.VisibleForTesting
import java.time.Instant
import java.util.UUID

/**
 * The cases the incomes for a period must pass: the database's query
 * (TransactionDaoIncomesPaidForTest, on a device) and FakeTransactionDao's copy of it
 * (FakeTransactionDaoIncomesPaidForTest), so that the two can't drift apart.
 */
@VisibleForTesting
object IncomesPaidForCases {
    /** November 2026, the period asked for. */
    val From: Instant = Instant.parse("2026-11-01T00:00:00Z")
    val To: Instant = Instant.parse("2026-11-30T23:59:59.999Z")

    // Due on November 30th, received on December 1st.
    private val ReceivedLate = income("2026-12-01T09:00:00Z", paidFor = "2026-11-30T09:00:00Z")
    private val NeverPlanned = income("2026-11-15T09:00:00Z")
    private val AtTheFirstInstant = income("2026-11-01T00:00:00Z")
    private val AtTheLastInstant = income("2026-11-30T23:59:59.999Z")

    val transactions = listOf(
        ReceivedLate,
        NeverPlanned,
        AtTheFirstInstant,
        AtTheLastInstant,
        // Due on December 1st, received early, on November 28th: it's December's.
        income("2026-11-28T09:00:00Z", paidFor = "2026-12-01T09:00:00Z"),
        // One second before the period and one after it.
        income("2026-10-31T23:59:59Z"),
        income("2026-12-01T00:00:01Z"),
        // Planned for November, not received yet: neither date.
        income(null).copy(dueDate = Instant.parse("2026-11-20T09:00:00Z")),
        // Not incomes, paid for November.
        income("2026-11-03T09:00:00Z", paidFor = "2026-11-03T09:00:00Z").copy(type = TransactionType.EXPENSE),
        income("2026-11-04T09:00:00Z", paidFor = "2026-11-04T09:00:00Z").copy(
            type = TransactionType.TRANSFER,
            toAccountId = UUID.nameUUIDFromBytes("Broker".toByteArray()),
            toAmount = 100.0,
        ),
    )

    /** The incomes for [From] to [To], the one received last first. */
    val PaidFor: List<UUID> = listOf(ReceivedLate.id, AtTheLastInstant.id, NeverPlanned.id, AtTheFirstInstant.id)

    private fun income(dateTime: String?, paidFor: String? = null) = TransactionEntity(
        accountId = UUID.nameUUIDFromBytes("Bank".toByteArray()),
        type = TransactionType.INCOME,
        amount = 100.0,
        dateTime = dateTime?.let(Instant::parse),
        paidForDateTime = paidFor?.let(Instant::parse),
    )
}
