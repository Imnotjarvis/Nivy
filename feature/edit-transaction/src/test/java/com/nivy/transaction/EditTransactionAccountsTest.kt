package com.nivy.transaction

import android.database.sqlite.SQLiteFullException
import androidx.compose.ui.graphics.Color
import arrow.core.None
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Transaction
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.CardCharge
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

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
    fun `a transfer to its own account isn't saved, though it's archived since, and says why`() {
        // given
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(bank.copy(archived = true)))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify { toaster.show(R.string.msg_source_account_destination_account_same_for_transfer) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a transfer without a rate isn't saved, and asks for one once it has an amount`() {
        // given
        coEvery { exchangeUseCase.convert(any(), any()) } returns None
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(dollars))

        // when
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify(exactly = 0) { toaster.show(R.string.msg_enter_exchange_rate) }

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_enter_exchange_rate) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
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
    fun `the account a saved transaction moves to is remembered too, once it's saved`() {
        // given: the phone can't write it at first
        coEvery { transactionRepo.save(any()) } throws SQLiteFullException()
        open(lunch())

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, creditCard = null))

        // then
        coVerify(exactly = 0) { appPreferences.setLastSelectedAccountId(any()) }

        // when
        coEvery { transactionRepo.save(any()) } returns Unit
        viewModel.onEvent(EditTransactionViewEvent.OnTitleChanged("Dinner"))

        // then
        coVerify(exactly = 1) { appPreferences.setLastSelectedAccountId(bank.id.value.toString()) }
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
    fun `an edited purchase keeps the day it's charged, and shows it, though its card's days are others now`() {
        // given
        val purchase = openCharged()
        viewModel.runTest { charge shouldBe CardCharge(November5, canMoveEarlier = false) }

        // when
        val events = listOf(
            EditTransactionViewEvent.OnTitleChanged("Dinner"),
            EditTransactionViewEvent.OnAmountChanged(30.0),
            EditTransactionViewEvent.OnDescriptionChanged("With friends"),
            EditTransactionViewEvent.OnCategoryChanged(null),
            EditTransactionViewEvent.OnLeftOutChanged(true),
            // The same again changes neither.
            EditTransactionViewEvent.OnPayWithChanged(bank, visa.closingOn25()),
            EditTransactionViewEvent.OnSetTransactionType(TransactionType.EXPENSE),
        )
        viewModel.runTest(events = events) { charge shouldBe CardCharge(November5, canMoveEarlier = false) }

        // then
        val saves = saves()
        saves.size shouldBe events.size
        saves.forEach {
            it.time shouldBe purchase.time
            it.metadata.purchaseDateTime shouldBe purchase.metadata.purchaseDateTime
        }
    }

    @Test
    fun `a purchase made on another day is charged by the card's days as they are now`() {
        // given
        openCharged()
        every { dateTimePicker.pickDate(any<Instant>(), any()) } answers {
            secondArg<(LocalDate) -> Unit>()(LocalDate.of(2026, 10, 27))
        }

        // then
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnChangeDate)) {
            charge shouldBe CardCharge(December5, canMoveEarlier = true)
        }
        saved().time shouldBe Instant.parse("2026-12-05T12:00:00Z")
    }

    @Test
    fun `a purchase made at another time of the same day is still charged on the day it was`() {
        // given
        openCharged()
        every { dateTimePicker.pickTime(any(), any()) } answers {
            secondArg<(LocalTime) -> Unit>()(LocalTime.of(18, 30))
        }

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnChangeTime)

        // then
        saved().time shouldBe Instant.parse("2026-11-05T18:30:00Z")
        saved().metadata.purchaseDateTime shouldBe Instant.parse("2026-10-28T18:30:00Z")
    }

    @Test
    fun `a purchase put on another card is charged by that one's days`() {
        // given
        val gold = card("Gold", bank)
        openCharged(gold)

        // then
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnPayWithChanged(bank, gold))) {
            charge shouldBe CardCharge(LocalDate.of(2026, 11, 15), canMoveEarlier = false)
        }
        saved().time shouldBe Instant.parse("2026-11-15T12:00:00Z")
    }

    @Test
    fun `a purchase paid from the account instead of its card leaves it on the day it was made`() {
        // given
        openCharged()

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnPayWithChanged(bank, creditCard = null))

        // then
        saved().time shouldBe October28
        saved().metadata.purchaseDateTime shouldBe null
    }

    @Test
    fun `a purchase whose type changes and comes back is charged by the card's days as they are now`() {
        // given: on an account that pays with its card
        openCharged(account = amexAccount, card = amex)

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.INCOME))
        viewModel.onEvent(EditTransactionViewEvent.OnSetTransactionType(TransactionType.EXPENSE))

        // then
        saves().map { it.time } shouldBe listOf(October28, Instant.parse("2026-12-05T12:00:00Z"))
    }

    @Test
    fun `a charge moves by a month from the day shown, though its card's days are others now`() {
        // given
        openCharged()

        // then
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnMoveCharge(months = 1))) {
            charge shouldBe CardCharge(December5, canMoveEarlier = true)
        }
        saves().last().time shouldBe Instant.parse("2026-12-05T12:00:00Z")
        viewModel.runTest(events = listOf(EditTransactionViewEvent.OnMoveCharge(months = -1))) {
            charge shouldBe CardCharge(November5, canMoveEarlier = false)
        }
        saves().last().time shouldBe Instant.parse("2026-11-05T12:00:00Z")
    }

    @Test
    fun `a copy of a purchase is charged by the card's days as they are now`() {
        // given
        openCharged()

        // when
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        // then
        saved().time shouldBe Instant.parse("2026-12-05T12:00:00Z")
        saved().metadata.purchaseDateTime shouldBe FixedTime.utcNow()
    }

    @Test
    fun `a loan paid with a card starts on the day it was made, whenever it's charged`() {
        // given
        val loan = UUID.randomUUID()
        openCharged(loanId = loan)

        // when
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        // then
        coVerify(exactly = 1) {
            loanTransactionsUseCase.updateFromTransaction(match { it.metadata.loanId == loan && it.time == October28 })
        }
        saved().time shouldBe Instant.parse("2026-11-05T12:00:00Z")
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

    /**
     * Opens an expense paid with [card] on October 28th, charged on November 5th as the card then had it. Its
     * statement closes on the 25th since, and charges on December 5th what's bought after that.
     */
    private fun openCharged(
        vararg others: CreditCard,
        account: Account = bank,
        card: CreditCard = visa,
        loanId: UUID? = null,
    ): Transaction {
        val now = card.closingOn25()
        coEvery { creditCardRepository.findAll() } returns listOf(now) + others
        (listOf(now) + others).forEach { coEvery { creditCardRepository.findById(it.id) } returns it }
        val lunch = lunch()
        val purchase = lunch.copy(
            account = account.id,
            time = Instant.parse("2026-11-05T12:00:00Z"),
            metadata = lunch.metadata.copy(
                purchaseDateTime = October28,
                creditCard = card.id,
                loanId = loanId,
            ),
        )
        open(purchase)
        return purchase
    }

    private fun CreditCard.closingOn25() = copy(chargeDay = 5, statementClosingDay = 25)

    // Every save so far.
    private fun saves(): List<Transaction> {
        val saves = mutableListOf<Transaction>()
        coVerify { transactionRepo.save(capture(saves)) }
        return saves
    }

    private companion object {
        val October28: Instant = Instant.parse("2026-10-28T12:00:00Z")
        val November5: LocalDate = LocalDate.of(2026, 11, 5)
        val December5: LocalDate = LocalDate.of(2026, 12, 5)
        val December15: LocalDate = LocalDate.of(2026, 12, 15)
        val January15: LocalDate = LocalDate.of(2027, 1, 15)
    }
}
