package com.nivy.transaction

import android.content.Context
import android.database.sqlite.SQLiteException
import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditTransactionViewModelTest {

    private val bank = account("Bank", Eur)
    private val wallet = account("Wallet", Eur)
    private val dollars = account("Dollars", Usd)
    private val amexAccount = account("Amex", Eur).copy(type = AccountType.CREDIT_CARD)
    private val visa = card("Visa", bank)
    private val amex = card("Amex", amexAccount)
    private val food = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )
    private val salary = food.copy(id = CategoryId(UUID.randomUUID()), name = NotBlankTrimmedString.unsafe("Salary"))

    private val accountRepository = mockk<AccountRepository> {
        listOf(bank, wallet, dollars, amexAccount).forEach { coEvery { findById(it.id) } returns it }
    }
    private val creditCardRepository = mockk<CreditCardRepository> {
        coEvery { findAll() } returns listOf(amex, visa)
        listOf(visa, amex).forEach { coEvery { findById(it.id) } returns it }
    }
    private val transactionRepo = mockk<TransactionRepository>(relaxUnitFun = true)
    private val nav = mockk<Navigation>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val loanTransactionsUseCase = mockk<LoanTransactionsUseCase>(relaxed = true)
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxed = true)
    private val tagRepository = mockk<TagRepository>(relaxUnitFun = true) {
        coEvery { findAll() } returns emptyList()
        coEvery { findByAssociatedId(any<AssociationId>()) } returns emptyList()
    }

    // The database transaction's block runs as it is; writes says, for each write in turn,
    // whether it was made within one.
    private var inTransaction = false
    private val writes = mutableListOf<Boolean>()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    private lateinit var viewModel: EditTransactionViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())

        coEvery { accountRepository.findAll() } returns persistentListOf(bank, wallet, dollars, amexAccount)
        val timeConverter = TestTimeConverter()
        val context = mockk<Context>(relaxed = true)
        val categoryRepository = mockk<CategoryRepository> {
            coEvery { findAll() } returns listOf(food)
            coEvery { findById(food.id) } returns food
        }
        val features = mockk<Features>(relaxed = true)
        viewModel = EditTransactionViewModel(
            transactionLoanDisplay = TransactionLoanDisplay(
                context = context,
                loanDao = mockk(relaxed = true),
            ),
            transferExchangeRate = TransferExchangeRate(
                exchangeUseCase = mockk<ExchangeUseCase> {
                    // 1 EUR = 2 USD
                    coEvery { convert(any<PositiveValue>(), Usd) } answers { firstArg<PositiveValue>().to(Usd, 2.0) }
                    coEvery { convert(any<PositiveValue>(), Eur) } answers { firstArg<PositiveValue>().to(Eur, 0.5) }
                },
            ),
            transactionSaving = TransactionSaving(
                toaster = toaster,
                transactionRepo = transactionRepo,
                transactionMapper = TransactionMapper(accountRepository),
                loanTransactionsUseCase = loanTransactionsUseCase,
                creditCardChargeUseCase = CreditCardChargeUseCase(creditCardRepository, timeConverter),
                dueTransactionsUseCase = dueTransactionsUseCase,
                timeProvider = FixedTime,
                dispatchers = TestDispatchersProvider,
                databaseTransaction = databaseTransaction,
            ),
            nav = nav,
            appPreferences = mockk<AppPreferences>(relaxed = true) {
                coEvery { lastSelectedAccountId() } returns null
            },
            categoryCreator = mockk(relaxed = true),
            accountCreator = mockk(relaxed = true),
            smartTitleSuggestionsLogic = mockk<SmartTitleSuggestionsLogic> {
                coEvery { suggest(any(), any(), any()) } returns emptyList()
            },
            mostUsedCategoriesUseCase = mockk<MostUsedCategoriesUseCase> {
                coEvery { mostUsed(TransactionType.EXPENSE) } returns listOf(food)
                coEvery { mostUsed(TransactionType.INCOME) } returns listOf(salary)
                coEvery { mostUsed(TransactionType.TRANSFER) } returns emptyList()
            },
            categoryRepository = categoryRepository,
            accountRepository = accountRepository,
            transactionRepo = transactionRepo,
            transactionTags = TransactionTags(tagRepository = tagRepository, tagMapper = mockk(relaxed = true)),
            features = features,
            timeConverter = timeConverter,
            timeProvider = FixedTime,
            transactionDateTimePicker = TransactionDateTimePicker(
                dateTimePicker = mockk(relaxed = true),
                timeConverter = timeConverter,
                timeProvider = FixedTime,
            ),
            creditCardRepository = creditCardRepository,
            userWrites = UserWrites(toaster),
            // The view model's background work runs where it's started, so a test sees it done.
            dispatchers = TestDispatchersProvider,
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
        Dispatchers.resetMain()
    }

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
        verify { nav.back() }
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

        coVerify { toaster.show(R.string.msg_source_account_destination_account_same_for_transfer, any()) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `a transfer without a destination isn't saved, and says why`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(100.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify { toaster.show(R.string.msg_select_account_to_transfer, any()) }
        coVerify(exactly = 0) { transactionRepo.save(any()) }
    }

    @Test
    fun `nothing is saved without an amount`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, wallet))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        coVerify(exactly = 0) { transactionRepo.save(any()) }
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `an edited transaction is saved over the original as it changes`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        saved() shouldBe original.copy(value = PositiveValue(PositiveDouble.unsafe(30.0), Eur))
        // Still open: each change is saved as it's made.
        verify(exactly = 0) { nav.back() }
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

        coVerify { toaster.show(R.string.msg_transaction_not_saved, any()) }
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `a loan's transaction with no rate to the loan's currency isn't saved, and says why`() {
        val payment = lunch().run { copy(metadata = metadata.copy(loanId = UUID.randomUUID())) }
        coEvery { transactionRepo.findById(payment.id) } returns payment
        coEvery { loanTransactionsUseCase.updateFromTransaction(any()) } throws NoLoanExchangeRate(Usd, Eur)

        viewModel.start(EditTransactionScreen(initialTransactionId = payment.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(30.0))

        coVerify(exactly = 0) { transactionRepo.save(any()) }
        coVerify { toaster.show(R.string.msg_no_loan_exchange_rate, any()) }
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
        coVerify { toaster.show(R.string.msg_transaction_not_saved, any()) }
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `a duplicate that fails says so, and the screen stays on the original`() {
        val original = lunch()
        coEvery { transactionRepo.findById(original.id) } returns original
        coEvery { transactionRepo.save(any()) } throws IllegalStateException("disk full")

        viewModel.start(EditTransactionScreen(initialTransactionId = original.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.Duplicate)

        coVerify { toaster.show(R.string.msg_transaction_not_saved, any()) }
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `a planned payment the database refuses to pay says so, and the screen stays open`() {
        val planned = lunch().copy(settled = false)
        coEvery { transactionRepo.findById(planned.id) } returns planned
        coEvery { dueTransactionsUseCase.pay(any()) } throws SQLiteException("database or disk is full")

        viewModel.start(EditTransactionScreen(initialTransactionId = planned.id.value, type = TransactionType.EXPENSE))
        viewModel.onEvent(EditTransactionViewEvent.OnPayPlannedPayment)

        coVerify { toaster.show(R.string.msg_change_not_saved, any()) }
        verify(exactly = 0) { nav.back() }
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
        viewModel.onEvent(EditTransactionViewEvent.OnCreditCardChanged(visa))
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
        viewModel.onEvent(EditTransactionViewEvent.OnCreditCardChanged(visa))
        viewModel.onEvent(EditTransactionViewEvent.OnAccountChanged(wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val expense = saved().shouldBeInstanceOf<Expense>()
        expense.account shouldBe wallet.id
        expense.metadata.creditCard shouldBe null
        expense.time shouldBe FixedTime.utcNow()
    }

    @Test
    fun `choosing the same account or type again keeps the card`() {
        viewModel.start(newTransaction(TransactionType.EXPENSE, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnCreditCardChanged(visa))
        viewModel.onEvent(EditTransactionViewEvent.OnAccountChanged(bank))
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
                EditTransactionViewEvent.OnCreditCardChanged(visa),
            )
        ) {
            creditCards shouldBe listOf(visa)
            chargeDate shouldBe LocalDateTime.of(2026, 12, 15, 12, 0)
        }
    }

    @Test
    fun `a transfer paid with a card leaves its account on the day the card charges it`() {
        viewModel.start(newTransaction(TransactionType.TRANSFER, bank))
        viewModel.onEvent(EditTransactionViewEvent.OnToAccountChanged(wallet))
        viewModel.onEvent(EditTransactionViewEvent.OnCreditCardChanged(visa))
        viewModel.onEvent(EditTransactionViewEvent.OnAmountChanged(25.0))
        viewModel.onEvent(EditTransactionViewEvent.Save(closeScreen = true))

        val transfer = saved().shouldBeInstanceOf<Transfer>()
        transfer.metadata.creditCard shouldBe visa.id
        transfer.metadata.purchaseDateTime shouldBe FixedTime.utcNow()
        transfer.time shouldBe Instant.parse("2026-12-15T12:00:00Z")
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

    private fun newTransaction(type: TransactionType, account: Account) = EditTransactionScreen(
        initialTransactionId = null,
        type = type,
        accountId = account.id.value,
    )

    private fun PositiveValue.to(currency: AssetCode, rate: Double) = Some(
        PositiveValue(PositiveDouble.unsafe(amount.value * if (asset == currency) 1.0 else rate), currency)
    )

    private fun lunch() = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe("Lunch"),
        description = null,
        category = food.id,
        time = Instant.parse("2026-11-10T12:00:00Z"),
        settled = true,
        metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(PositiveDouble.unsafe(25.0), Eur),
        account = wallet.id,
    )

    private fun saved(): Transaction {
        val transaction = slot<Transaction>()
        coVerify { transactionRepo.save(capture(transaction)) }
        return transaction.captured
    }

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        fun card(name: String, account: Account) = CreditCard(
            id = CreditCardId(UUID.randomUUID()),
            account = account.id,
            name = NotBlankTrimmedString.unsafe(name),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}
