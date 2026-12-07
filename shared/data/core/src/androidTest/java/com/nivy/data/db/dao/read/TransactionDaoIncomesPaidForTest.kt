package com.nivy.data.db.dao.read

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.data.db.NivyRoomDatabase
import com.nivy.data.db.dao.IncomesPaidForCases
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The database's incomes for a period pass [IncomesPaidForCases], as FakeTransactionDao's copy does. */
@RunWith(AndroidJUnit4::class)
class TransactionDaoIncomesPaidForTest {
    private lateinit var db: NivyRoomDatabase

    @Before
    fun createDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NivyRoomDatabase::class.java).build()
        IncomesPaidForCases.transactions.forEach { db.writeTransactionDao.save(it) }
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun anIncomeIsForThePeriodItWasDueInOrNeverPlannedTheOneItCameIn() = runBlocking {
        val paidFor = db.transactionDao.findAllIncomesPaidForBetween(
            startDate = IncomesPaidForCases.From,
            endDate = IncomesPaidForCases.To,
        )

        assertEquals(IncomesPaidForCases.PaidFor, paidFor.map { it.id })
    }
}
