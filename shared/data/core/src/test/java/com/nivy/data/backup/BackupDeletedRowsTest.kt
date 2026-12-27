package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Test
import java.time.Instant

/**
 * A backup from a version that marked rows as deleted instead of deleting them, restored into a wallet whose
 * accounts and categories have the same names.
 */
@Suppress("DEPRECATION") // the tests are about the obsolete field
class BackupDeletedRowsTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val accounts = FakeAccountDao()
    private val transactions = FakeTransactionDao(accounts = accounts)
    private val categories = FakeCategoryDao(transactions)
    private val wallet =
        newBackupDataUseCase(accountDao = accounts, categoryDao = categories, transactionDao = transactions)

    private val cash = AccountEntity(name = "Cash", currency = "EUR", color = 1)
    private val savings = AccountEntity(name = "Savings", currency = "EUR", color = 2)
    private val food = CategoryEntity(name = "Food", color = 3)

    @Test
    fun `an account and a category land on the wallet's of their name, beside deleted ones of that name`() = runTest {
        // given
        accounts.save(cash)
        categories.save(food)
        val inBackup = AccountEntity(name = "Cash", currency = "EUR", color = 4)
        val foodInBackup = CategoryEntity(name = "Food", color = 5)
        val deletedCash = AccountEntity(name = "Cash", currency = "EUR", color = 6, isDeleted = true)
        val deletedFood = CategoryEntity(name = "Food", color = 7, isDeleted = true)
        val coffee = TransactionEntity(
            accountId = inBackup.id,
            type = TransactionType.EXPENSE,
            amount = 5.0,
            categoryId = foodInBackup.id,
            dateTime = Time,
        )

        // when
        restore(
            NivyCompleteData(
                accounts = listOf(deletedCash, inBackup),
                categories = listOf(deletedFood, foodInBackup),
                transactions = listOf(coffee),
            )
        )

        // then
        accounts.findAll().map { it.id } shouldBe listOf(cash.id)
        categories.findAll().map { it.id } shouldBe listOf(food.id)
        transactions.findAll() shouldBe listOf(coffee.copy(accountId = cash.id, categoryId = food.id))
    }

    @Test
    fun `what's of a deleted account or category isn't of the wallet's own of that name`() = runTest {
        // given: 200.00 sent to a savings account deleted since, for a category deleted since
        accounts.save(savings)
        categories.save(food)
        val bank = AccountEntity(name = "Bank", currency = "EUR", color = 4)
        val deletedSavings = AccountEntity(name = "Savings", currency = "EUR", color = 5, isDeleted = true)
        val deletedFood = CategoryEntity(name = "Food", color = 6, isDeleted = true)
        val saved = TransactionEntity(
            accountId = bank.id,
            type = TransactionType.TRANSFER,
            amount = 200.0,
            toAccountId = deletedSavings.id,
            toAmount = 200.0,
            categoryId = deletedFood.id,
            dateTime = Time,
        )

        // when
        restore(
            NivyCompleteData(
                accounts = listOf(bank, deletedSavings),
                categories = listOf(deletedFood),
                transactions = listOf(saved),
            )
        )

        // then: an expense of the bank's, without a category
        val expense = transactions.findAll().single()
        listOf(expense.type, expense.accountId, expense.toAccountId, expense.categoryId) shouldBe
            listOf(TransactionType.EXPENSE, bank.id, null, null)
        transactions.balance(savings.id, Instant.EPOCH, Time.plusSeconds(1)) shouldBe 0.0
    }

    private suspend fun restore(backup: NivyCompleteData) = wallet.importJson(json.encodeToString(backup))

    private companion object {
        val Time: Instant = Instant.parse("2026-10-01T10:00:00Z")
    }
}
