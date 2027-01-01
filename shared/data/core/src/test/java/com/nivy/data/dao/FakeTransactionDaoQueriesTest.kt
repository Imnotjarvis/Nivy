package com.nivy.data.dao

import com.nivy.data.db.dao.TransactionQueriesCases
import com.nivy.data.db.dao.fake.FakeTransactionDao
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** FakeTransactionDao's queries pass [TransactionQueriesCases], as the database's do. */
class FakeTransactionDaoQueriesTest {
    @Test
    fun `each query finds what it's asked for, in its order`() = runTest {
        TransactionQueriesCases.cases.forEach { case ->
            val dao = FakeTransactionDao().apply { saveMany(TransactionQueriesCases.transactions) }

            withClue(case.query) { case.ask(dao) shouldBe case.answer }
        }
    }
}
