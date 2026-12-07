package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.slot
import org.junit.Test

/** The editor's switch that leaves a transaction out of the statistics, and what's saved with it. */
class EditTransactionLeftOutTest : EditTransactionViewModelFixture() {

    @Test
    fun `a new transaction starts counted in the statistics`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        viewModel.runTest { leftOut shouldBe false }
    }

    @Test
    fun `a transaction left out of the statistics opens with its switch on`() {
        val deposit = leftOutLunch()
        coEvery { transactionRepo.findById(deposit.id) } returns deposit

        viewModel.start(EditTransactionScreen(initialTransactionId = deposit.id.value, type = TransactionType.EXPENSE))

        viewModel.runTest { leftOut shouldBe true }
    }

    @Test
    fun `the switch shows what it was turned to`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnLeftOutChanged(true))) { leftOut shouldBe true }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnLeftOutChanged(false))) { leftOut shouldBe false }
    }

    @Test
    fun `a new expense switched out of the statistics is saved left out`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        val expense = savedNew().shouldBeInstanceOf<Expense>()

        expense.metadata.leftOut shouldBe true
    }

    @Test
    fun `a new income switched out of the statistics is saved left out`() {
        viewModel.start(newTransaction(TransactionType.INCOME, bank))

        val income = savedNew().shouldBeInstanceOf<Income>()

        income.metadata.leftOut shouldBe true
    }

    @Test
    fun `a new transfer switched out of the statistics is saved left out`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(wallet))

        val transfer = savedNew().shouldBeInstanceOf<Transfer>()

        transfer.metadata.leftOut shouldBe true
    }

    @Test
    fun `a new transaction left as it is counts in the statistics`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        saved().metadata.leftOut shouldBe false
    }

    @Test
    fun `an edited transaction is saved left out as soon as it's switched, and counted again once switched back`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original
        val saves = mutableListOf<Transaction>()
        coEvery { transactionRepo.save(capture(saves)) } returns Unit

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(false))

        saves shouldBe listOf(
            original.copy(metadata = original.metadata.copy(leftOut = true)),
            original,
        )
    }

    @Test
    fun `a duplicate of a left-out transaction is left out too`() {
        val deposit = leftOutLunch()
        coEvery { transactionRepo.findById(deposit.id) } returns deposit

        viewModel.start(EditTransactionScreen(initialTransactionId = deposit.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        val copy = slot<Transaction>()
        coVerify { transactionRepo.save(capture(copy)) }
        copy.captured.id shouldNotBe deposit.id
        copy.captured.metadata.leftOut shouldBe true
    }

    private fun leftOutLunch() = lunch().let { it.copy(metadata = it.metadata.copy(leftOut = true)) }

    // Switched out of the statistics, given an amount and saved.
    private fun savedNew(): Transaction {
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))
        return saved()
    }
}
