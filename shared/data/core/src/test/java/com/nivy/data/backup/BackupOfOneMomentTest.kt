package com.nivy.data.backup

import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.TransactionType
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.LoanRecordEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.decodeFromString
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** A backup holds the wallet as it was at one moment, whatever is saved while it's made. */
class BackupOfOneMomentTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    private val transactionDao = FakeTransactionDao()
    private val recordDao = FakeLoanRecordDao()

    // One at a time, as in the database: what's to be saved while one is open waits.
    private var open = false
    private val transaction = object : DatabaseTransaction(mockk(), mockk()) {
        private val one = Mutex()
        override suspend fun <R> run(block: suspend () -> R): R = one.withLock {
            open = true
            block().also { open = false }
        }
    }

    @Test
    fun `a loan's payment made while a backup is saved is whole in it, or not in it at all`() = runTest {
        // given: one made just as the backup has read the loans' payments
        val payingMeanwhile = object : LoanRecordDao by recordDao {
            override suspend fun findAll() = recordDao.findAll().toList().also { pay() }
        }
        var openAsItsWritten: Boolean? = null
        val writing = spyk(json) {
            every { encodeToString(any<SerializationStrategy<Any>>(), any()) } answers {
                openAsItsWritten = open
                callOriginal()
            }
        }

        // when
        val backup = newBackupDataUseCase(
            transactionDao = transactionDao,
            loanRecordDao = payingMeanwhile,
            json = writing,
            transaction = transaction,
        ).generateJsonBackup()

        // then: and it waited until the backup was read, not until it was written
        val inBackup = json.decodeFromString<NivyCompleteData>(backup)
        inBackup.transactions.size shouldBe inBackup.loanRecords.size
        openAsItsWritten shouldBe false
        transactionDao.findAll().size shouldBe 1
    }

    private fun pay() = CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
        transaction.run {
            val day = Instant.parse("2026-11-20T10:00:00Z")
            transactionDao.save(
                TransactionEntity(
                    accountId = UUID.randomUUID(),
                    type = TransactionType.EXPENSE,
                    amount = 250.0,
                    dateTime = day,
                )
            )
            recordDao.save(LoanRecordEntity(loanId = UUID.randomUUID(), amount = 250.0, dateTime = day))
        }
    }
}
