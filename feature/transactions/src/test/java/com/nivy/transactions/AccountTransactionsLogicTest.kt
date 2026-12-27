package com.nivy.transactions

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class AccountTransactionsLogicTest {
    private val bank = previewAccount("Bank", Color.Gray)

    // It's November 15.
    private val octobers = due("2026-10-28T10:00:00Z")
    private val novembers = due("2026-11-10T10:00:00Z")
    private val upcoming = due("2026-11-20T10:00:00Z")

    private val logic = AccountTransactionsLogic(
        transactionRepository = mockk<TransactionRepository> {
            coEvery { findAllDueToBetweenByAccount(any(), any(), bank.id) } answers {
                listOf(octobers, novembers, upcoming).filter { it.time in firstArg<Instant>()..secondArg<Instant>() }
            }
        },
        currencyRepository = mockk(),
        transactionAmountsUseCase = mockk(),
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0)),
    )

    @Test
    fun `an account's page lists what's overdue since before its month, as Home does`() = runTest {
        // this month's page, next month's, and the month before's, by whose end only its own was due
        logic.overdue(bank, range("2026-11-01", "2026-11-30")) shouldBe listOf(octobers, novembers)
        logic.overdue(bank, range("2026-12-01", "2026-12-31")) shouldBe listOf(octobers, novembers)
        logic.overdue(bank, range("2026-10-01", "2026-10-31")) shouldBe listOf(octobers)
    }

    @Test
    fun `what's upcoming on an account's page is its month's own`() = runTest {
        logic.upcoming(bank, range("2026-11-01", "2026-11-30")) shouldBe listOf(upcoming)
        logic.upcoming(bank, range("2026-12-01", "2026-12-31")) shouldBe emptyList()
    }

    private fun range(from: String, to: String) =
        FromToTimeRange(from = Instant.parse("${from}T00:00:00Z"), to = Instant.parse("${to}T23:59:59Z"))

    private fun due(time: String) = previewTransaction(
        type = TransactionType.EXPENSE,
        account = bank,
        amount = 60.0,
        time = Instant.parse(time),
        settled = false,
    )
}
