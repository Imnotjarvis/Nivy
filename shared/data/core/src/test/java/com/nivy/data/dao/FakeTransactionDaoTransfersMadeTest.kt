package com.nivy.data.dao

import com.nivy.data.db.dao.TransfersMadeCases
import com.nivy.data.db.dao.fake.FakeTransactionDao
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** FakeTransactionDao's transfers made in a period pass [TransfersMadeCases], as the database's query does. */
class FakeTransactionDaoTransfersMadeTest {
    @Test
    fun `a transfer is made in a period by when it was made, not when the card charges it`() = runTest {
        // given
        val dao = FakeTransactionDao().apply { saveMany(TransfersMadeCases.transactions) }

        // when
        val made = dao.findAllTransfersMadeBetween(startDate = TransfersMadeCases.From, endDate = TransfersMadeCases.To)

        // then
        made.map { it.id } shouldBe TransfersMadeCases.Made
    }
}
