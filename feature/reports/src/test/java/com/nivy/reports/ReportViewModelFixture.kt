package com.nivy.reports

import arrow.core.None
import arrow.core.Some
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.reports.usecase.ReportChartsUseCase
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewCategory
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** Reports' view model on mocked repositories, over a November of two accounts: what its tests start from. */
abstract class ReportViewModelFixture {

    protected val bank = account("Bank", Eur)
    protected val dollars = account("Dollars", Usd)
    protected val food = category("Food")
    protected val rent = category("Rent")

    protected val groceries = expense(bank, 20.0, "2026-11-03T10:00:00Z", food, title = "Groceries")
    protected val flatRent = expense(bank, 100.0, "2026-11-01T10:00:00Z", rent, description = "November RENT")
    protected val salary = income(bank, 1_000.0, "2026-11-05T10:00:00Z")
    protected val toDollars = transfer(bank, dollars, 50.0, "2026-11-06T10:00:00Z")
    protected val diner = expense(dollars, 30.0, "2026-11-07T10:00:00Z", food, title = "Diner")
    protected val october = expense(bank, 5.0, "2026-10-20T10:00:00Z", food)

    // Unpaid, either side of today, November 15
    protected val upcoming = expense(bank, 40.0, "2026-11-25T10:00:00Z", food, settled = false)
    protected val overdue = expense(bank, 60.0, "2026-11-10T10:00:00Z", food, settled = false)

    protected var transactions =
        listOf<Transaction>(groceries, flatRent, salary, toDollars, diner, october, upcoming, overdue)
    protected var accounts = listOf(bank, dollars)
    protected var categories = listOf(food, rent)

    // Each tag there is, with the transactions that have it.
    protected var tagged = mapOf<TagId, List<TransactionId>>()
    protected var mainCurrency = Eur

    // 1 USD = 0.5 EUR, and there's no rate for yen
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any(), any()) } answers {
            val value = firstArg<PositiveValue>()
            val rate = if (value.asset == Usd) 0.5 else 1.0
            if (value.asset == Jpy) {
                None
            } else {
                Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * rate), Eur))
            }
        }
    }

    private val transactionsIncomeExpenseUseCase =
        TransactionsIncomeExpenseUseCase(exchangeUseCase, TestDispatchersProvider)

    protected val exportCsvUseCase = mockk<ExportCsvUseCase>()
    protected val toaster = mockk<Toaster>(relaxed = true)
    protected val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    protected val tagRepository = mockk<TagRepository> {
        coEvery { findAll() } answers { tagged.keys.map { tag("Tag", it) } }
        coEvery { findByText(any()) } returns emptyList()
        coEvery { findByAllAssociatedIdForTagId(any()) } answers {
            firstArg<List<TagId>>().associateWith { tag ->
                tagged[tag].orEmpty().map { TagAssociation(tag, AssociationId(it.value)) }
            }
        }
    }

    /** What the reading of the transactions waits for. */
    protected var beforeReading: suspend () -> Unit = {}

    // A report reads its period alone, as the database lists it: what was paid the newest first, what's due
    // the soonest first.
    protected val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } coAnswers {
            beforeReading()
            between(settled = true, from = firstArg(), to = secondArg()).sortedByDescending { it.time }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            between(settled = false, from = firstArg(), to = secondArg()).sortedBy { it.time }
        }
        coEvery { findByIds(any()) } answers {
            val ids = firstArg<List<TransactionId>>()
            transactions.filter { it.id in ids }
        }
    }

    private fun between(settled: Boolean, from: Instant, to: Instant) =
        transactions.filter { it.settled == settled && it.time in from..to }

    protected val accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts } }

    protected val periodState = PeriodState(FixedTime)

    protected val viewModel = reportViewModel(TestDispatchersProvider)

    protected fun reportViewModel(dispatchers: DispatchersProvider) = ReportViewModel(
        dueTransactionsUseCase = mockk(relaxed = true),
        transactionRepository = transactionRepository,
        periodState = periodState,
        exchangeUseCase = exchangeUseCase,
        accountRepository = accountRepository,
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } answers { categories } },
        transactionsWithDateDividersUseCase = mockk<TransactionsWithDateDividersUseCase> {
            coEvery { withDateDividers(any(), any()) } returns emptyList()
        },
        transactionsIncomeExpenseUseCase = transactionsIncomeExpenseUseCase,
        reportChartsUseCase = ReportChartsUseCase(
            transactionsIncomeExpenseUseCase = transactionsIncomeExpenseUseCase,
            timeProvider = FixedTime,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } answers { mainCurrency } },
        tagRepository = tagRepository,
        exportCsvUseCase = exportCsvUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Unspecified" },
        dispatchers = dispatchers,
        toaster = toaster,
        userWrites = UserWrites(toaster, saveHaptics),
    )

    /** The report's own "Unspecified" category, for transactions without one. */
    protected val unspecified: Category by lazy {
        var category: Category? = null
        viewModel.runTest { category = categories.first() }
        category!!
    }

    protected fun filter(
        types: List<TransactionType> = listOf(TransactionType.INCOME, TransactionType.EXPENSE),
        period: TimePeriod? = TimePeriod(month = November, year = 2026),
        accounts: List<Account> = listOf(bank, dollars),
        categories: List<Category> = listOf(food, rent, unspecified),
        minAmount: Double? = null,
        maxAmount: Double? = null,
        includeKeywords: List<String> = emptyList(),
        excludeKeywords: List<String> = emptyList(),
        includedTags: List<TagId> = emptyList(),
        excludedTags: List<TagId> = emptyList(),
    ) = ReportFilter(
        trnTypes = types,
        period = period,
        accounts = accounts,
        categories = categories,
        minAmount = minAmount,
        maxAmount = maxAmount,
        includeKeywords = includeKeywords,
        excludeKeywords = excludeKeywords,
        includedTags = includedTags,
        excludedTags = excludedTags,
    )

    protected fun report(vararg events: ReportScreenEvent, verify: ReportScreenState.() -> Unit) =
        viewModel.runTest(events = events.toList(), verify = verify)

    protected fun expense(
        account: Account,
        amount: Double,
        time: String,
        category: Category?,
        title: String? = null,
        description: String? = null,
        settled: Boolean = true,
    ) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = title?.let(NotBlankTrimmedString::unsafe),
        description = description?.let(NotBlankTrimmedString::unsafe),
        category = category?.id,
        time = Instant.parse(time),
        settled = settled,
        metadata = Metadata,
        value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
        account = account.id,
    )

    protected fun income(account: Account, amount: Double, time: String) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = Metadata,
        value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
        account = account.id,
    )

    protected fun transfer(from: Account, to: Account, amount: Double, time: String) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse(time),
        settled = true,
        metadata = Metadata,
        fromAccount = from.id,
        fromValue = PositiveValue(PositiveDouble.unsafe(amount), from.asset),
        toAccount = to.id,
        toValue = PositiveValue(PositiveDouble.unsafe(amount * 2), to.asset),
    )

    protected fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

    protected fun Expense.boughtOn(time: String) =
        copy(metadata = metadata.copy(purchaseDateTime = Instant.parse(time)))

    protected companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")
        val Jpy = AssetCode.unsafe("JPY")
        val November = Month.fromMonthValue(11)

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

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

        fun category(name: String) = previewCategory(name)

        fun tag(name: String, id: TagId = TagId(UUID.randomUUID())) = Tag(
            id = id,
            name = NotBlankTrimmedString.unsafe(name),
            creationTimestamp = Instant.EPOCH,
        )
    }
}
