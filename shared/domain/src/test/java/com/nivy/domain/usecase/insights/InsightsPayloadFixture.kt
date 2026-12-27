package com.nivy.domain.usecase.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.LoanEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.BudgetMapper
import com.nivy.data.repository.mapper.CategoryMapper
import com.nivy.data.repository.mapper.LoanMapper
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Insights' payload use case on the real repositories over in-memory DAOs, euros the base
 * currency, November 15, 2026 today: what the payload's tests start from.
 */
abstract class InsightsPayloadFixture {
    internal val numbers = HomeNumbers()
    protected val categoryDao = FakeCategoryDao()
    protected val budgetDao = FakeBudgetDao()
    protected val loanDao = FakeLoanDao()
    protected val loanRecordDao = FakeLoanRecordDao()
    protected var salary = 0.0
    protected var carrySince: YearMonth? = null
    protected val preferences = mockk<AppPreferences> {
        every { dateFormat } returns flowOf(DateDisplayFormat.Default)
        coEvery { salary() } answers { salary }
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { settings() } returns null
        coEvery { carrySince() } answers { carrySince }
    }
    protected val useCase = useCase(HomeNumbers.Today)

    protected suspend fun payload(
        from: Instant?,
        to: Instant?,
        startDayOfMonth: Int = 1,
        useCase: InsightsPayloadUseCase = this.useCase,
    ): InsightsPayload {
        val period = useCase.period(from, to)
        return useCase.payload(period, InsightsGrouping.of(period.days), startDayOfMonth, baseCurrency = "EUR")
    }

    // The use case on the real repositories, [today] its clock; the balances are as of November 15.
    protected fun useCase(today: TimeProvider): InsightsPayloadUseCase {
        val monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = numbers.transactions,
            countedDueUseCase = numbers.countedDue,
            exchangeUseCase = numbers.exchange,
            appPreferences = preferences,
            timeProvider = today,
            timeConverter = HomeNumbers.timeConverter,
            dispatchers = TestDispatchersProvider,
        )
        return InsightsPayloadUseCase(
            transactionRepository = numbers.transactions,
            countedDueUseCase = numbers.countedDue,
            accountRepository = numbers.accounts,
            categoryRepository = CategoryRepository(
                mapper = CategoryMapper(),
                writeCategoryDao = categoryDao,
                categoryDao = categoryDao,
                dispatchersProvider = TestDispatchersProvider,
                memoFactory = fakeRepositoryMemoFactory(),
            ),
            budgetRepository = BudgetRepository(budgetDao, budgetDao, BudgetMapper(), TestDispatchersProvider),
            loanRepository = LoanRepository(
                loanDao,
                loanDao,
                loanRecordDao,
                loanRecordDao,
                LoanMapper(),
                TestDispatchersProvider,
            ),
            walletBalanceUseCase = WalletBalanceUseCase(
                accountRepository = numbers.accounts,
                accountBalanceUseCase = numbers.accountBalance,
                exchangeUseCase = numbers.exchange,
                dispatchers = TestDispatchersProvider,
            ),
            monthSplitUseCase = monthSplitUseCase,
            carriedOverUseCase = CarriedOverUseCase(
                transactionRepository = numbers.transactions,
                monthSplitUseCase = monthSplitUseCase,
                appPreferences = preferences,
                timeConverter = HomeNumbers.timeConverter,
                dispatchers = TestDispatchersProvider,
            ),
            exchangeUseCase = numbers.exchange,
            appPreferences = preferences,
            timeProvider = today,
            timeConverter = HomeNumbers.timeConverter,
            dispatchers = TestDispatchersProvider,
        )
    }

    protected suspend fun category(name: String, color: Int = 0): UUID {
        val entity = CategoryEntity(name = name, color = color)
        categoryDao.save(entity)
        return entity.id
    }

    // A budget of [amount] a month for its [categories], every one when none, of the [accounts] it's
    // set to, or of every account.
    protected suspend fun budget(
        name: String,
        amount: Double,
        categories: List<UUID>,
        order: Double,
        accounts: List<Account> = emptyList(),
    ) {
        budgetDao.save(
            BudgetEntity(
                name = name,
                amount = amount,
                categoryIdsSerialized = categories.joinToString(","),
                accountIdsSerialized = accounts.takeIf { it.isNotEmpty() }
                    ?.joinToString(",") { it.id.value.toString() },
                orderId = order,
            )
        )
    }

    protected suspend fun loan(name: String, amount: Double, type: LoanType, account: Account): UUID {
        val entity = LoanEntity(name = name, amount = amount, type = type, accountId = account.id.value)
        loanDao.save(entity)
        return entity.id
    }

    // An expense a planned payment paid, a bill, or a loan's money, in a [category] or none.
    protected suspend fun save(
        account: Account,
        amount: Double,
        on: Instant,
        recurring: Boolean = false,
        loan: Boolean = false,
        category: UUID? = null,
    ) {
        numbers.transactionDao.save(
            TransactionEntity(
                accountId = account.id.value,
                type = TransactionType.EXPENSE,
                amount = amount,
                dateTime = on,
                categoryId = category,
                recurringRuleId = if (recurring) UUID.randomUUID() else null,
                loanId = if (loan) UUID.randomUUID() else null,
            )
        )
    }

    protected suspend fun transactionTitled(account: Account, title: String, description: String) {
        numbers.transactionDao.save(
            TransactionEntity(
                accountId = account.id.value,
                type = TransactionType.EXPENSE,
                amount = 25.0,
                title = title,
                description = description,
                dateTime = at("2026-11-04"),
            )
        )
    }

    protected fun at(day: String): Instant = Instant.parse("${day}T12:00:00Z")

    protected fun day(day: String): LocalDate = LocalDate.parse(day)
}
