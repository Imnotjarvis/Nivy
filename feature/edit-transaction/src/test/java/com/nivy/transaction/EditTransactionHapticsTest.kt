package com.nivy.transaction

import android.database.sqlite.SQLiteException
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Expense
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.R
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import org.junit.Test

/** When the phone clicks for the editor's saves: once for what a button saves, twice when it can't. */
class EditTransactionHapticsTest : EditTransactionViewModelFixture() {

    @Test
    fun `a transaction its button saves clicks once`() {
        // given
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        verify { saveHaptics wasNot Called }

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        clicksOnce(saved = true)
    }

    @Test
    fun `edits saved as they're made are silent, until Save`() {
        // given
        open(lunch())
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Dinner"))
        coVerify(atLeast = 1) { transactionRepo.save(any()) }
        verify { saveHaptics wasNot Called }

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        clicksOnce(saved = true)
    }

    @Test
    fun `a save refused for what's entered gives the two clicks, with its reason`() {
        // given: a transfer with no account to go to
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify { toaster.show(R.string.msg_select_account_to_transfer, any()) }
        clicksOnce(saved = false)
    }

    @Test
    fun `a save that fails gives the two clicks, and one made as things change is silent`() {
        // given
        coEvery { transactionRepo.save(any()) } throws IllegalStateException("disk full")
        open(lunch())
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))
        coVerify(exactly = 1) { toaster.show(R.string.msg_transaction_not_saved, any()) }
        verify { saveHaptics wasNot Called }

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify(exactly = 2) { toaster.show(R.string.msg_transaction_not_saved, any()) }
        clicksOnce(saved = false)
    }

    @Test
    fun `a planned payment paid clicks once, though it's paid and then saved`() {
        // given
        val planned = lunch().copy(settled = false)
        coEvery { dueTransactionsUseCase.pay(any()) } returns planned.copy(settled = true)
        open(planned)

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        verify { nav.back() }
        clicksOnce(saved = true)
    }

    @Test
    fun `a planned payment that can't be paid gives the two clicks`() {
        // given
        coEvery { dueTransactionsUseCase.pay(any()) } throws SQLiteException("database or disk is full")
        open(lunch().copy(settled = false))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        clicksOnce(saved = false)
    }

    @Test
    fun `a planned payment already paid leaves nothing to click for`() {
        // given
        coEvery { dueTransactionsUseCase.pay(any()) } returns null
        open(lunch().copy(settled = false))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a copy clicks once it's saved`() {
        // given
        open(lunch())

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        clicksOnce(saved = true)
    }

    @Test
    fun `a copy that can't be saved gives the two clicks`() {
        // given
        coEvery { transactionRepo.save(any()) } throws IllegalStateException("disk full")
        open(lunch())

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        clicksOnce(saved = false)
    }

    @Test
    fun `deleting a transaction is silent`() {
        // given
        open(lunch())

        // when
        viewModel.onEvent(EditTransactionViewEvent.Delete)

        // then
        verify { nav.back() }
        verify { saveHaptics wasNot Called }
    }

    private fun open(transaction: Expense) {
        coEvery { transactionRepo.findById(transaction.id) } returns transaction
        viewModel.start(
            EditTransactionScreen(initialTransactionId = transaction.id.value, type = TransactionType.EXPENSE)
        )
    }

    // One save, felt once: [saved], or refused.
    private fun clicksOnce(saved: Boolean) {
        verify(exactly = 1) { saveHaptics.ended(any()) }
        verify(exactly = 1) { saveHaptics.ended(saved) }
    }
}
