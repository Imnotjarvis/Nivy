package com.nivy.wallet.stats

import arrow.core.None
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/**
 * Insights sends a month's totals and habits under the names the net worth screen's month shows
 * them by. Insights' payload is built in the shared domain and the month on the net worth screen
 * is a feature's, neither calling the other, so this is where the same month is put through both,
 * as Insights' page puts a period through: what came in, what went out, the share of it saved, and
 * the habit tiles' purchases and days, are the same in what's sent as on the screen.
 */
class InsightsAndMonthAgreeTest {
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

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
        coEvery { findFirstPaidTime() } returns transactions.minOf { it.time }
    }
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findAll() } returns listOf(Bank, Hidden)
    }
    private val categoryRepository = mockk<CategoryRepository> {
        coEvery { findAll() } returns emptyList()
    }
    private val budgetRepository = mockk<BudgetRepository> {
        coEvery { findAll() } returns emptyList()
    }

    // The balances aren't what's compared: every account holds nothing.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balance(any(), any()) } returns BigDecimal.ZERO
    }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val month = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = budgetRepository,
        walletBalanceUseCase = walletBalanceUseCase,
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal.ZERO) }
        },
        // October is over: there's no Free to spend to work out from its split.
        monthSplitUseCase = mockk<MonthSplitUseCase>(),
        exchangeUseCase = exchangeUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val insights = InsightsPayloadUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = budgetRepository,
        loanRepository = mockk<LoanRepository> { coEvery { findAll() } returns emptyList() },
        walletBalanceUseCase = walletBalanceUseCase,
        // This month's split: no salary is set, so none is sent.
        monthSplitUseCase = mockk<MonthSplitUseCase>(relaxed = true),
        exchangeUseCase = exchangeUseCase,
        appPreferences = mockk<AppPreferences> { every { dateFormat } returns flowOf(DateDisplayFormat.Default) },
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a month's totals and habits are the same in what Insights sends as on the net worth screen`() = runTest {
        // when: October, as the net worth screen shows it, and as Insights' page sends it
        val onMonth = month.detail(October, startDayOfMonth = 1, baseCurrency = "EUR").habits!!
        val range = October.toRange(1, TestTimeConverter(), FixedTime)
        val period = insights.period(range.from, range.to)
        val sent = insights.payload(period, InsightsGrouping.of(period.days), startDayOfMonth = 1, baseCurrency = "EUR")
        val habits = sent.habits!!

        // then what came in, and what went out of the accounts in the balance: the loan's repayment
        // too, the savings box's purchase not
        sent.lookup("income.total") shouldBe FigureValue.Amount(2_000.0)
        sent.lookup("spending.total") shouldBe FigureValue.Amount(903.5)
        sent.lookup("saved.total") shouldBe FigureValue.Amount(1_096.5)
        // Saved, the share of what came in that wasn't spent
        onMonth.savedShare shouldBe (0.54825 plusOrMinus Tiny)
        (sent.lookup("savedShare.total") as FigureValue.Share).value shouldBe (onMonth.savedShare!! plusOrMinus Tiny)
        // The four bought by choice, 12, 80, 3 and 45.50, and the typical one
        habits.purchases shouldBe onMonth.purchases
        habits.purchases shouldBe 4
        habits.typical shouldBe onMonth.median
        habits.typical shouldBe 28.75
        // No-spend days: of the 29 from the 3rd, all but the 3rd, the 12th and the 20th
        habits.trackedDays shouldBe onMonth.trackedDays
        habits.trackedDays shouldBe 29
        habits.noSpendDays shouldBe onMonth.noSpendDays
        habits.noSpendDays shouldBe 26
        // Fixed and by choice: the bill and the subscription against the purchases by choice; the
        // loan's repayment is neither
        habits.fixed shouldBe onMonth.fixed.amount
        habits.fixed shouldBe 563.0
        habits.chosen shouldBe onMonth.flexible.amount
        habits.chosen shouldBe 140.5
        // The busiest day, by what was spent by choice on it
        habits.busiest shouldBe onMonth.busiest?.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }

    private companion object {
        const val Tiny = 1e-9
        val Eur = AssetCode.unsafe("EUR")
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)

        val Bank = account("Bank", n = 1, inBalance = true)
        val Hidden = account("Savings box", n = 2, inBalance = false)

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

        fun october(day: Int): Instant = LocalDateTime.of(2026, 10, day, 13, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            account: Account = Bank,
            recurring: Boolean = false,
            loan: Boolean = false,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = october(day),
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
            time = october(day),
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
