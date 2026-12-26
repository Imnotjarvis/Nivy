package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/**
 * The plans of a backup that comes back over the wallet: the last date each has planned a payment for, and what
 * the payments planned since it was made come to.
 */
class BackupPlansTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val bank = UUID.randomUUID()
    private val accounts = FakeAccountDao()
    private val transactions = FakeTransactionDao()
    private val plans = FakePlannedPaymentDao()
    private val categories = FakeCategoryDao(transactions, plans)
    private val wallet = newBackupDataUseCase(
        accountDao = accounts,
        transactionDao = transactions,
        plannedPaymentDao = plans,
        categoryDao = categories,
    )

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

    @Test
    fun `a plan changed since comes back as it was, with the payments it had`() = runTest {
        // given: every month to December, then every week without an end, a week of it paid
        val rent = plan(plannedUntil = at("2026-12-01")).copy(endDate = at("2026-12-15"))
        val had = listOf(due(rent, "2026-11-01"), due(rent, "2026-12-01"))
        val backup = backup(rent, *had.toTypedArray())
        plans.save(rent.copy(intervalType = IntervalType.WEEK, endDate = null, plannedUntil = at("2028-03-12")))
        val paid = due(rent, "2026-11-08").copy(dateTime = at("2026-11-08"), dueDate = null)
        transactions.saveMany(listOf(paid, due(rent, "2026-11-15"), due(rent, "2028-03-12")))

        // when
        wallet.importJson(backup)

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2026-12-01")
        transactions.findAllByRecurringRuleId(rent.id) shouldContainExactlyInAnyOrder had + paid
    }

    @Test
    fun `a one-time plan put off since is due once, on the day it was`() = runTest {
        // given
        val passport = plan(plannedUntil = null).copy(oneTime = true)
        val had = due(passport, "2026-11-01")
        val backup = backup(passport, had)
        plans.save(passport.copy(startDate = at("2026-12-20")))
        transactions.save(due(passport, "2026-12-20"))

        // when
        wallet.importJson(backup)

        // then
        transactions.findAllByRecurringRuleId(passport.id) shouldBe listOf(had)
    }

    @Test
    fun `a plan whose dates were changed since, and changed back, has each payment once`() = runTest {
        // given: planned again each time, so under other ids, and by now on to January
        val rent = plan(plannedUntil = at("2026-12-01"))
        val paid = due(rent, "2026-11-01").copy(
            dateTime = at("2026-10-20"),
            dueDate = null,
            paidForDateTime = at("2026-11-01"),
        )
        val had = listOf(paid, due(rent, "2026-12-01"))
        val passport = plan(plannedUntil = null).copy(oneTime = true)
        val hadOnce = due(passport, "2026-11-01")
        plans.saveMany(listOf(rent.copy(plannedUntil = at("2027-01-01")), passport))
        val since = due(rent, "2027-01-01")
        transactions.saveMany(listOf(due(rent, "2026-11-01"), due(rent, "2026-12-01"), since))
        transactions.save(due(passport, "2026-11-01"))

        // when
        wallet.importJson(backup(rent, *had.toTypedArray()))
        wallet.importJson(backup(passport, hadOnce))

        // then
        transactions.findAllByRecurringRuleId(rent.id) shouldContainExactlyInAnyOrder had + since
        transactions.findAllByRecurringRuleId(passport.id) shouldBe listOf(hadOnce)
    }

    @Test
    fun `a payment planned since and moved onto the day of one the backup has stays beside it`() = runTest {
        // given: January's is to be paid with December's
        val rent = plan(plannedUntil = at("2026-12-01"))
        val had = due(rent, "2026-12-01")
        plans.save(rent.copy(plannedUntil = at("2027-01-01")))
        val moved = due(rent, "2026-12-01")
        transactions.saveMany(listOf(had, moved))

        // when
        wallet.importJson(backup(rent, had))

        // then
        transactions.findAllByRecurringRuleId(rent.id) shouldContainExactlyInAnyOrder listOf(had, moved)
    }

    @Test
    fun `payments planned since are as the backup's plan has them, but for those paid`() = runTest {
        // given: 800.00 from the bank then, and since, everything of it changed, and planned on to February
        val home = CategoryEntity(name = "Home", color = 0)
        categories.save(home)
        val rent = plan(plannedUntil = at("2026-12-01")).copy(title = "Rent", categoryId = home.id)
        val had = due(rent, "2026-12-01")
        val backup = backup(rent, had)
        val now = rent.copy(
            amount = 950.0,
            title = "Flat",
            description = "Lease",
            categoryId = null,
            accountId = UUID.randomUUID(),
            creditCardId = UUID.randomUUID(),
            plannedUntil = at("2027-02-01"),
        )
        plans.save(now)
        val paid = due(now, "2027-01-01").copy(dateTime = at("2027-01-02"), dueDate = null)
        val planned = due(now, "2027-02-01").copy(leftOut = true)
        transactions.saveMany(listOf(due(now, "2026-12-01").copy(id = had.id), paid, planned))

        // when
        wallet.importJson(backup)

        // then
        plans.findById(rent.id)?.plannedUntil shouldBe at("2027-02-01")
        transactions.findAllByRecurringRuleId(rent.id) shouldContainExactlyInAnyOrder
            listOf(had, paid, due(rent, "2027-02-01").copy(leftOut = true, id = planned.id))
    }

    @Test
    fun `what was changed by hand on a payment planned since stays, and the rest is the backup's`() = runTest {
        // given
        val dollars = AccountEntity(name = "Dollars", currency = "USD", color = 0)
        val joint = AccountEntity(name = "Joint", currency = "EUR", color = 0)
        accounts.saveMany(listOf(AccountEntity(name = "Bank", currency = "EUR", color = 0, id = bank), dollars, joint))
        val card = UUID.randomUUID()
        val power = plan(plannedUntil = at("2026-12-01")).copy(title = "Power", creditCardId = card)
        val now = power.copy(amount = 950.0, title = "Electricity", creditCardId = null)
        plans.save(now)
        val dearer = due(now, "2027-01-01").copy(amount = 72.35, description = "Cold")
        val renamed = due(now, "2027-02-01").copy(title = "Heating", dueDate = at("2027-02-10"))
        val fromJoint = due(now, "2027-03-01").copy(accountId = joint.id)
        val inDollars = due(now, "2027-04-01").copy(accountId = dollars.id)
        transactions.saveMany(listOf(dearer, renamed, fromJoint, inDollars))

        // when
        wallet.importJson(backup(power, due(power, "2026-12-01")))

        // then: 950 dollars were never the plan's 950 euros
        listOf(dearer, renamed, fromJoint, inDollars).map { transactions.findById(it.id) } shouldBe listOf(
            dearer.copy(title = "Power", creditCardId = card),
            renamed.copy(amount = 800.0, creditCardId = card),
            fromJoint.copy(amount = 800.0, title = "Power"),
            inDollars.copy(title = "Power"),
        )
    }

    @Test
    fun `a transfer planned since brings what the backup's plan does, at the rate it was planned at`() = runTest {
        // given: 800.00 to an account in dollars, 1,000.00 there
        val dollars = UUID.randomUUID()
        val savings = UUID.randomUUID()
        val saving = plan(plannedUntil = at("2026-12-01"))
            .copy(type = TransactionType.TRANSFER, toAccountId = dollars)
        val had = due(saving, "2026-12-01").copy(toAmount = 1_000.0)
        val backup = backup(saving, had)

        listOf(
            // half of it since, at another rate
            Triple(saving.copy(amount = 400.0), 600.0, 1_200.0),
            // half of it since, to another account in euros
            Triple(saving.copy(amount = 400.0, toAccountId = savings), 400.0, 1_000.0),
            // the same since, at a rate typed on its page
            Triple(saving, 1_234.56, 1_234.56),
        ).forEach { (now, brought, brings) ->
            plans.save(now.copy(plannedUntil = at("2027-01-01")))
            val planned = due(now, "2027-01-01").copy(toAmount = brought)
            transactions.save(planned)

            // when
            wallet.importJson(backup)

            // then
            transactions.findById(planned.id) shouldBe
                due(saving, "2027-01-01").copy(toAmount = brings, id = planned.id)
        }
    }

    @Test
    fun `a payment planned since has the type of the backup's plan, and goes to no account it leaves`() = runTest {
        // given: a transfer to the savings then, and an expense since, one of them paid from the savings
        val savings = UUID.randomUUID()
        val card = UUID.randomUUID()
        val saving = plan(plannedUntil = at("2026-12-01")).copy(
            type = TransactionType.TRANSFER,
            toAccountId = savings,
            creditCardId = card,
        )
        val now = plan(plannedUntil = at("2027-03-01")).copy(id = saving.id)
        plans.save(now)
        val planned = due(now, "2027-01-01")
        val fromSavings = due(now, "2027-02-01").copy(accountId = savings)
        val refund = due(now, "2027-03-01").copy(type = TransactionType.INCOME)
        transactions.saveMany(listOf(planned, fromSavings, refund))

        // when
        wallet.importJson(backup(saving, due(saving, "2026-12-01").copy(toAmount = 800.0)))

        // then
        listOf(planned, fromSavings, refund).map { transactions.findById(it.id) } shouldBe listOf(
            due(saving, "2027-01-01").copy(toAmount = 800.0, id = planned.id),
            due(saving, "2027-02-01").copy(toAmount = 800.0, id = fromSavings.id),
            refund,
        )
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

    // The unpaid payment the plan gives that day.
    private fun due(plan: PlannedPaymentRuleEntity, date: String) = TransactionEntity(
        accountId = plan.accountId,
        type = plan.type,
        amount = plan.amount,
        toAccountId = plan.toAccountId,
        title = plan.title,
        description = plan.description,
        categoryId = plan.categoryId,
        dueDate = at(date),
        recurringRuleId = plan.id,
        creditCardId = plan.creditCardId,
    )

    private fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
}
