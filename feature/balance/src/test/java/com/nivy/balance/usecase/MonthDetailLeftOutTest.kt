package com.nivy.balance.usecase

import arrow.core.None
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * The Balance page's month with transactions left out of the statistics: every figure of income
 * and spending is what it is without them, and the page says how much they were; the balances, and
 * what's coming up, still count them.
 */
class MonthDetailLeftOutTest {
    private val transactions = mutableListOf(
        income(day = 3, amount = 1_650.0, title = "Salary"),
        expense(day = 5, amount = 130.0, title = "Home goods"),
        expense(day = 6, amount = 40.0, title = "Groceries"),
        expense(day = 1, month = 10, amount = 200.0, title = "Sofa"),
        expense(day = 5, month = 10, amount = 50.0, title = "Groceries"),
        expense(day = 25, amount = 550.0, title = "Card bill", paid = false),
    )

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.settled && it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { !it.settled && it.time in from..to }
        }
        coEvery { findFirstPaidTime() } answers { transactions.filter { it.settled }.minOfOrNull { it.time } }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it is Income && it.settled && it.time in from..to }
        }
    }

    // 10,000 euros before any of these, and what was paid by then, left out of the statistics or not.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balances(any(), any()) } answers {
            secondArg<List<Instant>>().map { to ->
                10_000.0 + transactions.filter { it.settled && it.time <= to }.sumOf { it.signed() }
            }
        }
    }

    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } returns 1_500.0
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { settings() } returns
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
    }

    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val useCase = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns listOf(Total) },
        walletBalanceUseCase = walletBalanceUseCase,
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers {
                AccountBalanceDetails(firstArg(), BigDecimal.valueOf(5_000.0))
            }
        },
        monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = transactionRepository,
            countedDueUseCase = countedDueUseCase,
            exchangeUseCase = exchangeUseCase,
            appPreferences = appPreferences,
            timeProvider = Today,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        carriedOverUseCase = mockk<CarriedOverUseCase> {
            coEvery { carriedInto(any(), any(), any(), any(), any()) } returns null
        },
        exchangeUseCase = exchangeUseCase,
        timeProvider = Today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `left out of the statistics, the month's income and spending are as without them, and it says how much`() =
        runTest {
            // given
            val without = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
            transactions += expense(day = 7, amount = 10_000.0, title = "Laptop, paid back").leftOut()
            transactions += income(day = 8, amount = 9_000.0, title = "Paid back").leftOut()
            transactions += expense(day = 3, month = 10, amount = 4_000.0, title = "Deposit").leftOut()
            transactions += expense(day = 26, amount = 300.0, title = "Flight", paid = false).leftOut()

            // when
            val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

            // then: the figures of income and spending
            detail.spentByPoint shouldBe without.spentByPoint
            detail.habits shouldBe without.habits
            detail.budgets shouldBe without.budgets
            detail.freeToSpend shouldBe without.freeToSpend
            detail.pace shouldBe without.pace
            detail.unusual shouldBe without.unusual
            detail.runway shouldBe without.runway
            detail.outlook?.spending shouldBe without.outlook?.spending
            detail.leftOut shouldBe LeftOut(spending = 10_000.0, income = 9_000.0)
            without.leftOut shouldBe LeftOut()

            // and the balances and what's coming up still count them
            val leftOutSum = -10_000.0 + 9_000.0 - 4_000.0 - 300.0
            detail.balances.last() shouldBe (without.balances.last() + leftOutSum plusOrMinus 0.01)
            detail.comingUp.map { it.title } shouldBe listOf("Card bill", "Flight")
        }

    @Test
    fun `the spending and income left out are what the page's would gain counted again, a loan's money as it counts`() =
        runTest {
            // given: a purchase, a loan paid back and a loan received, and an income
            val left = listOf(
                expense(day = 7, amount = 10_000.0, title = "Laptop, paid back"),
                expense(day = 9, amount = 2_000.0, title = "Loan paid back", loan = true),
                income(day = 8, amount = 9_000.0, title = "Paid back"),
                income(day = 10, amount = 500.0, title = "Loan", loan = true),
            )
            transactions += left
            val counted = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

            // when: left out of the statistics
            transactions -= left.toSet()
            transactions += left.map { it.leftOut() }
            val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

            // then: the spending, a loan's money never in it, and the income, a loan's in it
            detail.leftOut.spending shouldBe
                (counted.spentByPoint.sum() - detail.spentByPoint.sum() plusOrMinus 0.01)
            detail.leftOut.spending shouldBe
                (counted.habits!!.spent - detail.habits!!.spent plusOrMinus 0.01)
            detail.leftOut.spending shouldBe 10_000.0
            detail.leftOut.income shouldBe 9_500.0
        }

    @Test
    fun `what's left out says a balance too where nothing but adjusted ones are`() = runTest {
        // given
        transactions += expense(day = 7, amount = 3_000.0, title = AdjustTitle).leftOut()
        transactions += income(day = 8, amount = 8_000.0, title = AdjustTitle).leftOut()
        transactions += income(day = 9, amount = 40.0, title = "Paid back").leftOut()

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.spendingLeftOutKind shouldBe AmountKind.Mixed
        detail.incomeLeftOutKind shouldBe AmountKind.Income
    }

    private fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

    private fun Transaction.signed(): Double = when (this) {
        is Income -> value.amount.value
        is Expense -> -value.amount.value
        else -> 0.0
    }

    private companion object {
        val Today = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val Bank = Account(
            id = AccountId(UUID(1L, 1L)),
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
        val Total = Budget(
            id = BudgetId(UUID(2L, 1L)),
            name = NotBlankTrimmedString.unsafe("Total"),
            amount = PositiveDouble.unsafe(1_500.0),
            categories = emptyList(),
            accounts = emptyList(),
            orderNum = 0.0,
        )
        val LoanId: UUID = UUID(7L, 7L)
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun at(day: Int, month: Int): Instant = LocalDateTime.of(2026, month, day, 9, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            title: String,
            month: Int = 11,
            paid: Boolean = true,
            loan: Boolean = false,
        ): Transaction =
            Expense(
                id = TransactionId(UUID.randomUUID()),
                title = NotBlankTrimmedString.unsafe(title),
                description = null,
                category = null,
                time = at(day, month),
                settled = paid,
                metadata = if (loan) Metadata.copy(loanId = LoanId) else Metadata,
                value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
                account = Bank.id,
            )

        fun income(day: Int, amount: Double, title: String, loan: Boolean = false): Transaction = Income(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = null,
            time = at(day, 11),
            settled = true,
            metadata = if (loan) Metadata.copy(loanId = LoanId) else Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = Bank.id,
        )
    }
}
