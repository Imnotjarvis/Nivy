package com.nivy.wallet.ui.component

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/**
 * What the totals tiles count: the income and the expenses, and the transfers only where the totals
 * count them, those into the accounts as income and those out of them as expenses.
 */
class TileCountsTest {
    private val bank = previewAccount("Bank", Color.Blue, currency = "EUR", id = UUID(0, 1))
    private val cash = previewAccount("Cash", Color.Green, currency = "EUR", id = UUID(0, 2))
    private val savings = previewAccount("Savings", Color.Red, currency = "EUR", id = UUID(0, 3))

    // The pay and the rent on the bank, 300 from it to cash and 100 from savings to it.
    private val history = listOf(
        TransactionHistoryDateDivider(LocalDate.of(2026, 12, 5), income = 0.0, expenses = 0.0),
        entry(TransactionType.TRANSFER, bank, 300.0, to = cash),
        entry(TransactionType.TRANSFER, savings, 100.0, to = bank),
        TransactionHistoryDateDivider(LocalDate.of(2026, 12, 1), income = 2_500.0, expenses = 1_200.0),
        entry(TransactionType.EXPENSE, bank, 1_200.0),
        entry(TransactionType.INCOME, bank, 2_500.0),
    )

    @Test
    fun `with the transfers left out of the totals, only the income and the expenses count`() {
        // given
        val counted = emptySet<AccountId>()

        // when
        val counts = tileCounts(history, transfersCountedFor = counted)

        // then
        counts shouldBe (1 to 1)
    }

    @Test
    fun `counted, a transfer into the accounts is income and one out of them an expense`() {
        // given
        val counted = setOf(bank.id)

        // when
        val counts = tileCounts(history, transfersCountedFor = counted)

        // then: the pay and the 100 from savings in; the rent and the 300 to cash out
        counts shouldBe (2 to 2)
    }

    @Test
    fun `counted, a transfer between two of the accounts counts on both sides`() {
        // given
        val counted = setOf(bank.id, cash.id)

        // when
        val counts = tileCounts(history, transfersCountedFor = counted)

        // then: the 300 to cash is out of the bank and into cash, the 100 from savings into the bank
        counts shouldBe (3 to 2)
    }

    private fun tileCounts(history: List<TransactionHistoryItem>, transfersCountedFor: Set<AccountId>) =
        tileTransactions(history, transfersCountedFor).let { (income, expenses) -> income.size to expenses.size }

    private fun entry(type: TransactionType, account: Account, amount: Double, to: Account? = null) =
        TransactionHistoryEntry(previewTransaction(type = type, account = account, amount = amount, toAccount = to))
}
