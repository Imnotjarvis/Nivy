package com.nivy.data.db.dao.read

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.data.db.NivyRoomDatabase
import com.nivy.data.db.dao.TransfersMadeCases
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The database's transfers made in a period pass [TransfersMadeCases], as FakeTransactionDao's copy does. */
@RunWith(AndroidJUnit4::class)
class TransactionDaoTransfersMadeTest {
    private lateinit var db: NivyRoomDatabase

    @Before
    fun createDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NivyRoomDatabase::class.java).build()
        TransfersMadeCases.transactions.forEach { db.writeTransactionDao.save(it) }
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun aTransferIsMadeInAPeriodByWhenItWasMadeNotWhenTheCardChargesIt() = runBlocking {
        val made = db.transactionDao.findAllTransfersMadeBetween(
            startDate = TransfersMadeCases.From,
            endDate = TransfersMadeCases.To,
        )

        assertEquals(TransfersMadeCases.Made, made.map { it.id })
    }
}
