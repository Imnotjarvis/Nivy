package com.nivy.transaction

import android.database.sqlite.SQLiteException
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.ui.edit.core.CardCharge
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditTransactionViewModelTest : EditTransactionViewModelFixture() {

    @Test
    fun `a new expense saves what was entered, then closes`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.OnCategoryChanged(food))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Lunch "))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.account shouldBe wallet.id
        expense.value shouldBe PositiveValue(PositiveDouble.unsafe(25.0), Eur)
        expense.category shouldBe food.id
        expense.title?.value shouldBe "Lunch"
        expense.time shouldBe FixedTime.utcNow()
        expense.settled shouldBe true
        verify { nav.backOrMain() }
    }

    @Test
    fun `a transfer to another currency receives the converted amount`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(dollars))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val transfer = saved().shouldBeInstanceOf<Transfer>()
        transfer.fromAccount shouldBe bank.id
        transfer.fromValue shouldBe PositiveValue(PositiveDouble.unsafe(100.0), Eur)
        transfer.toAccount shouldBe dollars.id
        transfer.toValue shouldBe PositiveValue(PositiveDouble.unsafe(200.0), Usd)
    }

    @Test
    fun `a transfer saved while its rate is still being read receives the converted amount`() {
        // given
        val read = CompletableDeferred<Unit>()
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), Usd) } coAnswers {
            read.await()
            firstArg<PositiveValue>().to(Usd, 2.0)
        }
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(dollars))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))
        read.complete(Unit)

        // then
        val transfer = saved().shouldBeInstanceOf<Transfer>()
        transfer.fromValue shouldBe PositiveValue(PositiveDouble.unsafe(100.0), Eur)
        transfer.toValue shouldBe PositiveValue(PositiveDouble.unsafe(200.0), Usd)
        verify(exactly = 1) { nav.backOrMain() }
    }

    @Test
    fun `a transfer opened on its destination receives the converted amount`() {
        // What an investment page's "Add transfer" opens: the destination is set, the source isn't.
        viewModel.start(
            EditTransactionScreen(
                initialTransactionId = null,
                type = TransactionType.TRANSFER,
                toAccountId = dollars.id.value,
            )
        )
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val transfer = saved().shouldBeInstanceOf<Transfer>()
        transfer.fromAccount shouldBe bank.id
        transfer.fromValue shouldBe PositiveValue(PositiveDouble.unsafe(100.0), Eur)
        transfer.toAccount shouldBe dollars.id
        transfer.toValue shouldBe PositiveValue(PositiveDouble.unsafe(200.0), Usd)
    }

    @Test
    fun `a new transaction filled in from a quick add saves as it was filled in`() {
        viewModel.start(
            EditTransactionScreen(
                initialTransactionId = null,
                type = TransactionType.EXPENSE,
                accountId = bank.id.value,
                categoryId = food.id.value,
                title = "Metro",
                amount = 2.2,
                creditCardId = visa.id.value,
            )
        )
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.account shouldBe bank.id
        expense.value shouldBe PositiveValue(PositiveDouble.unsafe(2.2), Eur)
        expense.category shouldBe food.id
        expense.title?.value shouldBe "Metro"
        expense.metadata.creditCard shouldBe visa.id
    }

    @Test
    fun `a notification's payment saves at its time, and the notification is then that transaction`() {
        // when
        viewModel.start(paymentOf(notification))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(12.5))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.time shouldBe Instant.parse("2026-11-08T18:20:00Z")
        coVerifyOrder {
            paymentNotificationActions.addedAs(notification, expense.id, any())
            transactionRepo.save(expense)
            nav.backOrMain()
        }
        coVerify(exactly = 1) { paymentNotificationActions.addedAs(any(), any(), any()) }
    }

    @Test
    fun `a notification's payment that can't be kept as that transaction stays open, to be saved again as it`() {
        // given: its transaction, saved in the same database transaction, isn't kept either
        coEvery { paymentNotificationActions.addedAs(any(), any(), any()) } coAnswers {
            thirdArg<suspend () -> Unit>()()
            throw SQLiteException("disk is full")
        }
        viewModel.start(paymentOf(notification))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(12.5))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify { toaster.show(R.string.msg_transaction_not_saved) }
        verify(exactly = 0) { nav.backOrMain() }

        // when
        coEvery { paymentNotificationActions.addedAs(any(), any(), any()) } coAnswers {
            thirdArg<suspend () -> Unit>()()
        }
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        val saves = mutableListOf<Transaction>()
        coVerify(exactly = 2) { transactionRepo.save(capture(saves)) }
        saves.distinctBy { it.id }.size shouldBe 1
        verify(exactly = 1) { nav.backOrMain() }
    }

    @Test
    fun `a transaction that isn't a notification's payment says nothing of one`() {
        // given: the editor's view model is the activity's, the last one opened was one
        viewModel.start(paymentOf(notification))

        // when
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        saved().time shouldBe FixedTime.utcNow()
        coVerify(exactly = 0) { paymentNotificationActions.addedAs(any(), any(), any()) }
    }

    private val notification = UUID.randomUUID()

    // As the notification without an amount fills it in.
    private fun paymentOf(notification: UUID) = EditTransactionScreen(
        initialTransactionId = null,
        type = TransactionType.EXPENSE,
        accountId = bank.id.value,
        title = "Trenitalia",
        time = Instant.parse("2026-11-08T18:20:00Z"),
        paymentNotificationId = notification,
    )

    @Test
    fun `a transfer to another currency filled in with its amount receives it converted`() {
        viewModel.start(transferFilledIn(to = dollars))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        saved().shouldBeInstanceOf<Transfer>().toValue shouldBe PositiveValue(PositiveDouble.unsafe(200.0), Usd)
    }

    @Test
    fun `a transfer in one currency filled in with its amount receives it as it is`() {
        viewModel.start(transferFilledIn(to = wallet))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        saved().shouldBeInstanceOf<Transfer>().toValue shouldBe PositiveValue(PositiveDouble.unsafe(100.0), Eur)
    }

    // A transfer of 100 euros from the bank, as a quick add fills it in.
    private fun transferFilledIn(to: Account) = EditTransactionScreen(
        initialTransactionId = null,
        type = TransactionType.TRANSFER,
        accountId = bank.id.value,
        toAccountId = to.id.value,
        amount = 100.0,
    )

    @Test
    fun `a transfer to the same account isn't saved, and says why`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(bank))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify { toaster.show(R.string.msg_source_account_destination_account_same_for_transfer) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a transfer without a destination isn't saved, and says why`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify { toaster.show(R.string.msg_select_account_to_transfer) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `nothing is saved without an amount`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify(exactly = 0) { transactionRepo.save(any()) }
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `an edited transaction is saved over the original as it changes`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        saved() shouldBe original.copy(value = PositiveValue(PositiveDouble.unsafe(30.0), Eur))
        // Still open: each change is saved as it's made.
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `edits saved as they're made land in order, so the last one stays`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original
        // The first save is slow: the second change is saved while it's still being written.
        val firstSave = CompletableDeferred<Unit>()
        var saves = 0
        val landed = mutableListOf<Double>()
        coEvery { transactionRepo.save(any()) } coAnswers {
            val amount = (firstArg<Transaction>() as Expense).value.amount.value
            if (saves++ == 0) firstSave.await()
            landed += amount
        }

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(35.0))
        firstSave.complete(Unit)

        landed.last() shouldBe 35.0
    }

    @Test
    fun `a save that fails says so, and the screen stays open with what was entered`() {
        coEvery { transactionRepo.save(any()) } throws IllegalStateException("disk full")

        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify { toaster.show(R.string.msg_transaction_not_saved) }
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `a loan's transaction with no rate to the loan's currency isn't saved, and says why`() {
        val payment = lunch().run { copy(metadata = metadata.copy(loanId = UUID.randomUUID())) }
        coEvery { transactionRepo.findById(payment.id) } returns payment
        coEvery { loanTransactionsUseCase.updateFromTransaction(any()) } throws NoLoanExchangeRate(listOf(Usd))

        viewModel.start(EditTransactionScreen(initialTransactionId = payment.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        coVerify(exactly = 0) { transactionRepo.save(any()) }
        coVerify { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
    }

    @Test
    fun `a loan's transaction and its loan are saved in one database transaction`() {
        val payment = lunch().run { copy(metadata = metadata.copy(loanId = UUID.randomUUID())) }
        coEvery { transactionRepo.findById(payment.id) } returns payment
        coEvery { loanTransactionsUseCase.updateFromTransaction(any()) } answers { writes += inTransaction }
        coEvery { transactionRepo.save(any()) } answers { writes += inTransaction }

        viewModel.start(EditTransactionScreen(initialTransactionId = payment.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        writes shouldBe listOf(true, true)
    }

    @Test
    fun `a duplicate and its tags are saved in one database transaction`() {
        val original = lunch()
        val work = Tag(
            id = TagId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("work"),
            creationTimestamp = Instant.EPOCH,
        )
        coEvery { transactionRepo.findById(original.id) } returns original
        coEvery { tagRepository.findByAssociatedId(AssociationId(original.id.value)) } returns listOf(work)
        coEvery { tagRepository.findByIds(listOf(work.id)) } returns listOf(work)
        coEvery { transactionRepo.save(any()) } answers { writes += inTransaction }
        coEvery { tagRepository.associateTagToEntity(any(), work.id) } answers { writes += inTransaction }

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        writes shouldBe listOf(true, true)
    }

    @Test
    fun `a new transaction's tags are linked once it's saved, in the same database transaction`() {
        val work = Tag(
            id = TagId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("work"),
            creationTimestamp = Instant.EPOCH,
        )
        coEvery { tagRepository.findByIds(listOf(work.id)) } returns listOf(work)
        coEvery { transactionRepo.save(any()) } answers { writes += inTransaction }
        coEvery { tagRepository.associateTagToEntity(any(), work.id) } answers { writes += inTransaction }

        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.TagEvent.OnTagSelect(work))

        // Nothing is written while it's a draft: closed without saving, it leaves nothing behind.
        writes shouldBe emptyList()

        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        writes shouldBe listOf(true, true)
        val savedAs = AssociationId(saved().id.value)
        coVerify { tagRepository.associateTagToEntity(savedAs, work.id) }
    }

    @Test
    fun `a transaction that isn't a valid one any more isn't closed as if saved`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        // Its account is gone, deleted meanwhile.
        coEvery { accountRepository.findById(wallet.id) } returns null
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify(exactly = 0) { transactionRepo.save(any()) }
        coVerify { toaster.show(R.string.msg_transaction_not_saved) }
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `Duplicate tapped twice adds one copy and goes back once`() {
        val original = lunch()
        val written = CompletableDeferred<Unit>()
        coEvery { transactionRepo.findById(original.id) } returns original
        coEvery { transactionRepo.save(any()) } coAnswers { written.await() }

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        repeat(2) { viewModel.onEvent(EditTransactionViewEvent.Duplicate) }
        written.complete(Unit)

        coVerify(exactly = 1) { transactionRepo.save(any()) }
        verify(exactly = 1) { nav.backOrMain() }
    }

    @Test
    fun `a duplicate that fails says so, and the screen stays on the original`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original
        coEvery { transactionRepo.save(any()) } throws IllegalStateException("disk full")

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        coVerify { toaster.show(R.string.msg_transaction_not_saved) }
        verify(exactly = 0) { nav.backOrMain() }
        undoOffers.current.value shouldBe null
    }

    @Test
    fun `a duplicate is told with Undo as the screen closes, which takes the copy away alone`() {
        // given: a payment still to pay
        val planned = lunch().copy(settled = false)
        var told: Undoable? = null
        every { nav.backOrMain() } answers { told = undoOffers.current.value?.done }
        open(planned)

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then: the copy is paid now
        val copy = saved()
        copy shouldBe planned.copy(id = copy.id, time = FixedTime.utcNow(), settled = true)
        told shouldBe Undoable.Added(copy)

        // when
        runBlocking { undoOffers.accept(undoOffers.current.value!!) }

        // then
        copy.id shouldNotBe planned.id
        coVerify(exactly = 1) { transactionRepo.deleteById(any()) }
        coVerify { transactionRepo.deleteById(copy.id) }
    }

    @Test
    fun `a planned payment the database refuses to pay says so, and the screen stays open`() {
        val planned = lunch().copy(settled = false)
        coEvery { transactionRepo.findById(planned.id) } returns planned
        coEvery { dueTransactionsUseCase.pay(any()) } throws SQLiteException("database or disk is full")

        viewModel.start(EditTransactionScreen(initialTransactionId = planned.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        coVerify { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 0) { nav.backOrMain() }
    }

    @Test
    fun `the categories used most are the transaction type's`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.runTest { mostUsedCategories shouldBe listOf(food) }

        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnSetTransactionType(TransactionType.INCOME))) {
            mostUsedCategories shouldBe listOf(salary)
        }
    }

    @Test
    fun `a saved, paid transaction can be repeated as a planned payment`() {
        val paid = lunch()
        coEvery { transactionRepo.findById(paid.id) } returns paid

        viewModel.start(EditTransactionScreen(initialTransactionId = paid.id.value, type = TransactionType.EXPENSE))

        viewModel.runTest { repeatable shouldBe true }
    }

    @Test
    fun `a payment to come can't be repeated`() = assertNotRepeatable(lunch().copy(settled = false))

    @Test
    fun `a transaction a plan already has can't be repeated`() =
        assertNotRepeatable(lunch().let { it.copy(metadata = it.metadata.copy(recurringRuleId = UUID.randomUUID())) })

    @Test
    fun `a loan's transaction can't be repeated`() =
        assertNotRepeatable(lunch().let { it.copy(metadata = it.metadata.copy(loanId = UUID.randomUUID())) })

    @Test
    fun `a new transaction can't be repeated`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        viewModel.runTest { repeatable shouldBe false }
    }

    private fun assertNotRepeatable(transaction: Expense) {
        coEvery { transactionRepo.findById(transaction.id) } returns transaction

        viewModel.start(
            EditTransactionScreen(initialTransactionId = transaction.id.value, type = TransactionType.EXPENSE)
        )

        viewModel.runTest { repeatable shouldBe false }
    }

    @Test
    fun `Save on a planned payment's change turns the button back into Pay`() {
        val planned = lunch().copy(settled = false)
        coEvery { transactionRepo.findById(planned.id) } returns planned

        viewModel.start(EditTransactionScreen(initialTransactionId = planned.id.value, type = TransactionType.EXPENSE))
        viewModel.runTest(
            events = listOf(
                EditTransactionViewEvent.OnAmountChanged(30.0),
                EditTransactionViewEvent.Save(closeScreen = false),
            )
        ) {
            hasChanges shouldBe false
        }
    }

    @Test
    fun `Save on a planned payment's change that can't be saved leaves it on Save, and disabled`() {
        val planned = lunch().copy(settled = false)
        coEvery { transactionRepo.findById(planned.id) } returns planned

        viewModel.start(EditTransactionScreen(initialTransactionId = planned.id.value, type = TransactionType.EXPENSE))
        viewModel.runTest(
            events = listOf(
                EditTransactionViewEvent.OnAmountChanged(0.0),
                EditTransactionViewEvent.Save(closeScreen = false),
            )
        ) {
            hasChanges shouldBe true
            canSave shouldBe false
        }
    }

    @Test
    fun `Add and Save are enabled once there's an amount`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnAmountChanged(25.0))) {
            canSave shouldBe true
        }
    }

    @Test
    fun `Add is disabled without an amount`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        viewModel.runTest {
            canSave shouldBe false
        }
    }

    @Test
    fun `the editor is loaded once its transaction is shown`() {
        runComposeTest(
            present = { viewModel.uiState() },
            actions = { viewModel.start(newTransaction(TransactionType.EXPENSE, wallet)) },
        ) {
            loaded shouldBe true
        }
    }

    @Test
    fun `opened again, the editor isn't loaded until the next transaction is shown`() {
        // given: the view model is the same one each time the editor opens, still holding the last transaction
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        val accounts = CompletableDeferred<Unit>()
        coEvery { accountRepository.findAll() } coAnswers {
            accounts.await()
            persistentListOf(bank, wallet, dollars, amexAccount)
        }

        // then: neither before the next one is asked for
        viewModel.runTest { loaded shouldBe false }
        // nor while it's read
        runComposeTest(
            present = { viewModel.uiState() },
            actions = { viewModel.start(newTransaction(TransactionType.TRANSFER, bank)) },
        ) {
            loaded shouldBe false
        }
    }

    @Test
    fun `an expense paid with a card counts on the day the card charges it`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.account shouldBe bank.id
        expense.metadata.creditCard shouldBe visa.id
        expense.metadata.purchaseDateTime shouldBe FixedTime.utcNow()
        // Bought on November 15th, in the statement that closes on the 30th, charged on December 15th.
        expense.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
    }

    @Test
    fun `an expense on an account with a card is paid from the account unless the card is chosen`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.metadata.creditCard shouldBe null
        expense.time shouldBe FixedTime.utcNow()
    }

    @Test
    fun `a new expense on a credit card account is paid with its card`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, amexAccount))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        saved().metadata.creditCard shouldBe amex.id
    }

    @Test
    fun `another account doesn't take the card of the one it replaces`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(wallet, creditCard = null))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.account shouldBe wallet.id
        expense.metadata.creditCard shouldBe null
        expense.time shouldBe FixedTime.utcNow()
    }

    @Test
    fun `choosing the same card or type again keeps the card`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        saved().metadata.creditCard shouldBe visa.id
    }

    @Test
    fun `a transfer can be paid with its account's card, and shows when the card charges it`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))

        viewModel.runTest(
            events = listOf(
                EditTransactionViewEvent.OnToAccountChanged(wallet),
                EditTransactionViewEvent.OnPayWithChanged(bank, visa),
            )
        ) {
            accountChoices.single { it.account == bank }.cards shouldBe listOf(visa)
            creditCard shouldBe visa
            // A month earlier it would be charged on the day it's made.
            charge shouldBe CardCharge(LocalDate.of(2026, 12, 15), canMoveEarlier = false)
        }
    }

    @Test
    fun `a transfer paid with a card leaves its account on the day the card charges it`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val transfer = saved().shouldBeInstanceOf<Transfer>()
        transfer.metadata.creditCard shouldBe visa.id
        transfer.metadata.purchaseDateTime shouldBe FixedTime.utcNow()
        transfer.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
    }

    @Test
    fun `an edited transfer whose card was removed still arrives when it was made and leaves when charged`() {
        val transfer = onRemovedCard()

        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Holidays"))

        saved() shouldBe transfer.copy(title = NotBlankTrimmedString.unsafe("Holidays"))
    }

    @Test
    fun `a transfer whose card was removed leaves and arrives on the date it's moved to`() {
        val transfer = onRemovedCard()
        every { dateTimePicker.pickDate(any<Instant>(), any()) } answers {
            secondArg<(LocalDate) -> Unit>()(LocalDate.of(2026, 11, 12))
        }

        viewModel.onEvent(EditTransactionViewEvent.OnChangeDate)

        saved() shouldBe transfer.copy(
            time = Instant.parse("2026-11-12T12:00:00Z"),
            metadata = transfer.metadata.copy(purchaseDateTime = null),
        )
    }

    @Test
    fun `a duplicate of a transfer whose card was removed is made now, on both its accounts`() {
        onRemovedCard()

        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        saved().time shouldBe FixedTime.utcNow()
        saved().metadata.purchaseDateTime shouldBe null
    }

    // The editor, opened on a transfer made on November 10th with a card that's gone, charged on the 15th of
    // December.
    private fun onRemovedCard(): Transfer {
        val lunch = lunch()
        val transfer = Transfer(
            id = lunch.id,
            title = null,
            description = null,
            category = null,
            time = Instant.parse("2026-12-15T12:00:00Z"),
            settled = true,
            metadata = lunch.metadata.copy(purchaseDateTime = Instant.parse("2026-11-10T12:00:00Z")),
            fromAccount = bank.id,
            fromValue = lunch.value,
            toAccount = wallet.id,
            toValue = lunch.value,
        )
        coEvery { transactionRepo.findById(transfer.id) } returns transfer
        viewModel.start(EditTransactionScreen(initialTransactionId = lunch.id.value, type = TransactionType.TRANSFER))
        return transfer
    }

    @Test
    fun `deleted, it isn't saved again as its title leaves the screen`() {
        // given
        val lunch = lunch()
        open(lunch)

        // when: the title's field says its text once more as the editor closes, after a change still on its way
        viewModel.onEvent(EditTransactionViewEvent.Delete)
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Lunch"))

        // then
        coVerify(exactly = 1) { deleteWithUndo.transaction(lunch.id) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a change still being saved is saved before Delete, not after it`() {
        // given: a slow phone
        val lunch = lunch()
        val written = CompletableDeferred<Unit>()
        coEvery { transactionRepo.save(any()) } coAnswers { written.await() }
        open(lunch)
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Dinner"))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Delete)

        // then
        coVerify(exactly = 0) { deleteWithUndo.transaction(any()) }

        // when
        written.complete(Unit)

        // then
        coVerifyOrder {
            transactionRepo.save(any())
            deleteWithUndo.transaction(lunch.id)
        }
    }

    @Test
    fun `income isn't paid with a card`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, amexAccount))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.INCOME))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val income = saved().shouldBeInstanceOf<Income>()
        income.metadata.creditCard shouldBe null
        income.time shouldBe FixedTime.utcNow()
    }
}
