package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Expense
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test

/**
 * The editor's page drawn anew while it's open, as once the app is unlocked or as Android recreates it: it has
 * what it had. Its view model is started again then, on the same screen.
 */
class EditTransactionDrawnAnewTest : EditTransactionViewModelFixture() {
    // The saved transaction as it's stored, null once it's gone.
    private var stored: Transaction? = null

    @Test
    fun `a new transaction keeps what was filled in`() {
        // given
        val screen = newTransaction(TransactionType.EXPENSE, wallet)
        fillIn(screen)

        // when
        shownOn(screen) {
            // then
            amount shouldBe 25.0
            initialTitle shouldBe "Lunch"
            category shouldBe food
            account shouldBe bank
            description shouldBe "At the office"
            loaded shouldBe true
        }
    }

    @Test
    fun `and is saved as it was filled in, once`() {
        // given
        val screen = newTransaction(TransactionType.EXPENSE, wallet)
        fillIn(screen)
        viewModel.start(screen)

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        val expense = saved()
        expense.title?.value shouldBe "Lunch"
        expense.category shouldBe food.id
        coVerify(exactly = 1) { transactionRepo.save(any()) }
    }

    @Test
    fun `another new transaction starts empty, though its screen reads the same`() {
        // given
        fillIn(newTransaction(TransactionType.EXPENSE, wallet))

        // when
        shownOn(newTransaction(TransactionType.EXPENSE, wallet)) {
            // then
            amount shouldBe 0.0
            initialTitle shouldBe null
            category shouldBe null
            account shouldBe wallet
            description shouldBe null
            loaded shouldBe true
        }
    }

