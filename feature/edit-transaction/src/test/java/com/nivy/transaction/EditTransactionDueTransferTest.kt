package com.nivy.transaction

import arrow.core.None
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import kotlinx.coroutines.CompletableDeferred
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
    fun `with no rate to be had, what was planned arrives`() {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        opened()

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        // then
        saves.last().arrives() shouldBe 110.0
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
        // As Home's Pay does it: at the day's rate, when there's one.
        coEvery { dueTransactionsUseCase.pay(any()) } coAnswers {
            val due = firstArg<Transfer>()
            due.copy(
                settled = true,
                toValue = exchangeUseCase.convert(due.fromValue, Usd).getOrNull() ?: due.toValue,
                metadata = due.metadata.copy(paidForDateTime = due.time),
            )
        }
        open(transfer)
    }

    private fun Transaction.arrives() = (this as Transfer).toValue.amount.value
}
