package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** The last date each repeating plan has planned a payment for, as a backup comes back. */
class BackupPlansTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val bank = UUID.randomUUID()
    private val transactions = FakeTransactionDao()
    private val plans = FakePlannedPaymentDao()
    private val wallet = newBackupDataUseCase(transactionDao = transactions, plannedPaymentDao = plans)

    @Test
    fun `in an empty wallet a plan has planned up to where it had, whatever its payments moved to`() = runTest {
        // given: its last payment, December's, moved to January 20
        val rent = plan(plannedUntil = at("2026-12-01"))

        // when
        wallet.importJson(backup(rent, due(rent, "2026-11-01"), due(rent, "2027-01-20")))

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2026-12-01")
    }

    @Test
    fun `a backup from before plans remembered it has them planned up to the latest of their payments`() = runTest {
        // given: paid ahead for December, and due in November
        val rent = plan(plannedUntil = null)
        val paid = due(rent, "2026-11-01").copy(
            dateTime = at("2026-10-20"),
            dueDate = null,
            paidForDateTime = at("2026-12-01"),
        )
        val passport = plan(plannedUntil = null).copy(oneTime = true)

        // when
        wallet.importJson(backup(rent, paid, due(rent, "2026-11-01")))
        wallet.importJson(backup(passport, due(passport, "2026-12-20")))

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2026-12-01")
        plans.findById(passport.id)?.plannedUntil shouldBe null
    }

    @Test
    fun `back in the wallet it was made in, a plan keeps the payments planned since as planned`() = runTest {
        // given: the wallet went on to January since
        val rent = plan(plannedUntil = at("2026-12-01"))
        val backup = backup(rent, due(rent, "2026-11-01"), due(rent, "2026-12-01"))
        plans.save(rent.copy(plannedUntil = at("2027-01-01")))
        transactions.save(due(rent, "2027-01-01"))

        // when
        wallet.importJson(backup)

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2027-01-01")
    }

    @Test
    fun `a plan that has ended since comes back planned up to the latest payment it left`() = runTest {
        // given: January's was paid, and the plan ended with it
        val rent = plan(plannedUntil = at("2026-12-01"))
        transactions.save(due(rent, "2027-01-01").copy(dateTime = at("2027-01-01"), dueDate = null))

        // when
        wallet.importJson(backup(rent, due(rent, "2026-12-01")))

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2027-01-01")
    }

    private fun backup(plan: PlannedPaymentRuleEntity, vararg payments: TransactionEntity): String =
        json.encodeToString(
            NivyCompleteData.serializer(),
            NivyCompleteData(plannedPaymentRules = listOf(plan), transactions = payments.toList()),
        )

    private fun plan(plannedUntil: Instant?) = PlannedPaymentRuleEntity(
        startDate = at("2026-11-01"),
        intervalN = 1,
        intervalType = IntervalType.MONTH,
        oneTime = false,
        type = TransactionType.EXPENSE,
        accountId = bank,
        amount = 800.0,
        plannedUntil = plannedUntil,
    )

    private fun due(plan: PlannedPaymentRuleEntity, date: String) = TransactionEntity(
        accountId = bank,
        type = TransactionType.EXPENSE,
        amount = 800.0,
        dueDate = at(date),
        recurringRuleId = plan.id,
    )

    private fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
}
