package com.nivy.transaction

import arrow.core.None
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.R
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** What's saved and said as a transaction is changed in the editor. */
class EditTransactionChangesTest : EditTransactionViewModelFixture() {

    @Test
    fun `each change of a saved transaction is saved as it's made, with those before it`() {
        // given
        val planned = lunch().copy(settled = false)
        val saves = mutableListOf<Transaction>()
        coEvery { transactionRepo.save(capture(saves)) } returns Unit
        open(planned)

        // when
        listOf(
            EditTransactionViewEvent.OnDueDateChanged(LocalDateTime.of(2026, 11, 21, 12, 0)),
            EditTransactionViewEvent.OnTitleChanged("Dinner "),
            EditTransactionViewEvent.OnDescriptionChanged("With Anna"),
            EditTransactionViewEvent.OnCategoryChanged(null),
            EditTransactionViewEvent.OnLeftOutChanged(true),
            EditTransactionViewEvent.OnAmountChanged(30.0),
            EditTransactionViewEvent.OnPayWithChanged(bank, visa),
        ).forEach(viewModel::onEvent)

        // then
        saves shouldBe listOf<Expense.() -> Expense>(
            { copy(time = Instant.parse("2026-11-21T12:00:00Z")) },
            { copy(title = NotBlankTrimmedString.unsafe("Dinner")) },
            { copy(description = NotBlankTrimmedString.unsafe("With Anna")) },
            { copy(category = null) },
            { copy(metadata = metadata.copy(leftOut = true)) },
            { copy(value = PositiveValue(PositiveDouble.unsafe(30.0), Eur)) },
            { copy(account = bank.id, metadata = metadata.copy(creditCard = visa.id)) },
        ).runningFold(planned) { before, change -> before.change() }.drop(1)
    }

    @Test
    fun `a new tag made on a payment still to pay leaves it on Pay, with nothing to save`() {
        // given
        open(lunch().copy(settled = false))

        // when
        viewModel.runTest(events = listOf(EditTransactionViewEvent.TagEvent.SaveTag("Trip"))) {
            // then
            hasChanges shouldBe false
        }
        coVerify(exactly = 1) { tagRepository.save(any()) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `an expense turned into a transfer says what it's missing at Save, not at each change`() {
        // given
        open(lunch())

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("T"))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("To"))

        // then
        verify { toaster wasNot Called }

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify(exactly = 1) { toaster.show(any<Int>()) }
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `and so does a transfer to another currency without a rate`() {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        open(transferTo(wallet))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(dollars))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))

        // then
        verify { toaster wasNot Called }

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify(exactly = 1) { toaster.show(any<Int>()) }
        coVerify(exactly = 1) { toaster.show(R.string.msg_enter_exchange_rate) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a transfer that misses its other account says so at Duplicate too`() {
        // given
        open(lunch())
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        coVerify(exactly = 1) { toaster.show(any<Int>()) }
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `filled in with a category that's gone since, it has none`() {
        // given
        val gone = UUID.randomUUID()
        coEvery { categoryRepository.findById(CategoryId(gone)) } returns null
        viewModel.start(
            EditTransactionScreen(
                initialTransactionId = null,
                type = TransactionType.EXPENSE,
                accountId = bank.id.value,
                categoryId = gone,
                amount = 2.2,
            )
        )

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        saved().category shouldBe null
        viewModel.runTest { category shouldBe null }
    }

    private fun transferTo(account: Account) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse("2026-11-10T12:00:00Z"),
        settled = true,
        metadata = lunch().metadata,
        fromAccount = bank.id,
        fromValue = PositiveValue(PositiveDouble.unsafe(100.0), Eur),
        toAccount = account.id,
        toValue = PositiveValue(PositiveDouble.unsafe(100.0), Eur),
    )
}
