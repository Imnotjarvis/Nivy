package com.nivy.transaction

import arrow.core.Some
import com.nivy.base.SaveHaptics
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
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.UserWrites
import com.nivy.domain.features.Features
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.ui.time.impl.DateTimePicker
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The editor's view model on mocked repositories, a transaction's saves going through the real
 * [TransactionSaving]: what its tests start from.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class EditTransactionViewModelFixture {

    protected val bank = account("Bank", Eur)
    protected val wallet = account("Wallet", Eur)
    protected val dollars = account("Dollars", Usd)
    protected val amexAccount = account("Amex", Eur).copy(type = AccountType.CREDIT_CARD)
    protected val visa = card("Visa", bank)
    protected val amex = card("Amex", amexAccount)
    protected val food = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )
    protected val salary = food.copy(id = CategoryId(UUID.randomUUID()), name = NotBlankTrimmedString.unsafe("Salary"))

    protected val accountRepository = mockk<AccountRepository> {
        listOf(bank, wallet, dollars, amexAccount).forEach { coEvery { findById(it.id) } returns it }
    }
    protected val creditCardRepository = mockk<CreditCardRepository> {
        coEvery { findAll() } returns listOf(amex, visa)
        listOf(visa, amex).forEach { coEvery { findById(it.id) } returns it }
    }
    protected val transactionRepo = mockk<TransactionRepository>(relaxUnitFun = true)
    protected val nav = mockk<Navigation>(relaxed = true)
    protected val toaster = mockk<Toaster>(relaxed = true)
    protected val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    protected val loanTransactionsUseCase = mockk<LoanTransactionsUseCase>(relaxed = true)
    protected val loanRepository = mockk<LoanRepository> { coEvery { findById(any()) } returns null }
    protected val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxed = true)
    protected val paymentNotificationActions = mockk<PaymentNotificationActions> {
        // It runs the save in its own database transaction.
        coEvery { addedAs(any(), any(), any()) } coAnswers { thirdArg<suspend () -> Unit>()() }
    }
    protected val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)
    protected val undoOffers = UndoOffers(mockk(relaxUnitFun = true))
    protected val tagRepository = mockk<TagRepository>(relaxUnitFun = true) {
        coEvery { findAll() } returns emptyList()
        coEvery { findByAssociatedId(any<AssociationId>()) } returns emptyList()
    }
    protected val shownBalancesUseCase = mockk<ShownBalancesUseCase> {
        coEvery { shownBalances(any()) } returns emptyMap()
    }
    protected val exchangeUseCase = mockk<ExchangeUseCase> {
        // 1 EUR = 2 USD
        coEvery { convert(any<PositiveValue>(), Usd) } answers { firstArg<PositiveValue>().to(Usd, 2.0) }
        coEvery { convert(any<PositiveValue>(), Eur) } answers { firstArg<PositiveValue>().to(Eur, 0.5) }
    }
    protected val accountCreator = mockk<AccountCreator>(relaxed = true)
    protected val dateTimePicker = mockk<DateTimePicker>(relaxed = true)
    protected val appPreferences = mockk<AppPreferences>(relaxed = true) {
        coEvery { lastSelectedAccountId() } returns null
    }

    // The database transaction's block runs as it is; writes says, for each write in turn,
    // whether it was made within one.
    protected var inTransaction = false
    protected val writes = mutableListOf<Boolean>()
    protected val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    protected lateinit var viewModel: EditTransactionViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())

        coEvery { accountRepository.findAll() } returns persistentListOf(bank, wallet, dollars, amexAccount)
        val timeConverter = TestTimeConverter()
        val categoryRepository = mockk<CategoryRepository> {
            coEvery { findAll() } returns listOf(food)
            coEvery { findById(food.id) } returns food
        }
        val features = mockk<Features>(relaxed = true)
        viewModel = EditTransactionViewModel(
            transactionLoanDisplay = TransactionLoanDisplay(loanRepository, loanTransactionsUseCase),
            transferExchangeRate = TransferExchangeRate(exchangeUseCase),
            transactionSaving = TransactionSaving(
                toaster = toaster,
                transactionRepo = transactionRepo,
                transactionMapper = TransactionMapper(accountRepository),
                loanTransactionsUseCase = loanTransactionsUseCase,
                creditCardChargeUseCase = CreditCardChargeUseCase(creditCardRepository, timeConverter),
                dueTransactionsUseCase = dueTransactionsUseCase,
                paymentNotificationActions = paymentNotificationActions,
                timeProvider = FixedTime,
                dispatchers = TestDispatchersProvider,
                databaseTransaction = databaseTransaction,
                undoOffers = undoOffers,
            ),
            deleteWithUndo = deleteWithUndo,
            nav = nav,
            appPreferences = appPreferences,
            categoryCreator = mockk(relaxed = true),
            accountCreator = accountCreator,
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
                dateTimePicker = dateTimePicker,
                timeConverter = timeConverter,
                timeProvider = FixedTime,
            ),
            creditCardRepository = creditCardRepository,
            shownBalancesUseCase = shownBalancesUseCase,
            userWrites = UserWrites(toaster, saveHaptics),
            saveHaptics = saveHaptics,
            // The view model's background work runs where it's started, so a test sees it done.
            dispatchers = TestDispatchersProvider,
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
        Dispatchers.resetMain()
    }

    protected fun newTransaction(type: TransactionType, account: Account) = EditTransactionScreen(
        initialTransactionId = null,
        type = type,
        accountId = account.id.value,
    )

    protected fun open(transaction: Transaction) {
        coEvery { transactionRepo.findById(transaction.id) } returns transaction
        viewModel.start(
            EditTransactionScreen(
                initialTransactionId = transaction.id.value,
                type = transaction.getTransactionType(),
            )
        )
    }

    protected fun PositiveValue.to(currency: AssetCode, rate: Double) = Some(
        PositiveValue(PositiveDouble.unsafe(amount.value * if (asset == currency) 1.0 else rate), currency)
    )

    protected fun lunch() = Expense(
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

    protected fun saved(): Transaction {
        val transaction = slot<Transaction>()
        coVerify { transactionRepo.save(capture(transaction)) }
        return transaction.captured
    }

    protected companion object {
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
