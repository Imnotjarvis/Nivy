package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeQuickAddDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.QuickAddEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** A backup that names categories it doesn't hold, as Ivy Wallet's do once one in use is deleted. */
class BackupMissingCategoriesTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val transactions = FakeTransactionDao()
    private val plans = FakePlannedPaymentDao()
    private val quickAdds = FakeQuickAddDao()
    private val categories = FakeCategoryDao(transactions, plans, quickAdds)
    private val budgets = FakeBudgetDao()
    private val wallet = newBackupDataUseCase(
        categoryDao = categories,
        budgetDao = budgets,
        transactionDao = transactions,
        plannedPaymentDao = plans,
        quickAddDao = quickAdds,
    )

    private val bank = AccountEntity(name = "Bank", currency = "EUR", color = 1)
    private val food = CategoryEntity(name = "Food", color = 1)

    @Test
    fun `what names a category that isn't there comes in without one`() = runTest {
        restoredCategories(named = UUID.randomUUID()) shouldBe listOf(null, null, null)
    }

    @Suppress("DEPRECATION") // the test is about the obsolete field
    @Test
    fun `what names a category the backup marks as deleted comes in without one`() = runTest {
        val deleted = CategoryEntity(name = "Gone", color = 2, isDeleted = true)

        restoredCategories(named = deleted.id, held = listOf(food, deleted)) shouldBe listOf(null, null, null)
    }

    @Test
    fun `what names a category of the backup's, or of the wallet's alone, keeps it`() = runTest {
        val pets = CategoryEntity(name = "Pets", color = 3)
        categories.save(pets)

        restoredCategories(named = food.id) shouldBe List(3) { food.id }
        restoredCategories(named = pets.id) shouldBe List(3) { pets.id }
    }

    @Test
    fun `a budget comes in without a category that isn't there, and not at all when it counted no other`() = runTest {
        // given
        val gone = UUID.randomUUID()
        val alsoGone = UUID.randomUUID()
        val pets = CategoryEntity(name = "Pets", color = 3)
        categories.save(pets)
        budgets.save(budget("Hobbies here", gone))
        val backup = NivyCompleteData(
            accounts = listOf(bank),
            categories = listOf(food),
            budgets = listOf(
                budget("Hobbies", gone),
                budget("Hobbies from the bank", gone, alsoGone).copy(accountIdsSerialized = "${bank.id}"),
                budget("Fun", gone, food.id, alsoGone, pets.id),
                budget("Food", food.id),
                budget("All spending"),
            ),
        )

        // when
        wallet.importJson(json.encodeToString(backup))

        // then
        budgets.findAll().map { it.name to it.categoryIdsSerialized } shouldBe listOf(
            "Hobbies here" to "$gone",
            "Fun" to "${food.id},${pets.id}",
            "Food" to "${food.id}",
            "All spending" to "",
        )
    }

    private fun budget(name: String, vararg categories: UUID) = BudgetEntity(
        name = name,
        amount = 100.0,
        categoryIdsSerialized = categories.joinToString(","),
        accountIdsSerialized = "",
        orderId = 0.0,
    )

    /**
     * The categories of a transaction, a repeating planned payment and a quick add, once a backup where
     * each is in the category [named] is restored: it has the categories [held].
     */
    private suspend fun restoredCategories(
        named: UUID,
        held: List<CategoryEntity> = listOf(food),
    ): List<UUID?> {
        val spent = TransactionEntity(
            accountId = bank.id,
            type = TransactionType.EXPENSE,
            amount = 50.0,
            dateTime = Instant.parse("2026-11-03T10:00:00Z"),
            categoryId = named,
        )
        val plan = PlannedPaymentRuleEntity(
            startDate = Instant.parse("2026-12-03T10:00:00Z"),
            intervalN = 1,
            intervalType = IntervalType.MONTH,
            oneTime = false,
            type = TransactionType.EXPENSE,
            accountId = bank.id,
            amount = 50.0,
            categoryId = named,
        )
        val quickAdd =
            QuickAddEntity(type = TransactionType.EXPENSE, accountId = bank.id, amount = 2.2, categoryId = named)
        val backup = NivyCompleteData(
            accounts = listOf(bank),
            categories = held,
            transactions = listOf(spent),
            plannedPaymentRules = listOf(plan),
            quickAdds = listOf(quickAdd),
        )

        wallet.importJson(json.encodeToString(backup))

        return listOf(
            transactions.findById(spent.id)!!.categoryId,
            plans.findById(plan.id)!!.categoryId,
            quickAdds.findById(quickAdd.id)!!.categoryId,
        )
    }
}
