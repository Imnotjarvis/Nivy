package com.nivy.transaction

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.CardCharge
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * What the editor's transaction is paid with: the accounts there are to choose from, what each holds and
 * its cards, and the day a card charges it.
 */
class EditTransactionAccountsTest : EditTransactionViewModelFixture() {

    @Test
    fun `each account to choose has its cards, and a credit card account the one a new expense is paid with`() {
        // given
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        val withCards = listOf(
            AccountChoice(bank, cards = persistentListOf(visa)),
            AccountChoice(wallet),
            AccountChoice(dollars),
            AccountChoice(amexAccount, cards = persistentListOf(amex), ownCard = amex),
        )

        // then
        viewModel.runTest { accountChoices shouldBe withCards }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnSetTransactionType(TransactionType.TRANSFER))) {
            accountChoices shouldBe withCards.map { it.copy(ownCard = null) }
        }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnSetTransactionType(TransactionType.INCOME))) {
            accountChoices shouldBe listOf(bank, wallet, dollars, amexAccount).map { AccountChoice(it) }
        }
    }

    @Test
    fun `what the accounts hold is read once the page shows, which doesn't wait for it`() {
        // given
        val balances = CompletableDeferred<Map<AccountId, Double>>()
        coEvery { shownBalancesUseCase.shownBalances(any()) } coAnswers { balances.await() }

        // while it's read
        runComposeTest(
            present = { viewModel.uiState() },
            actions = { viewModel.start(newTransaction(TransactionType.EXPENSE, wallet)) },
        ) {
            loaded shouldBe true
            account shouldBe wallet
            accountChoices.map { it.balance } shouldBe listOf(null, null, null, null)
        }

        // once it is
        runComposeTest(
            present = { viewModel.uiState() },
            actions = { balances.complete(mapOf(bank.id to 160.0, wallet.id to 12.5, dollars.id to 0.0)) },
        ) {
            accountChoices.map { it.balance } shouldBe listOf(160.0, 12.5, 0.0, null)
        }
        coVerify(exactly = 1) {
            shownBalancesUseCase.shownBalances(listOf(bank, wallet, dollars, amexAccount))
        }
    }

    @Test
    fun `what the accounts hold is read again once a change moves money, not for one that doesn't`() {
        // given
        open(lunch())
        coVerify(exactly = 1) { shownBalancesUseCase.shownBalances(any()) }

        // when
        listOf(
            EditTransactionViewEvent.OnTitleChanged("D"),
            EditTransactionViewEvent.OnTitleChanged("Di"),
            EditTransactionViewEvent.OnDescriptionChanged("With friends"),
            EditTransactionViewEvent.OnCategoryChanged(null),
            EditTransactionViewEvent.OnLeftOutChanged(true),
        ).forEach(viewModel::onEvent)

        // then
        coVerify(exactly = 5) { transactionRepo.save(any()) }
        coVerify(exactly = 1) { shownBalancesUseCase.shownBalances(any()) }

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        // then
        coVerify(exactly = 2) { shownBalancesUseCase.shownBalances(any()) }
    }

    @Test
    fun `a new account is there to choose, with what it holds, and what it's paid with stays`() {
        // given
        val savings = account("Savings", Eur)
        coEvery { shownBalancesUseCase.shownBalances(match { savings in it }) } returns mapOf(savings.id to 500.0)
        coEvery { accountCreator.createAccount(any(), any()) } coAnswers {
            coEvery { accountRepository.findAll() } returns listOf(bank, wallet, dollars, amexAccount, savings)
            secondArg<suspend () -> Unit>().invoke()
        }
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        // when
        val new = CreateAccountData("Savings", currency = "EUR", color = Color.Blue, icon = null, balance = 500.0)
        viewModel.runTest(events = listOf(EditTransactionViewEvent.CreateAccount(new))) {
            // then
            accountChoices.map { it.account } shouldBe listOf(bank, wallet, dollars, amexAccount, savings)
            accountChoices.last().balance shouldBe 500.0
            account shouldBe wallet
        }
    }

    @Test
    fun `the account chosen brings its currency, and is remembered for the next new transaction`() {
        // given
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))

        // when
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(dollars, creditCard = null))) {
            // then
            account shouldBe dollars
            currency shouldBe "USD"
        }
        coVerify(exactly = 1) { appPreferences.setLastSelectedAccountId(dollars.id.value.toString()) }
    }

    @Test
    fun `a card's charge moves a month at a time, never to the day it's bought or before it`() {
        // given: bought on November 15th, the day the card charges
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))

        // then
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(bank, visa))) {
            charge shouldBe CardCharge(December15, canMoveEarlier = false)
        }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnMoveCharge(months = 1))) {
            charge shouldBe CardCharge(January15, canMoveEarlier = true)
        }
        viewModel.runTest(events = List(2) { EditTransactionViewEvent.OnMoveCharge(months = -1) }) {
            charge shouldBe CardCharge(December15, canMoveEarlier = false)
        }
    }

    @Test
    fun `a charge stays moved while its card does, and another card starts on its usual day`() {
        // given
        val gold = card("Gold", bank)
        coEvery { creditCardRepository.findAll() } returns listOf(visa, gold)
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnMoveCharge(months = 1))

        // then
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(bank, visa))) {
            charge?.day shouldBe January15
        }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(bank, gold))) {
            creditCard shouldBe gold
            charge?.day shouldBe December15
        }
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(bank, creditCard = null))) {
            charge shouldBe null
        }
    }

    @Test
    fun `a moved charge is saved with the transaction, which counts on that day`() {
        // given
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, visa))
        viewModel.onEvent(EditTransactionViewEvent.OnMoveCharge(months = 1))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        saved().metadata.chargeShift shouldBe 1
        saved().time shouldBe Instant.parse("2027-01-15T12:00:00Z")
    }

    @Test
    fun `a payment to come has its card, and no day it's charged yet`() {
        // given
        val planned = lunch().copy(account = bank.id, settled = false)
        open(planned.copy(metadata = planned.metadata.copy(creditCard = visa.id)))

        // then
        viewModel.runTest {
            creditCard shouldBe visa
            charge shouldBe null
        }
    }

    private fun open(transaction: Expense) {
        coEvery { transactionRepo.findById(transaction.id) } returns transaction
        viewModel.start(
            EditTransactionScreen(initialTransactionId = transaction.id.value, type = TransactionType.EXPENSE)
        )
    }

    private companion object {
        val December15: LocalDate = LocalDate.of(2026, 12, 15)
        val January15: LocalDate = LocalDate.of(2027, 1, 15)
    }
}
