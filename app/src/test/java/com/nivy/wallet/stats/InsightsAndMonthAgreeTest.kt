package com.nivy.wallet.stats

import arrow.core.None
import com.nivy.balance.detail.EarlierOver
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.ConsumerPrices
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.insights.FigureValue
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.insights.LowestBalance
import com.nivy.domain.usecase.insights.MonthsOver
import com.nivy.domain.usecase.insights.cents
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.wallet.data.model.Month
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
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Insights sends a month's totals and habits under the names the Balance page's month shows
 * them by, and this month so far and how long the balance lasts as the screen counts them. Insights'
 * payload is built in the shared domain and the month on the Balance page is a feature's, as
 * Trends is, none calling another, so this is where the same months are put through them, as
 * Insights' page puts a period through: what came in, what went out, the share of it saved, and the
 * habit tiles' purchases and days, are the same in what's sent as on the screen; so are the running
 * month's pace against the month before and the runway. Each month's purchases by choice, the
 * typical one, its fixed spending and its spending by choice are the screen's and Trends' months',
 * and the categories' changes over 3 months are Trends' biggest changes. What's spent and left of
 * the running month's spending money is the screen's Free to spend, the balance ahead ends where
 * the screen's month does and goes as low on the same day, and a budget's spending in each finished
 * month is what the screen's month shows it spent.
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

    // November to today, the 15th: the salary paid in, a bill a planned payment paid, purchases by
    // choice, one dated later today and a card's dated the 22nd, when it's charged, a loan's
    // repayment, and a purchase in the savings box, out of the balance.
    private val november = listOf(
        income(day = 1, amount = 4_000.0, month = 11),
        expense(day = 2, amount = 40.0, month = 11),
        expense(day = 5, amount = 600.0, month = 11, recurring = true),
        expense(day = 9, amount = 150.0, month = 11, loan = true),
        expense(day = 12, amount = 85.5, month = 11),
        expense(day = 13, amount = 70.0, month = 11, account = Hidden),
        expense(day = 15, amount = 12.0, month = 11, hour = 8),
        expense(day = 15, amount = 30.0, month = 11, hour = 18),
        expense(day = 22, amount = 45.0, month = 11),
    )

    // Planned and unpaid: a payment overdue since November 10th, the rent on the 18th, one on a card,
    // due in October and charged on November 20th, and income on the 25th; one overdue since October,
    // one a card charges in December and one due in December aren't November's.
    private val plannedInNovember = listOf(
        expense(day = 10, amount = 20.0, month = 11, settled = false),
        expense(day = 18, amount = 1_800.0, month = 11, settled = false),
        income(day = 25, amount = 1_500.0, month = 11, settled = false),
        expense(day = 25, amount = 70.0, settled = false, card = Visa),
        expense(day = 28, amount = 50.0, settled = false),
        expense(day = 19, amount = 90.0, month = 11, settled = false, card = Visa),
        expense(day = 2, amount = 300.0, month = 12, settled = false),
    )

    private var transactions = october
    private var planned = emptyList<Transaction>()
    private var budgets = emptyList<Budget>()

    // The salary set in the settings, and the month Budgets carries earlier months over from: none
    // unless a test sets them.
    private var salary = 0.0
    private var carrySince: YearMonth? = null

    // What the bank, the one account in the balance, holds now: nothing, but where the runway and the
    // balance ahead are compared.
    private var held = BigDecimal.ZERO

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            planned.filter { it.time in from..to }
        }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it is Income && it.time in from..to }
        }
        coEvery { findFirstPaidTime() } answers { transactions.minOf { it.time } }
        // What the purchase dated later today moves the accounts by, which Trends' outlook reads:
        // not what's compared here.
        coEvery { balanceChanges(any(), any()) } returns emptyList()
    }
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findAll() } returns listOf(Bank, Hidden)
    }
    private val categoryRepository = mockk<CategoryRepository> {
        coEvery { findAll() } returns listOf(Groceries, Transport, EatingOut)
    }
    private val budgetRepository = mockk<BudgetRepository> {
        coEvery { findAll() } answers { budgets }
    }

    // The balance is the bank's, as the wallet's balance and the screen's holdings both have it: what
    // it holds now, and at another time what its transactions dated in between moved it by too.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balance(any(), any()) } answers { held }
        coEvery { balances(any(), any()) } answers {
            secondArg<List<Instant>>().map { at -> held.toDouble() + bankMoved(Now, at) - bankMoved(at, Now) }
        }
    }
    private val accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers {
            AccountBalanceDetails(firstArg(), if (firstArg<Account>() == Bank) held else BigDecimal.ZERO)
        }
        coEvery { balances(any(), any()) } answers {
            firstArg<List<Account>>().map { account ->
                secondArg<List<Instant>>().map {
                    AccountBalanceDetails(account, if (account == Bank) held else BigDecimal.ZERO)
                }
            }
        }
    }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val preferences = mockk<AppPreferences> {
        every { dateFormat } returns flowOf(DateDisplayFormat.Default)
        coEvery { salary() } answers { salary }
        coEvery { settings() } returns null
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { carrySince() } answers { carrySince }
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(Visa) },
            timeConverter = TestTimeConverter(),
        ),
    )

    // The running month's split, which the screen's Free to spend and what Insights sends count from.
    private val monthSplit = MonthSplitUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        exchangeUseCase = exchangeUseCase,
        appPreferences = preferences,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    private val carriedOver = CarriedOverUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplit,
        appPreferences = preferences,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    private val month = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = budgetRepository,
        walletBalanceUseCase = walletBalanceUseCase,
        accountBalanceUseCase = accountBalanceUseCase,
        monthSplitUseCase = monthSplit,
        carriedOverUseCase = carriedOver,
        exchangeUseCase = exchangeUseCase,
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val insights = InsightsPayloadUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = budgetRepository,
        loanRepository = mockk<LoanRepository> { coEvery { findAll() } returns emptyList() },
        walletBalanceUseCase = walletBalanceUseCase,
        monthSplitUseCase = monthSplit,
        carriedOverUseCase = carriedOver,
        exchangeUseCase = exchangeUseCase,
        appPreferences = preferences,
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
    fun `a month's totals and habits are the same in what Insights sends as on the Balance page`() = runTest {
        // when: October, as the Balance page shows it, and as Insights' page sends it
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

            // when: November, as the Balance page shows it, and whatever period Insights' page sends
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
    fun `each month's habits are the same in what Insights sends as on the Balance page and on Trends`() =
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
            // and a finished month's are the Balance page's: August's and October's. September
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

    @Test
    fun `what's left to spend and the balance ahead are the same in what Insights sends as on the screen`() =
        runTest {
            // given: a salary of 4,000.00 set, and in the bank what its transactions so far come to
            transactions = november
            planned = plannedInNovember
            salary = 4_000.0
            held = BigDecimal("3112.50")

            // when: November, as the Balance page shows it, and whatever period Insights' page sends
            val onMonth = month.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
            val range = October.toRange(1, TestTimeConverter(), FixedTime)
            val period = insights.period(range.from, range.to)
            val grouping = InsightsGrouping.of(period.days)
            val sent = insights.payload(period, grouping, startDayOfMonth = 1, baseCurrency = "EUR")

            // then what's spent of the spending money and what's left are Free to spend's: the
            // purchases by choice out of the bank, 40, 85.50, 12 and 30 today, and the card's 45
            // charged on the 22nd, of the salary less the bill paid and the 3 still due, 1,510.00
            val free = onMonth.freeToSpend!!
            val split = sent.split!!
            split.spent shouldBe cents(free.spent)
            split.left shouldBe cents(free.left)
            split.daysLeft shouldBe free.daysLeft
            split.leftADay shouldBe cents(free.perDay)
            split.spendingMoney shouldBe 1_510.0
            split.spent shouldBe 212.5
            split.chargedLater shouldBe 45.0
            split.left shouldBe 1_297.5
            split.daysLeft shouldBe 15
            split.leftADay shouldBe 86.5
            // and the balance ahead is the screen's month's, a day at a time: down by what's dated
            // later today, the payment overdue, the rent and what the card charges, to 1,147.50 on the
            // 22nd, then up by the income planned for the 25th, to 2,647.50 on the month's last day
            onMonth.balances.size shouldBe 30
            val ahead = sent.ahead!!
            ahead.until shouldBe "Nov 30"
            ahead.end shouldBe cents(onMonth.balances.last())
            ahead.end shouldBe 2_647.5
            val lowest = onMonth.lowest!!
            ahead.lowest shouldBe LowestBalance(cents(lowest.amount), "Nov 22")
            lowest.day shouldBe LocalDate.of(2026, 11, 22)
            lowest.amount shouldBe (1_147.5 plusOrMinus Tiny)
        }

    @Test
    fun `what earlier months went over takes the same from what's left in what Insights sends as on the screen`() =
        runTest {
            // given: a salary of 4,000.00 set, and October carried over: 4,200.00 spent by choice of
            // the 3,950.00 its payment still due leaves
            transactions = november + expense(day = 20, amount = 4_200.0)
            planned = plannedInNovember
            salary = 4_000.0
            val october = YearMonth.of(2026, 10)
            carrySince = october

            // when
            val free = month.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").freeToSpend!!
            val range = November.toRange(1, TestTimeConverter(), FixedTime)
            val period = insights.period(range.from, range.to)
            val grouping = InsightsGrouping.of(period.days)
            val split = insights.payload(period, grouping, startDayOfMonth = 1, baseCurrency = "EUR").split!!

            // then: 250.00 less than November's own 1,297.50, over the 15 days left
            free.over shouldBe EarlierOver(amount = 250.0, first = october, last = october)
            split.over shouldBe MonthsOver(amount = 250.0, first = october, last = october, name = "October")
            split.left shouldBe cents(free.left)
            split.left shouldBe 1_047.5
            split.leftADay shouldBe cents(free.perDay)
            split.leftADay shouldBe 69.83
        }

    @Test
    fun `a budget's spending in each finished month is the same in what Insights sends as on the screen`() = runTest {
        // given: tracked from May 1st, a groceries budget of every account and one of the bank's expenses
        transactions = sinceMay
        budgets = listOf(
            budget("Food", amount = 110.0, order = 0.0, categories = listOf(Groceries)),
            budget("Bank", amount = 400.0, order = 1.0, accounts = listOf(Bank)),
        )

        // when: Insights' page sends the months since May, a month at a time
        val period = insights.period(on(day = 1, month = 5, hour = 0), null)
        val sent = insights.payload(period, InsightsGrouping.of(period.days), startDayOfMonth = 1, baseCurrency = "EUR")

        // then each finished month's is what the Balance page's month shows each budget spent
        (5..10).forEach { n ->
            val shown = month.detail(monthOf(n), startDayOfMonth = 1, baseCurrency = "EUR").budgets
            shown.size shouldBe 2
            shown.forEachIndexed { i, budget ->
                sent.lookup("budget.${i + 1}.2026-%02d".format(n)) shouldBe FigureValue.Amount(cents(budget.spent))
            }
        }
        // Groceries of every account, the savings box's in September too; every expense of the bank's,
        // the loan's money in August among them, the savings box's not; November's so far
        sent.budgets!!.items.map { it.byBucket } shouldBe listOf(
            listOf(100.0, 100.0, 100.0, 120.0, 219.0, 120.0, 500.0),
            listOf(445.0, 145.0, 145.0, 445.0, 245.0, 245.0, 500.0),
        )
    }

    // What the bank's paid transactions dated after [from], to [to], moved it by.
    private fun bankMoved(from: Instant, to: Instant): Double = transactions
        .filter { it.time > from && it.time <= to }
        .sumOf {
            when {
                it is Income && it.account == Bank.id -> it.value.amount.value
                it is Expense && it.account == Bank.id -> -it.value.amount.value
                else -> 0.0
            }
        }
}
