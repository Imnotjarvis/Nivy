package com.nivy.wallet.migrations

import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeQuickAddDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.QuickAddEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.wallet.migrations.impl.MissingCategoriesMigration
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class MissingCategoriesMigrationTest {
    private val transactions = FakeTransactionDao()
    private val plans = FakePlannedPaymentDao()
    private val quickAdds = FakeQuickAddDao()
    private val categories = FakeCategoryDao(transactions, plans, quickAdds)

    @Test
    fun `what names a category that isn't there loses it, and the rest stays as it is, run once or twice`() = runTest {
        // given: each kind in Food, in a category that isn't there, and in none
        val food = CategoryEntity(name = "Food", color = 0)
        categories.save(food)
        val named = listOf(food.id, UUID.randomUUID(), null)
        val account = UUID.randomUUID()
        val spent = named.map { TransactionEntity(account, TransactionType.EXPENSE, amount = 12.0, categoryId = it) }
        val planned = named.map {
            PlannedPaymentRuleEntity(
                startDate = Instant.EPOCH,
                intervalN = null,
                intervalType = null,
                oneTime = true,
                type = TransactionType.EXPENSE,
                accountId = account,
                categoryId = it,
            )
        }
        val added = named.map { QuickAddEntity(TransactionType.EXPENSE, account, amount = 2.2, categoryId = it) }
        transactions.saveMany(spent)
        plans.saveMany(planned)
        quickAdds.saveMany(added)

        repeat(2) {
            // when
            MissingCategoriesMigration(categories).migrate()

            // then
            val left = listOf(food.id, null, null)
            transactions.findAll().toSet() shouldBe spent.zip(left) { row, id -> row.copy(categoryId = id) }.toSet()
            plans.findAll() shouldBe planned.zip(left) { row, id -> row.copy(categoryId = id) }
            quickAdds.findAll() shouldBe added.zip(left) { row, id -> row.copy(categoryId = id) }
        }
    }
}
