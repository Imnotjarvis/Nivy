package com.nivy.onboarding

import android.database.sqlite.SQLiteFullException
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** What a new wallet starts with, on a phone that has [room] for so many rows. */
class StarterDataTest {
    private var room = 0
    private val kept = mutableListOf<String>()

    // Whether each change of accounts was announced inside the database transaction.
    private var inTransaction = false
    private val announced = mutableListOf<Boolean>()

    private val starterData = StarterData(
        categoryRepository = mockk { coEvery { save(any()) } answers { keep(firstArg<Category>().name) } },
        accountRepository = mockk { coEvery { save(any()) } answers { keep(firstArg<Account>().name) } },
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        resourceProvider = mockk { every { getString(any()) } answers { "Name ${firstArg<Int>()}" } },
        // As the database's: cut short, none of its writes stay.
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                val before = kept.toList()
                inTransaction = true
                return try {
                    block()
                } catch (e: SQLiteFullException) {
                    kept.clear()
                    kept += before
                    throw e
                } finally {
                    inTransaction = false
                }
            }
        },
        dataObserver = mockk<DataObserver> {
            coEvery { post(DataWriteEvent.AccountsChanged) } answers { announced += inTransaction }
        },
    )

    private fun keep(name: NotBlankTrimmedString) {
        if (kept.size == room) throw SQLiteFullException("database or disk is full")
        kept += name.value
    }

    @Test
    fun `starter accounts the phone has no room for are none of them there, to be made again`() = runTest {
        // given
        room = 1

        // when
        shouldThrow<SQLiteFullException> { starterData.preloadAccounts() }

        // then
        kept shouldBe emptyList()
        announced shouldBe emptyList()

        // when
        room = 100
        val accounts = starterData.preloadAccounts()

        // then
        kept shouldBe accounts.map { it.name.value }
        kept.size shouldBe 2
        announced shouldBe listOf(false)
    }

    @Test
    fun `starter categories the phone has no room for are none of them there, to be made again`() = runTest {
        // given
        room = 4

        // when
        shouldThrow<SQLiteFullException> { starterData.preloadCategories() }

        // then
        kept shouldBe emptyList()

        // when
        room = 100
        starterData.preloadCategories()

        // then
        kept.distinct() shouldBe kept
        kept.size shouldBe 10
    }
}
