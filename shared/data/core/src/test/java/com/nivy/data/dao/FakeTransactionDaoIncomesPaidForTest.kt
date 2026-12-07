package com.nivy.data.dao

import com.nivy.data.db.dao.IncomesPaidForCases
import com.nivy.data.db.dao.fake.FakeTransactionDao
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** FakeTransactionDao's incomes for a period pass [IncomesPaidForCases], as the database's query does. */
class FakeTransactionDaoIncomesPaidForTest {
    @Test
    fun `an income is for the period it was due in, or, never planned, the one it came in`() = runTest {
        // given
        val dao = FakeTransactionDao().apply { saveMany(IncomesPaidForCases.transactions) }

        // when
        val paidFor = dao.findAllIncomesPaidForBetween(
            startDate = IncomesPaidForCases.From,
            endDate = IncomesPaidForCases.To,
        )

        // then
        paidFor.map { it.id } shouldBe IncomesPaidForCases.PaidFor
    }
}
