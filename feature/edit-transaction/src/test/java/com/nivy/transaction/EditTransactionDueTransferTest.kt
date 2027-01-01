package com.nivy.transaction

import arrow.core.None
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.ui.R
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * A planned transfer from euros to dollars on its own page, on a day 1 EUR = 2 USD: 100 EUR that were 110 USD
 * when it was planned.
 */
class EditTransactionDueTransferTest : EditTransactionViewModelFixture() {
    private val planned = lunch().let {
        Transfer(
            id = it.id,
            title = null,
            description = null,
            category = null,
            time = it.time,
            settled = false,
            metadata = it.metadata,
            fromAccount = bank.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(100.0), Eur),
            toAccount = dollars.id,
            toValue = PositiveValue(PositiveDouble.unsafe(110.0), Usd),
        )
    }
    private val saves = mutableListOf<Transaction>()

    @Test
    fun `it shows what arrives at the day's rate, with nothing changed yet`() {
        // when
        opened()

        // then
        viewModel.runTest {
            customExchangeRateState.exchangeRate shouldBe 2.0
            customExchangeRateState.convertedAmount shouldBe 200.0
            hasChanges shouldBe false
        }
        saves shouldBe emptyList()
    }

    @Test
    fun `paid, what it shows arrives`() {
        // given
        opened()

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        saves.last().settled shouldBe true
        saves.last().arrives() shouldBe 200.0
    }

    @Test
    fun `a rate typed on this opening wins over the day's`() {
        // given
        opened()

        // when
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(1.5))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        saves.last().settled shouldBe true
        saves.last().arrives() shouldBe 150.0
    }

    @Test
    fun `with no rate to be had, it stays due until one is typed`() {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        opened()

        // when: another amount leaves meanwhile, at the rate it was planned at
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(10.0))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        coVerify(exactly = 2) { toaster.show(R.string.msg_enter_exchange_rate) }
        verify(exactly = 2) { saveHaptics.ended(saved = false) }
        coVerify(exactly = 0) { dueTransactionsUseCase.pay(any(), any()) }
        saves.map { it.settled to it.arrives() }.distinct() shouldBe listOf(false to 11.0)

        // when
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(1.5))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        saves.last().settled shouldBe true
        saves.last().arrives() shouldBe 15.0
    }

    @Test
    fun `with no rate to be had, a copy waits for one too`() {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        opened()

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_enter_exchange_rate) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        verify(exactly = 0) { nav.backOrMain() }
        saves shouldBe emptyList()

        // when
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(1.5))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        saves.last().settled shouldBe true
        saves.last().arrives() shouldBe 150.0
    }

    @Test
    fun `one already made isn't copied one for one, reset with no rate left`() {
        // given
        opened(planned.copy(settled = true))
        coEvery { exchangeUseCase.convert(any(), any()) } returns None

        // when
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(null))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        verify(exactly = 0) { nav.backOrMain() }
        saves shouldBe emptyList()
    }

    @Test
    fun `with no rate left once it's reset, it stays due`() {
        // given
        opened()
        coEvery { exchangeUseCase.convert(any(), any()) } returns None

        // when
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(null))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        coVerify { toaster.show(R.string.msg_enter_exchange_rate) }
        coVerify(exactly = 0) { dueTransactionsUseCase.pay(any(), any()) }
        saves shouldBe emptyList()
    }

    @Test
    fun `between accounts in one currency by now, what leaves arrives, paid or only changed`() {
        // given: the dollar account is in euros after all, read as the repository does
        coEvery { accountRepository.findById(dollars.id) } returns dollars.copy(asset = Eur)
        coEvery { accountRepository.findAll() } returns persistentListOf(bank, dollars.copy(asset = Eur))
        with(TransactionMapper(accountRepository)) {
            opened(runBlocking { planned.toEntity().toDomain() }.getOrNull() as Transfer)
        }

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        saves.map { it.settled to it.arrives() }.distinct() shouldBe listOf(false to 100.0, true to 100.0)
    }

    @Test
    fun `changed and not paid, or copied, it's saved as it shows`() {
        // given
        opened()

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))

        // then
        saves.map { it.settled } shouldBe listOf(true, false)
        saves.map { it.arrives() } shouldBe listOf(200.0, 200.0)
    }

    @Test
    fun `a change made while its rate is being read stays`() {
        // given
        opened()
        val read = CompletableDeferred<Unit>()
        coEvery { exchangeUseCase.convert(any(), Usd) } coAnswers {
            read.await()
            firstArg<PositiveValue>().to(Usd, 2.0)
        }

        // when: the title's save waits for the rate
        viewModel.onEvent(EditTransactionViewEvent.UpdateExchangeRate(null))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        read.complete(Unit)

        // then
        saves.last().title?.value shouldBe "Savings"
        saves.last().metadata.leftOut shouldBe true
    }

    @Test
    fun `what's changed while it's being paid is saved with it`() {
        // given
        opened()
        val written = CompletableDeferred<Unit>()
        coEvery { dueTransactionsUseCase.pay(any(), any()) } coAnswers {
            written.await()
            paid(firstArg(), brings = secondArg())
        }

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        written.complete(Unit)

        // then: 30 EUR leave and 60 USD arrive
        saves.last() shouldBe paid(
            planned.copy(
                title = NotBlankTrimmedString.unsafe("Savings"),
                fromValue = PositiveValue(PositiveDouble.unsafe(30.0), Eur),
                metadata = planned.metadata.copy(leftOut = true),
            ),
            brings = PositiveDouble.unsafe(60.0),
        )
    }

    @Test
    fun `one already made keeps what arrived by it`() {
        // given
        opened(planned.copy(settled = true))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Savings"))

        // then
        saves.single().arrives() shouldBe 110.0
    }

    private fun opened(transfer: Transfer = planned) {
        coEvery { transactionRepo.save(capture(saves)) } returns Unit
        coEvery { dueTransactionsUseCase.pay(any(), any()) } answers { paid(firstArg(), brings = secondArg()) }
        open(transfer)
    }

    private fun paid(due: Transfer, brings: PositiveDouble) = due.copy(
        settled = true,
        toValue = due.toValue.copy(amount = brings),
        metadata = due.metadata.copy(paidForDateTime = due.time),
    )

    private fun Transaction.arrives() = (this as Transfer).toValue.amount.value
}
