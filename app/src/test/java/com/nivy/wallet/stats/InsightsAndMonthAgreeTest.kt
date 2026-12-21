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
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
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
import com.nivy.data.repository.ConsumerPrices
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.insights.cents
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.spending.Runway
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/**
 * Insights sends a month's totals and habits under the names the net worth screen's month shows
 * them by, and this month so far and how long the balance lasts as the screen counts them. Insights'
 * payload is built in the shared domain and the month on the net worth screen is a feature's, as
 * Trends is, none calling another, so this is where the same months are put through them, as
 * Insights' page puts a period through: what came in, what went out, the share of it saved, and the
 * habit tiles' purchases and days, are the same in what's sent as on the screen; so are the running
 * month's pace against the month before and the runway. Each month's purchases by choice, the
 * typical one, its fixed spending and its spending by choice are the screen's and Trends' months',
 * and the categories' changes over 3 months are Trends' biggest changes.
 */
class InsightsAndMonthAgreeTest {
    // October 2026, tracked from the 3rd: what's bought by choice, a bill and a subscription that
    // planned payments paid, a loan's repayment, and a purchase in an account kept out of the balance.
    private val october = listOf(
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

    // From August 1st to November 15th, today: spending in August, none in September but what's left
    // out of the statistics, then October's and November's so far, a bill, a loan's money and a
    // purchase out of the balance among them, and one dated later today.
    private val sinceAugust = listOf(
        income(day = 1, amount = 3_000.0, month = 8),
        expense(day = 10, amount = 800.0, month = 8),
        expense(day = 7, amount = 120.0, month = 9, leftOut = true),
        expense(day = 3, amount = 12.0),
        expense(day = 5, amount = 550.0, recurring = true),
        expense(day = 10, amount = 200.0, loan = true),
        expense(day = 12, amount = 80.0),
        expense(day = 15, amount = 45.5),
        expense(day = 20, amount = 300.0),
        expense(day = 21, amount = 99.0, account = Hidden),
        expense(day = 2, amount = 25.0, month = 11),
        expense(day = 7, amount = 60.0, month = 11, recurring = true),
        expense(day = 9, amount = 150.0, month = 11, loan = true),
        expense(day = 14, amount = 33.3, month = 11),
        expense(day = 15, amount = 9.99, month = 11, hour = 8),
        expense(day = 15, amount = 1_000.0, month = 11, hour = 18),
    )

    // From May 1st, six full months before November: Groceries up from 100 a month to 120, Transport
    // down from May's one 300 to 50 a month, Eating out new at 30 a month, and 45 a month without a
    // category all along; a loan's money, a purchase out of the balance and November's own aside.
    private val sinceMay = listOf(
        income(day = 1, amount = 2_000.0, month = 5),
        expense(day = 2, amount = 300.0, month = 5, category = Transport),
        expense(day = 10, amount = 200.0, month = 8, loan = true, category = Transport),
        expense(day = 21, amount = 99.0, month = 9, account = Hidden, category = Groceries),
        expense(day = 2, amount = 500.0, month = 11, category = Groceries),
    ) + (5..10).flatMap { month ->
        listOf(
            expense(day = 4, amount = if (month < 8) 100.0 else 120.0, month = month, category = Groceries),
            expense(day = 6, amount = 45.0, month = month),
        )
    } + (8..10).flatMap { month ->
        listOf(
            expense(day = 8, amount = 50.0, month = month, category = Transport),
            expense(day = 9, amount = 30.0, month = month, category = EatingOut),
        )
    }

    private var transactions = october

    // What the bank, the one account in the balance, holds: nothing, but where the runway is compared.
    private var held = BigDecimal.ZERO

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
        coEvery { findFirstPaidTime() } answers { transactions.minOf { it.time } }
        // What the purchase dated later today moves the accounts by, which Trends' outlook reads:
        // not what's compared here.
        coEvery { balance(any(), any(), any()) } returns 0.0
    }
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findAll() } returns listOf(Bank, Hidden)
    }
    private val categoryRepository = mockk<CategoryRepository> {
        coEvery { findAll() } returns listOf(Groceries, Transport, EatingOut)
    }
    private val budgetRepository = mockk<BudgetRepository> {
        coEvery { findAll() } returns emptyList()
    }

    // The balance is the bank's, as the wallet's balance and the screen's holdings both have it.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balance(any(), any()) } answers { held }
    }
    private val accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers {
            AccountBalanceDetails(firstArg(), if (firstArg<Account>() == Bank) held else BigDecimal.ZERO)
        }
    }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    // October is over: there's no Free to spend to work out from its split. November runs, and a test
    // of it says what its split is.
    private val balanceSplit = mockk<MonthSplitUseCase>()

    private val month = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = budgetRepository,
        walletBalanceUseCase = walletBalanceUseCase,
        accountBalanceUseCase = accountBalanceUseCase,
        monthSplitUseCase = balanceSplit,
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

    @Test
    fun `this month so far and how long the balance lasts are the same in what Insights sends as on the screen`() =
        runTest {
            // given: no salary is set, so November's split leaves the screen no Free to spend
            transactions = sinceAugust
            held = BigDecimal("4500.00")
            coEvery { balanceSplit.split(any(), any(), any(), any(), any(), any()) } returns mockk(relaxed = true)

            // when: November, as the net worth screen shows it, and whatever period Insights' page sends
            val onMonth = month.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
            val pace = onMonth.pace!!
            val range = October.toRange(1, TestTimeConverter(), FixedTime)
            val period = insights.period(range.from, range.to)
            val grouping = InsightsGrouping.of(period.days)
            val sent = insights.payload(period, grouping, startDayOfMonth = 1, baseCurrency = "EUR")

            // then so far: the purchases of November's first 15 days, today's to now, the bill in and
            // the loan's money out, 25, 60, 33.30 and 9.99
            sent.soFar.days shouldBe pace.current.size
            sent.soFar.spent shouldBe (pace.current.last() plusOrMinus HalfCent)
            sent.soFar.spent shouldBe 128.29
            // set against October's by the 15th: 12, 550, 80 and 45.50
            val sameDay = sent.soFar.lastMonth!!
            sameDay.day shouldBe pace.comparedTo
            sameDay.spent shouldBe (pace.previous[pace.current.lastIndex] plusOrMinus HalfCent)
            sameDay.spent shouldBe 687.5
            // How long the balance lasts: at the average of October's 1,187.50 and August's 800, every
            // expense counted and September having none
            sent.balance.runway shouldBe onMonth.runway
            onMonth.runway shouldBe Runway(months = 4_500.0 / 993.75, monthly = 993.75, over = 2)
        }

    @Test
    fun `each month's habits are the same in what Insights sends as on the net worth screen and on Trends`() =
        runTest {
            // given: from August 1st to today, November 15th
            transactions = sinceAugust

            // when: Insights' page sends the months since August, a month at a time, and Trends shows
            // the last 6 months
            val period = insights.period(on(day = 1, month = 8, hour = 0), null)
            val grouping = InsightsGrouping.of(period.days)
            val sent = insights.payload(period, grouping, startDayOfMonth = 1, baseCurrency = "EUR")
            val onTrends = trends.trends(TrendsRange.SixMonths, startDayOfMonth = 1, baseCurrency = Eur).months

            // then each month's purchases by choice, the typical one, its fixed spending and its
            // spending by choice are Trends' month's: November's so far, to now
            Months.forEach { (key, shown) ->
                val trend = onTrends.single { it.period == shown }
                sent.lookup("purchases.$key") shouldBe FigureValue.Count(trend.habits.purchases.toDouble())
                sent.lookup("typical.$key") shouldBe trend.habits.typical?.let { FigureValue.Amount(cents(it)) }
                sent.lookup("fixed.$key") shouldBe FigureValue.Amount(cents(trend.fixed))
                sent.lookup("chosen.$key") shouldBe FigureValue.Amount(cents(trend.habits.spent))
            }
            // and a finished month's are the net worth screen's: August's and October's. September
            // had no spending, so the screen shows it no habits; the running month's fixed spending
            // there counts the bills still due as well, so November is set against Trends' alone.
            listOf("2026-08" to August, "2026-10" to October).forEach { (key, shown) ->
                val onMonth = month.detail(shown, startDayOfMonth = 1, baseCurrency = "EUR").habits!!
                sent.lookup("purchases.$key") shouldBe FigureValue.Count(onMonth.purchases.toDouble())
                sent.lookup("typical.$key") shouldBe onMonth.median?.let { FigureValue.Amount(cents(it)) }
                sent.lookup("fixed.$key") shouldBe FigureValue.Amount(cents(onMonth.fixed.amount))
                sent.lookup("chosen.$key") shouldBe FigureValue.Amount(cents(onMonth.flexible.amount))
            }
            month.detail(September, startDayOfMonth = 1, baseCurrency = "EUR").habits shouldBe null
            // By choice: August's one purchase, none in September, October's 12, 80, 45.50 and 300,
            // and November's 25, 33.30 and 9.99 so far, the one dated later today not yet
            grouping shouldBe InsightsGrouping.Month
            sent.bucketHabits.purchases shouldBe listOf(1, 0, 4, 3)
            sent.bucketHabits.typical shouldBe listOf(800.0, null, 62.75, 25.0)
            sent.bucketHabits.chosen shouldBe listOf(800.0, 0.0, 437.5, 68.29)
            // Fixed: October's bill and November's; the loans' repayments are in spending alone, and
            // the savings box's purchase is nowhere
            sent.bucketHabits.fixed shouldBe listOf(0.0, 0.0, 550.0, 60.0)
            sent.lookup("spending.2026-10") shouldBe FigureValue.Amount(550.0 + 437.5 + 200.0)
        }

    @Test
    fun `the categories' changes over 3 months are the same in what Insights sends as on Trends`() = runTest {
        // given: tracked from May 1st
        transactions = sinceMay

        // when: whatever period Insights' page sends, and Trends
        val range = October.toRange(1, TestTimeConverter(), FixedTime)
        val period = insights.period(range.from, range.to)
        val sent = insights.payload(period, InsightsGrouping.of(period.days), startDayOfMonth = 1, baseCurrency = "EUR")
        val onTrends = trends.trends(TrendsRange.ThreeMonths, startDayOfMonth = 1, baseCurrency = Eur).changes

        // then August to October against May to July, a month on average
        val shifts = sent.shifts!!
        shifts.before.first shouldBe LocalDate.of(2026, 5, 1)
        shifts.before.last shouldBe LocalDate.of(2026, 7, 31)
        shifts.after.first shouldBe LocalDate.of(2026, 8, 1)
        shifts.after.last shouldBe LocalDate.of(2026, 10, 31)
        // the categories that changed the most first, as Trends lists them
        shifts.items.map { it.name } shouldBe onTrends.map { it.category?.name?.value ?: "Unspecified" }
        shifts.items.map { it.name } shouldBe listOf("Transport", "Eating out", "Groceries", "Unspecified")
        shifts.items.zip(onTrends).forEach { (shift, shown) ->
            shift.before shouldBe cents(shown.before)
            shift.after shouldBe cents(shown.average)
            shift.change shouldBe shown.change
        }
        // Transport from 100 a month to 50, Eating out new, Groceries from 100 to 120: the loan's
        // money, the savings box's purchase and November's left out
        shifts.items.map { it.before } shouldBe listOf(100.0, 0.0, 100.0, 45.0)
        shifts.items.map { it.after } shouldBe listOf(50.0, 30.0, 120.0, 45.0)
        shifts.items[0].change shouldBe (-0.5 plusOrMinus Tiny)
        shifts.items[1].change shouldBe null
        shifts.items[2].change shouldBe (0.2 plusOrMinus Tiny)
    }

    private companion object {
        const val Tiny = 1e-9
        const val HalfCent = 0.005
        val Eur = AssetCode.unsafe("EUR")
        val August = TimePeriod(month = Month.fromMonthValue(8), year = 2026)
        val September = TimePeriod(month = Month.fromMonthValue(9), year = 2026)
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)

        // The months since August by their buckets' keys.
        val Months = listOf("2026-08" to August, "2026-09" to September, "2026-10" to October, "2026-11" to November)

        val Bank = account("Bank", n = 1, inBalance = true)
        val Hidden = account("Savings box", n = 2, inBalance = false)

        val Groceries = category("Groceries", n = 1)
        val Transport = category("Transport", n = 2)
        val EatingOut = category("Eating out", n = 3)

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

        fun category(name: String, n: Long) = Category(
            id = CategoryId(UUID(2L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            color = ColorInt(0),
            icon = null,
            orderNum = n.toDouble(),
        )

        // The [day] of 2026's [month], October unless another, at 1 PM unless another [hour], in UTC.
        fun on(day: Int, month: Int = 10, hour: Int = 13): Instant =
            LocalDateTime.of(2026, month, day, hour, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            account: Account = Bank,
            recurring: Boolean = false,
            loan: Boolean = false,
            month: Int = 10,
            hour: Int = 13,
            leftOut: Boolean = false,
            category: Category? = null,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = category?.id,
            time = on(day, month, hour),
            settled = true,
            metadata = Metadata.copy(
                recurringRuleId = if (recurring) UUID(8L, 8L) else null,
                loanId = if (loan) UUID(7L, 7L) else null,
                leftOut = leftOut,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun income(day: Int, amount: Double, month: Int = 10) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = on(day, month),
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
