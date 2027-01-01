package com.nivy.data.db.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.data.db.NivyRoomDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The database's queries pass [TransactionQueriesCases], as FakeTransactionDao's copies of them do. */
@RunWith(AndroidJUnit4::class)
class TransactionDaoQueriesTest {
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
    fun eachQueryFindsWhatItsAskedForInItsOrder() = runBlocking {
        TransactionQueriesCases.cases.forEach { case ->
            db.transactionDao.deleteAll()
            db.transactionDao.saveMany(TransactionQueriesCases.transactions)

            assertEquals(case.query, case.answer, case.ask(db.transactionDao))
        }
    }
}
