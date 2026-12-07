package com.nivy.data.repository.mapper

import arrow.core.Some
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.testing.account
import com.nivy.data.repository.AccountRepository
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.next
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** A transaction left out of the statistics keeps the flag on its way to the database and back. */
class TransactionMapperLeftOutTest {
    private val from = AccountId(UUID.randomUUID())
    private val to = AccountId(UUID.randomUUID())
    private val accounts = mockk<AccountRepository> {
        coEvery { findById(from) } returns Arb.account(asset = Some(AssetCode.EUR)).next()
        coEvery { findById(to) } returns Arb.account(asset = Some(AssetCode.EUR)).next()
    }
    private val mapper = TransactionMapper(accountRepository = accounts)

    @Test
    fun `an expense, an income and a transfer left out keep the flag through the database`() = runTest {
        // given
        val dao = FakeTransactionDao()
        val leftOut = listOf(expense(), income(), transfer())

        // when
        leftOut.forEach { dao.save(with(mapper) { it.toEntity() }) }
        val read = leftOut.map { transaction ->
            with(mapper) { dao.findById(transaction.id.value)!!.toDomain() }.shouldBeRight()
        }

        // then
        read shouldBe leftOut
        read.map { it.metadata.leftOut } shouldBe listOf(true, true, true)
    }

    @Test
    fun `the flag is written to the entity`() {
        // when
        val entity = with(mapper) { expense().toEntity() }

        // then
        entity.leftOut shouldBe true
    }

    @Test
    fun `an entity without the flag is counted`() = runTest {
        // given
        val entity = TransactionEntity(
            accountId = from.value,
            type = TransactionType.EXPENSE,
            amount = 10.0,
            dateTime = Time,
        )

        // when
        val expense = with(mapper) { entity.toDomain() }.shouldBeRight()

        // then
        expense.metadata.leftOut shouldBe false
    }

    private fun metadata() = TransactionMetadata(
        recurringRuleId = null,
        paidForDateTime = null,
        loanRecordId = null,
        purchaseDateTime = null,
        leftOut = true,
    )

    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)

    private fun expense(): Transaction = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Time,
        settled = true,
        metadata = metadata(),
        value = eur(10_000.0),
        account = from,
    )

    private fun income(): Transaction = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Time,
        settled = false,
        metadata = metadata(),
        value = eur(10_000.0),
        account = from,
    )

    private fun transfer(): Transaction = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Time,
        settled = true,
        metadata = metadata(),
        fromAccount = from,
        fromValue = eur(500.0),
        toAccount = to,
        toValue = eur(500.0),
    )

    private companion object {
        val Time: Instant = Instant.parse("2026-11-20T10:00:00Z")
    }
}
