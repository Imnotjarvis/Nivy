package com.nivy.data.db.dao

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import org.jetbrains.annotations.VisibleForTesting
import java.time.Instant
import java.util.UUID

/**
 * The cases the transfers made in a period must pass: the database's query
 * (TransactionDaoTransfersMadeTest, on a device) and FakeTransactionDao's copy of it
 * (FakeTransactionDaoTransfersMadeTest), so that the two can't drift apart.
 */
@VisibleForTesting
object TransfersMadeCases {
    /** November 2026, the period asked for. */
    val From: Instant = Instant.parse("2026-11-01T00:00:00Z")
    val To: Instant = Instant.parse("2026-11-30T23:59:59.999Z")

    // Made by card on November 28th, dated when the card charges it, December 15th.
    private val MadeByCard = transfer("2026-12-15T09:00:00Z", made = "2026-11-28T09:00:00Z")
    private val MadeAndPaid = transfer("2026-11-02T09:00:00Z")
    private val AtTheFirstInstant = transfer("2026-11-01T00:00:00Z")
    private val AtTheLastInstant = transfer("2026-11-30T23:59:59.999Z")

    val transactions = listOf(
        MadeByCard,
        MadeAndPaid,
        AtTheFirstInstant,
        AtTheLastInstant,
        // One second before the period and one after it.
        transfer("2026-10-31T23:59:59Z"),
        transfer("2026-12-01T00:00:01Z"),
        // Made by card in October, charged in November: made before the period.
        transfer("2026-11-10T09:00:00Z", made = "2026-10-30T09:00:00Z"),
        // Made after it.
        transfer("2026-12-02T09:00:00Z"),
        // Planned for November, not paid yet: not made.
        transfer(null).copy(dueDate = Instant.parse("2026-11-20T09:00:00Z")),
        // Not a transfer.
        transfer("2026-11-03T09:00:00Z").copy(type = TransactionType.EXPENSE, toAccountId = null, toAmount = null),
    )

    /** The transfers made from [From] to [To], both ends counting, the one charged last first. */
    val Made: List<UUID> = listOf(MadeByCard.id, AtTheLastInstant.id, MadeAndPaid.id, AtTheFirstInstant.id)

    private fun transfer(dateTime: String?, made: String? = null) = TransactionEntity(
        accountId = UUID.nameUUIDFromBytes("Bank".toByteArray()),
        type = TransactionType.TRANSFER,
        amount = 100.0,
        toAccountId = UUID.nameUUIDFromBytes("Broker".toByteArray()),
        toAmount = 100.0,
        dateTime = dateTime?.let(Instant::parse),
        purchaseDateTime = made?.let(Instant::parse),
    )
}
