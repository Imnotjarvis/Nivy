package com.nivy.data.db.dao.read

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.data.db.NivyRoomDatabase
import com.nivy.data.db.dao.BalanceCases
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** The database's balance passes [BalanceCases], as FakeTransactionDao's copy of it does. */
@RunWith(AndroidJUnit4::class)
class TransactionDaoBalanceTest {
    private lateinit var db: NivyRoomDatabase

    @Before
    fun createDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NivyRoomDatabase::class.java).build()
        BalanceCases.accounts.forEach { db.writeAccountDao.save(it) }
        BalanceCases.transactions.forEach { db.writeTransactionDao.save(it) }
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun eachAccountsTransactionsAddUpAsWhenReadOneByOne() = runBlocking {
        BalanceCases.cases.forEach {
            val balance = db.transactionDao.balance(it.account, it.start, it.end)
            assertEquals(it.description, it.balance, balance, BalanceCases.Cents)
        }
    }

    @Test
    fun whatMovedEachAccountOldestFirstAddsUpToItsBalance() = runBlocking {
        BalanceCases.cases.forEach { case ->
            val changes = db.transactionDao.balanceChanges(case.start, case.end)
            val balance = changes.filter { it.accountId == case.account }.sumOf { it.amount }
            assertEquals(case.description, case.balance, balance, BalanceCases.Cents)
            assertEquals(changes.sortedBy { it.time }.map { it.time }, changes.map { it.time })
        }
    }

    @Test
    fun theFirstPaidTransactionIsTheEarliestWithADate() = runBlocking {
        assertEquals(BalanceCases.firstPaid, db.transactionDao.findFirstDateTime())
    }

    @Test
    fun anAccountHasTransactionsWithOnePlannedFromItOrATransferToIt() = runBlocking {
        assertEquals(true, db.transactionDao.hasTransactionsOf(BalanceCases.Card.id))
        assertEquals(false, db.transactionDao.hasTransactionsOf(UUID.randomUUID()))

        db.writeTransactionDao.deleteAll()
        BalanceCases.transactions.filter { it.dateTime == null }.forEach { db.writeTransactionDao.save(it) }
        assertEquals(true, db.transactionDao.hasTransactionsOf(BalanceCases.Bank.id))
        assertEquals(false, db.transactionDao.hasTransactionsOf(BalanceCases.Card.id))
    }
}
