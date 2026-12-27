package com.nivy.wallet.stats

import arrow.core.None
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.ConsumerPrices
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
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
 * The Balance page's month and Trends show tiles under the same names. The two screens are
 * features that can't see each other, so this is where the same month is put through both: what
 * one counts as a typical purchase, a day without spending, a small purchase or a fixed cost, the
 * other does too.
 */
class MonthAndTrendsAgreeTest {
    // October 2026, tracked from the 3rd: what's bought by choice, a bill and a subscription that
    // planned payments paid, a loan's repayment, and a purchase in an account kept out of the balance.
    private val transactions = listOf(
        income(day = 3, amount = 2_000.0),
        expense(day = 3, amount = 12.0),
        expense(day = 5, amount = 550.0, recurring = true),
        expense(day = 8, amount = 13.0, recurring = true),
        expense(day = 10, amount = 200.0, loan = true),
        expense(day = 12, amount = 80.0),
        expense(day = 12, amount = 3.0),
        expense(day = 20, amount = 45.5),
        expense(day = 21, amount = 99.0, account = Hidden),
    )

    // Still unpaid, a subscription on a card, due in September, that the card charges on October 15th:
    // a month that's over counts what was paid alone.
    private val due = listOf(
        expense(day = 25, amount = 9.0, month = 9, recurring = true).let {
            it.copy(settled = false, metadata = it.metadata.copy(creditCard = Visa.id))
        },
    )

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            due.filter { it.time in from..to }
        }
        coEvery { findFirstPaidTime() } returns transactions.minOf { it.time }
        // Nothing paid is dated ahead.
        coEvery { balanceChanges(any(), any()) } returns emptyList()
    }
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findAll() } returns listOf(Bank, Hidden)
    }
    private val categoryRepository = mockk<CategoryRepository> {
        coEvery { findAll() } returns emptyList()
    }

    // The balances aren't what the tiles count: every account holds nothing.
    private val accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal.ZERO) }
        coEvery { balances(any(), any()) } answers {
            firstArg<List<Account>>().map { account ->
                secondArg<List<Instant>>().map { AccountBalanceDetails(account, BigDecimal.ZERO) }
            }
        }
    }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(Visa) },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val month = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balances(any(), any()) } answers { secondArg<List<Instant>>().map { 0.0 } }
        },
        accountBalanceUseCase = accountBalanceUseCase,
        // October is over: there's no Free to spend to work out from its split and what's carried over.
        monthSplitUseCase = mockk<MonthSplitUseCase>(),
        carriedOverUseCase = mockk<CarriedOverUseCase>(),
        exchangeUseCase = exchangeUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val trends = TrendsUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        accountBalanceUseCase = accountBalanceUseCase,
        exchangeUseCase = exchangeUseCase,
        consumerPricesRepository = mockk<ConsumerPricesRepository> {
            coEvery { prices() } returns ConsumerPrices(emptyMap())
        },
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a month's tiles count the same purchases and days on the Balance page and on Trends`() = runTest {
        // when
        val onMonth = month.detail(October, startDayOfMonth = 1, baseCurrency = "EUR").habits!!
        val onTrends = trends.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur)
            .months.single { it.period == October }

        // then the four bought by choice are the purchases: 12, 80, 3 and 45.50
        onMonth.purchases shouldBe 4
        onTrends.habits.purchases shouldBe 4
        // Typical purchase
        onMonth.median shouldBe 28.75
        onTrends.habits.typical shouldBe 28.75
        // No-spend days: of the 29 from the 3rd, all but the 3rd, the 12th and the 20th
        onMonth.trackedDays shouldBe 29
        onTrends.habits.days shouldBe 29
        onMonth.noSpendDays shouldBe 26
        onTrends.habits.noSpendDays shouldBe 26
        // Small purchases: the 12 and the 3, not the subscription's 13; on the Balance page,
        // what they make is the sizes' bars under the edge together
        onMonth.small.count shouldBe 2
        onMonth.sizes.filter { band -> band.to?.let { it <= onMonth.small.under } == true }
            .sumOf { it.share } * onMonth.chosenSpent shouldBe (15.0 plusOrMinus Cent)
        onTrends.habits.small shouldBe 15.0
        // Fixed and flexible: the bill and the subscription against the purchases by choice; the
        // loan's repayment is neither
        onMonth.fixed.amount shouldBe 563.0
        onTrends.fixed shouldBe 563.0
        onMonth.flexible.amount shouldBe 140.5
        onTrends.flexible shouldBe 140.5
    }

    private companion object {
        const val Cent = 0.01
        val Eur = AssetCode.unsafe("EUR")
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)

        val Bank = account("Bank", n = 1, inBalance = true)
        val Hidden = account("Savings box", n = 2, inBalance = false)

        // Its statement closes with the month, and it charges on the 15th of the next.
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )

        /** November 15, 2026, noon, in UTC: October is over. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        fun account(name: String, n: Long, inBalance: Boolean) = Account(
            id = AccountId(UUID(1L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            asset = Eur,
            color = ColorInt(0),
            icon = null,
            includeInBalance = inBalance,
            type = AccountType.BANK,
            archived = false,
            orderNum = n.toDouble(),
        )

        fun on(day: Int, month: Int = 10): Instant =
            LocalDateTime.of(2026, month, day, 13, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            account: Account = Bank,
            recurring: Boolean = false,
            loan: Boolean = false,
            month: Int = 10,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = on(day, month),
            settled = true,
            metadata = Metadata.copy(
                recurringRuleId = if (recurring) UUID(8L, 8L) else null,
                loanId = if (loan) UUID(7L, 7L) else null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun income(day: Int, amount: Double) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = on(day),
            settled = true,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), Eur),
            account = Bank.id,
        )

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )
    }
}