    @Test
    fun `a saved one keeps a change that can't be saved yet`() {
        // given: turned into a transfer, with no account to go to yet
        val lunch = lunch()
        coEvery { transactionRepo.findById(lunch.id) } returns lunch
        val screen = EditTransactionScreen(initialTransactionId = lunch.id.value, type = TransactionType.EXPENSE)
        viewModel.start(screen)
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("To savings"))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))

        // when
        shownOn(screen) {
            // then
            transactionType shouldBe TransactionType.TRANSFER
            initialTitle shouldBe "To savings"
            amount shouldBe 25.0
            loaded shouldBe true
        }
    }

    @Test
    fun `nor does it take its own change, saved just before, for another's`() {
        // given: a slow phone, still saving the title
        val screen = openSaved()
        val written = CompletableDeferred<Unit>()
        coEvery { transactionRepo.save(any()) } coAnswers {
            written.await()
            stored = firstArg()
        }
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("To savings"))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))

        // when
        shownOn(screen, and = { written.complete(Unit) }) {
            // then
            transactionType shouldBe TransactionType.TRANSFER
            initialTitle shouldBe "To savings"
            loaded shouldBe true
        }
        stored?.title?.value shouldBe "To savings"
    }

    @Test
    fun `a saved one that another notification moved and named meanwhile shows it so, and the next change keeps it`() {
        // given: on a guessed account, without a title
        val screen = openSaved(lunch().copy(title = null, category = null))
        changeWhereStored { copy(account = bank.id, title = Bistro, category = food.id) }

        // when
        val change = { viewModel.onEvent(EditTransactionViewEvent.OnDescriptionChanged("With Anna")) }
        shownOn(screen, and = change) {
            // then
            account shouldBe bank
            initialTitle shouldBe "Bistro"
            category shouldBe food
            loaded shouldBe true
        }
        val expense = stored as Expense
        expense.account shouldBe bank.id
        expense.title shouldBe Bistro
        expense.category shouldBe food.id
        expense.description?.value shouldBe "With Anna"
    }

    @Test
    fun `its title, said once more as the page leaves the screen, isn't saved over what changed meanwhile`() {
        // given
        val screen = openSaved()
        changeWhereStored { copy(account = bank.id, title = Bistro) }

        // when: the page goes only once the app is back, to be unlocked
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Lunch"))
        shownOn(screen) {
            // then
            account shouldBe bank
            initialTitle shouldBe "Bistro"
        }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a title half typed stays over what changed meanwhile`() {
        // given
        val screen = openSaved()
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Lunch with "))
        changeWhereStored { copy(account = bank.id) }

        // when
        shownOn(screen) {
            // then
            account shouldBe bank
            initialTitle shouldBe "Lunch with "
        }
        coVerify(exactly = 1) { transactionRepo.save(any()) }
    }

    @Test
    fun `so does one that couldn't be saved yet, and it's saved then`() {
        // given: turned into a transfer, with no account to go to yet
        val screen = openSaved(lunch().copy(title = null))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("With Anna"))
        changeWhereStored { copy(account = bank.id, title = Bistro) }

        // when
        shownOn(screen) {
            // then
            transactionType shouldBe TransactionType.EXPENSE
            account shouldBe bank
            initialTitle shouldBe "With Anna"
        }
        (stored as Expense).account shouldBe bank.id
        stored?.title?.value shouldBe "With Anna"
    }

    @Test
    fun `one that's gone by then closes the editor, and isn't saved again`() {
        // given
        val screen = openSaved()
        stored = null

        // when: its notification's Undo took it
        viewModel.start(screen)
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Dinner"))

        // then
        verify(exactly = 1) { nav.backOrMain() }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `so does one that's gone before it opens`() {
        // given
        val screen = savedScreen(lunch())
        coEvery { transactionRepo.findById(any()) } returns null

        // when
        shownOn(screen) {
            // then
            loaded shouldBe false
        }
        verify(exactly = 1) { nav.backOrMain() }
    }

    @Test
    fun `one being deleted closes the editor once`() {
        // given: a slow phone
        val screen = openSaved()
        val deleted = CompletableDeferred<Unit>()
        coEvery { deleteWithUndo.transaction(any()) } coAnswers {
            deleted.await()
            stored = null
        }
        viewModel.onEvent(EditTransactionViewEvent.Delete)

        // when
        viewModel.start(screen)
        deleted.complete(Unit)

        // then
        verify(exactly = 1) { nav.backOrMain() }
    }

    @Test
    fun `one opened as the last one's changes were still being saved stays what it is, and so do they`() {
        // given: a slow phone, then the last one's moved by another notification
        openSaved()
        val written = CompletableDeferred<Unit>()
        coEvery { transactionRepo.save(any()) } coAnswers {
            written.await()
            stored = firstArg()
        }
        viewModel.onEvent(EditTransactionViewEvent.OnDescriptionChanged("With Anna"))
        viewModel.onEvent(EditTransactionViewEvent.OnLeftOutChanged(true))
        val dinner = lunch().copy(title = NotBlankTrimmedString.unsafe("Dinner"))
        coEvery { transactionRepo.findById(dinner.id) } returns dinner
        val screen = savedScreen(dinner).also(viewModel::start)
        written.complete(Unit)
        changeWhereStored { copy(account = bank.id) }

        // when
        shownOn(screen) {
            // then
            initialTitle shouldBe "Dinner"
            account shouldBe wallet
            leftOut shouldBe false
        }
        stored?.title?.value shouldBe "Lunch"
        stored?.description?.value shouldBe "With Anna"
        stored?.metadata?.leftOut shouldBe true
    }

    private fun openSaved(transaction: Expense = lunch()): EditTransactionScreen {
        stored = transaction
        coEvery { transactionRepo.findById(transaction.id) } answers { stored }
        coEvery { transactionRepo.save(any()) } answers { stored = firstArg() }
        return savedScreen(transaction).also(viewModel::start)
    }

    private fun savedScreen(transaction: Expense) =
        EditTransactionScreen(initialTransactionId = transaction.id.value, type = TransactionType.EXPENSE)

    // As the app does behind the editor, while it isn't on screen.
    private fun changeWhereStored(change: Expense.() -> Expense) {
        stored = (stored as Expense).change()
    }

    private fun fillIn(screen: EditTransactionScreen) {
        viewModel.start(screen)
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Lunch"))
        viewModel.onEvent(EditTransactionViewEvent.OnCategoryChanged(food))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, creditCard = null))
        viewModel.onEvent(EditTransactionViewEvent.OnDescriptionChanged("At the office"))
    }

    /** What the page shows as it's drawn on [screen], and starts its view model, then does what's [and] done. */
    private fun shownOn(
        screen: EditTransactionScreen,
        and: () -> Unit = {},
        verify: EditTransactionViewState.() -> Unit,
    ) = runComposeTest(
        present = { viewModel.uiState() },
        actions = {
            viewModel.start(screen)
            and()
        },
        verify = verify,
    )

    private companion object {
        val Bistro = NotBlankTrimmedString.unsafe("Bistro")
    }
}
