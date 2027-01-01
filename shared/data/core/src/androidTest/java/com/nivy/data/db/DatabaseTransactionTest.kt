package com.nivy.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.base.model.AccountType
import com.nivy.data.DataObserver
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabaseTransactionTest {

    private lateinit var db: NivyRoomDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NivyRoomDatabase::class.java).build()
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun aBlockCutShortUndoesItsWritesEvenThoseMadeOnTheIoDispatcher() = runBlocking {
        val cash = AccountEntity(name = "Cash", currency = "EUR", color = 0)
        val bank = AccountEntity(name = "Bank", currency = "EUR", color = 0)

        val cut = runCatching {
            DatabaseTransaction(db, DataObserver()).run {
                db.accountDao.save(cash)
                // As a repository writes: on the IO dispatcher, still in the transaction.
                withContext(Dispatchers.IO) { db.accountDao.save(bank) }
                error("Cut short")
            }
        }

        assertTrue(cut.isFailure)
        assertEquals(emptyList<AccountEntity>(), db.accountDao.findAll())
    }

    /** What keeps two notifications of one payment, read together, from both adding it. */
    @Test
    fun twoBlocksAtOnceRunOneAfterTheOther() = runBlocking {
        val transaction = DatabaseTransaction(db, DataObserver())

        val found = List(2) { number ->
            async(Dispatchers.Default) {
                transaction.run {
                    val before = db.accountDao.findAll().size
                    // Time for the other one to come in between, if it could.
                    delay(200)
                    db.accountDao.save(AccountEntity(name = "Cash $number", currency = "EUR", color = 0))
                    before
                }
            }
        }.awaitAll()

        assertEquals(listOf(0, 1), found.sorted())
    }

    @Test
    fun aBlockCutShortLeavesNoneOfItsWritesInTheRepositoriesMemosEither() = runBlocking {
        val observer = DataObserver()
        // An account repository's memo, which has read the (empty) table once.
        val memo = fakeRepositoryMemoFactory(observer).createMemo<Account, AccountId>()
        memo.findAll(findAllOperation = { emptyList() }, sortMemo = { toList() })
        val cash = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Cash"),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val cut = runCatching {
            DatabaseTransaction(db, observer).run {
                memo.save(cash) {
                    db.accountDao.save(AccountEntity(name = "Cash", currency = "EUR", color = 0, id = it.id.value))
                }
                error("Cut short")
            }
        }

        assertTrue(cut.isFailure)
        assertEquals(emptyList<AccountEntity>(), db.accountDao.findAll())
        assertEquals(emptyMap<AccountId, Account>(), memo.items)
    }
}
