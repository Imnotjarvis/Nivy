package com.nivy.data.db.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nivy.base.model.TransactionType
import com.nivy.data.db.NivyRoomDatabase
import com.nivy.data.db.entity.TransactionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/** A month and the balances are read right, and soon enough, among nine years of transactions. */
@RunWith(AndroidJUnit4::class)
class TransactionDaoLongHistoryTest {
    private lateinit var db: NivyRoomDatabase

    // Six a day. Of each ten, an income and a transfer to Cash, and eight expenses: 3.00 stay in Bank.
    private val history = List(20_000) {
        val (type, amount) = when (it % 10) {
            0 -> TransactionType.INCOME to 20.0
            1 -> TransactionType.TRANSFER to 5.0
            else -> TransactionType.EXPENSE to 1.5
        }
        TransactionEntity(
            accountId = BalanceCases.Bank.id,
            type = type,
            amount = amount,
            toAccountId = BalanceCases.Cash.id.takeIf { type == TransactionType.TRANSFER },
            dateTime = Instant.parse("2016-01-01T00:00:00Z") + Duration.ofHours(4L * it),
        )
    }

    @Before
    fun createDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NivyRoomDatabase::class.java).build()
        BalanceCases.accounts.forEach { db.accountDao.save(it) }
        db.transactionDao.saveMany(history)
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun aMonthAndTheBalancesOfTwentyThousandTransactionsAreReadInTime() = runBlocking {
        val dao = db.transactionDao

        val from = Instant.parse("2025-01-01T00:00:00Z")
        val to = Instant.parse("2025-01-31T23:59:59Z")
        val month = history.filter { it.dateTime!! in from..to }.reversed()
        val transfers = month.filter { it.type == TransactionType.TRANSFER }
        val incomes = month.filter { it.type == TransactionType.INCOME }
        assertEquals(month, inTime { dao.findAllBetween(from, to) })
        assertEquals(transfers, inTime { dao.findAllTransfersMadeBetween(from, to) })
        assertEquals(incomes, inTime { dao.findAllIncomesPaidForBetween(from, to) })

        val now = Instant.parse("2026-01-01T00:00:00Z")
        val bank = inTime { dao.balance(BalanceCases.Bank.id, Instant.EPOCH, now) }
        val cash = inTime { dao.balance(BalanceCases.Cash.id, Instant.EPOCH, now) }
        val changes = inTime { dao.balanceChanges(Instant.EPOCH, now) }
        assertEquals(6_000.0, bank, BalanceCases.Cents)
        assertEquals(10_000.0, cash, BalanceCases.Cents)
        assertEquals(bank + cash, changes.sumOf { it.amount }, BalanceCases.Cents)
    }

    // Each takes milliseconds on a computer, and 5 seconds are many times what a slow emulator needs:
    // only a query that reads the table again for each of its rows goes past them.
    private suspend fun <T> inTime(query: suspend () -> T): T {
        val (result, took) = measureTimedValue { query() }
        assertTrue("A query took $took", took < 5.seconds)
        return result
    }
}
