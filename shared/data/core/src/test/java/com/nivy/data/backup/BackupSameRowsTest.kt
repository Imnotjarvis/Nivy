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

/** A backup restored into the wallet it came from, whose accounts and categories were renamed since. */
class BackupSameRowsTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val accounts = FakeAccountDao()
    private val categories = FakeCategoryDao()
    private val transactions = FakeTransactionDao()
    private val wallet =
        newBackupDataUseCase(accountDao = accounts, categoryDao = categories, transactionDao = transactions)

    private val cash = AccountEntity(name = "Cash", currency = "EUR", color = 1)
    private val bank = AccountEntity(name = "Bank", currency = "EUR", color = 2)
    private val food = CategoryEntity(name = "Food", color = 1)
    private val groceries = CategoryEntity(name = "Groceries", color = 2)

    // 5.00 in cash for food, and 7.00 from the bank for groceries.
    private val backup = NivyCompleteData(
        accounts = listOf(cash, bank),
        categories = listOf(food, groceries),
        transactions = listOf(expense(5.0, cash, food), expense(7.0, bank, groceries)),
    )

    @Test
    fun `accounts and categories that swapped their names keep their own transactions`() = runTest {
        // given
        accounts.saveMany(listOf(cash.copy(name = "Bank"), bank.copy(name = "Cash")))
        categories.saveMany(listOf(food.copy(name = "Groceries"), groceries.copy(name = "Food")))
        transactions.saveMany(backup.transactions)

        // when
        wallet.importJson(json.encodeToString(backup))

        // then
        shouldBeAsInTheBackup()
    }

    @Test
    fun `a name one gave to another of the backup's moves nothing onto it`() = runTest {
        // given
        accounts.saveMany(listOf(cash.copy(name = "Old cash"), bank.copy(name = "Cash")))
        categories.saveMany(listOf(food.copy(name = "Restaurants"), groceries.copy(name = "Food")))
        transactions.saveMany(backup.transactions)

        // when
        wallet.importJson(json.encodeToString(backup))

        // then
        shouldBeAsInTheBackup()
    }

    @Test
    fun `one deleted since comes back beside another of the backup's that has its name now`() = runTest {
        // given
        accounts.save(bank.copy(name = "Cash"))
        categories.save(groceries.copy(name = "Food"))

        // when
        wallet.importJson(json.encodeToString(backup))

        // then
        shouldBeAsInTheBackup()
    }

    @Test
    fun `one renamed keeps its transactions, and a new one of its old name gets none of them`() = runTest {
        // given
        val newCash = AccountEntity(name = "Cash", currency = "EUR", color = 3)
        val newFood = CategoryEntity(name = "Food", color = 3)
        accounts.saveMany(listOf(cash.copy(name = "Old cash"), bank, newCash))
        categories.saveMany(listOf(food.copy(name = "Restaurants"), groceries, newFood))
        transactions.saveMany(backup.transactions)

        // when
        wallet.importJson(json.encodeToString(backup))

        // then
        accounts.findAll().toSet() shouldBe setOf(cash, bank, newCash)
        categories.findAll().toSet() shouldBe setOf(food, groceries, newFood)
        transactions.findAll().toSet() shouldBe backup.transactions.toSet()
    }

    private suspend fun shouldBeAsInTheBackup() {
        accounts.findAll().toSet() shouldBe backup.accounts.toSet()
        categories.findAll().toSet() shouldBe backup.categories.toSet()
        transactions.findAll().toSet() shouldBe backup.transactions.toSet()
    }

    private fun expense(amount: Double, account: AccountEntity, category: CategoryEntity) = TransactionEntity(
        accountId = account.id,
        type = TransactionType.EXPENSE,
        amount = amount,
        categoryId = category.id,
    )
}
