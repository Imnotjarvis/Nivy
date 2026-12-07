package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.testResource
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

/** A transaction left out of the statistics, in a backup and back. */
class BackupLeftOutTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    // The app's cache directory is the temporary folder.
    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    @Test
    fun `a backup keeps which transactions are left out of the statistics`() = runTest {
        // given: an expense left out, and one counted
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao()
        val bank = AccountEntity(name = "Bank", color = 1, currency = "EUR")
        accountDao.save(bank)
        val refunded = expense(bank, 10_000.0, leftOut = true)
        val groceries = expense(bank, 40.0, leftOut = false)
        transactionDao.saveMany(listOf(refunded, groceries))
        val backup = newBackupDataUseCase(accountDao, transactionDao = transactionDao).generateJsonBackup()

        // when
        val restored = FakeTransactionDao()
        newBackupDataUseCase(transactionDao = restored).importJson(backup)

        // then
        restored.findAll().associate { it.id to it.leftOut } shouldBe mapOf(refunded.id to true, groceries.id to false)
    }

    @Test
    fun `a backup made before transactions could be left out counts all of them`() = runTest {
        // given: a backup whose transactions don't say
        val file = testResource("backups/nivy-2026-11.json").readText()
        file.contains("leftOut") shouldBe false

        // when
        val restored = FakeTransactionDao()
        newBackupDataUseCase(transactionDao = restored).importJson(file)

        // then
        restored.findAll().shouldNotBeEmpty()
        restored.findAll().map { it.leftOut }.distinct() shouldBe listOf(false)
    }

    private fun expense(account: AccountEntity, amount: Double, leftOut: Boolean) = TransactionEntity(
        accountId = account.id,
        type = TransactionType.EXPENSE,
        amount = amount,
        dateTime = Instant.parse("2026-11-20T10:00:00Z"),
        leftOut = leftOut,
    )
}
