package com.nivy.balance.usecase

import arrow.core.None
import arrow.core.Some
import com.nivy.balance.detail.Holding
import com.nivy.balance.detail.UnusualCategory
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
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
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.spending.Runway
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class MonthDetailUseCaseTest {
    private val accounts = mutableListOf(Bank, Card, Hidden)
    private val held = mutableMapOf(Bank to 5_000.0, Card to -550.0, Hidden to 300.0)
    private val transactions = mutableListOf(
        // Paid by today, November 9th.
        income(day = 3, amount = 1_650.0, title = "Salary"),
        expense(day = 5, amount = 130.30, title = "Home goods", category = Shopping),
        // Bought on Saturday the 7th in the evening, charged on the 9th.
        expense(day = 9, hour = 10, amount = 20.0, title = "Lidl", account = Card, bought = at(7, 20)),
        expense(day = 4, amount = 99.0, title = "Kept apart", account = Hidden),
        expense(day = 6, amount = 300.0, title = "Loan back", loan = true),
        // October.
        expense(day = 2, month = 10, amount = 200.0, title = "Sofa", category = Shopping),
        expense(day = 5, month = 10, amount = 50.0, title = "Groceries"),
        // Planned: overdue since the 2nd, then three ahead.
        expense(day = 2, amount = 15.0, title = "Parking fine", paid = false),
        expense(day = 10, amount = 35.0, title = "Gym", paid = false),
        income(day = 20, amount = 100.0, title = "Refund", paid = false),
        expense(day = 25, amount = 550.0, title = "Card bill", paid = false),
    )
    private val budgets = mutableListOf(budget("Total", 1_500.0))
    private var salary = 0.0
    private var fromIncome = false
    private var setAside = 0.0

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
        // The paid transfers by the day they were made: one paid by card is dated when it's charged.
        coEvery { findAllTransfersMadeBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter {
                it is Transfer && it.settled && (it.metadata.purchaseDateTime ?: it.time) in from..to
            }
        }
        // The received incomes by the day they were due, or, never planned, the day they came in.
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter {
                it is Income && it.settled && (it.metadata.paidForDateTime ?: it.time) in from..to
            }
        }
    }

    // The wallet's balance is 10,000 euros before any of these, plus what was paid by then in
    // the accounts in the balance.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balances(any(), any()) } answers {
            val included = accounts.filter { it.includeInBalance }.map { it.id }.toSet()
            val paid = transactions.filter { it.settled && it.account() in included }
            secondArg<List<Instant>>().map { to ->
                StartingBalance + paid.filter { it.time <= to }.sumOf { it.signed() }
            }
        }
    }

    private val accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers {
            val account = firstArg<Account>()
            AccountBalanceDetails(account, BigDecimal.valueOf(held.getValue(account)))
        }
    }

    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } answers { fromIncome }
        coEvery { settings() } answers {
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = setAside)
        }
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val useCase = useCase(FixedTime)

    // The detail as seen at [time]: the month's split is worked out from the same fakes.
    private fun useCase(time: FixedTimeProvider) = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts.toList() } },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns listOf(Shopping, Groceries) },
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } answers { budgets.toList() } },
        walletBalanceUseCase = walletBalanceUseCase,
        accountBalanceUseCase = accountBalanceUseCase,
        monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = transactionRepository,
            countedDueUseCase = countedDueUseCase,
            exchangeUseCase = exchangeUseCase,
            appPreferences = appPreferences,
            timeProvider = time,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        carriedOverUseCase = mockk<CarriedOverUseCase> {
            coEvery { carriedInto(any(), any(), any(), any(), any()) } returns null
        },
        exchangeUseCase = exchangeUseCase,
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the balance is the wallet's day by day up to today, then steps with what's due`() = runTest {
        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.days.size shouldBe 30
        detail.today shouldBe LocalDate.of(2026, 11, 9)
        detail.actualPoints shouldBe 9
        detail.balances[1] shouldBe (9_750.0 plusOrMinus Cent)
        detail.balances[8] shouldBe (10_949.70 plusOrMinus Cent)
        // The fine overdue and the gym on the 10th, the refund on the 20th, the card's bill on the 25th.
        detail.balances[9] shouldBe (10_899.70 plusOrMinus Cent)
        detail.balances[19] shouldBe (10_999.70 plusOrMinus Cent)
        detail.balances[29] shouldBe (10_449.70 plusOrMinus Cent)
        detail.sinceStart!! shouldBe (1_199.70 plusOrMinus Cent)
        detail.lowest!!.day shouldBe LocalDate.of(2026, 11, 25)
        detail.lowest.amount shouldBe (10_449.70 plusOrMinus Cent)
    }

    @Test
    fun `what's planned on an account out of the balance never moves it, and coming up still has it`() = runTest {
        // given
        val without = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
        transactions += expense(20, 200.0, "Kept apart", account = Hidden, paid = false, recurring = true)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.balances shouldBe without.balances
        detail.lowest shouldBe without.lowest
        detail.outlook shouldBe without.outlook
        detail.habits!!.fixed shouldBe without.habits!!.fixed
        detail.plannedDays shouldBe without.plannedDays
        detail.comingUp.map { it.title } shouldBe listOf("Gym", "Refund", "Kept apart", "Card bill")
    }

    @Test
    fun `a planned transfer out of the balance lowers it from its day, one within it doesn't`() = runTest {
        // given
        val without = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
        transactions += transfer(day = 28, from = Bank, to = Hidden, amount = 300.0, paid = false)
        transactions += transfer(day = 12, from = Bank, to = Card, amount = 50.0, paid = false)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.balances.take(27) shouldBe without.balances.take(27)
        detail.balances.drop(27).forEach { it shouldBe (10_149.70 plusOrMinus Cent) }
        detail.lowest!!.day shouldBe LocalDate.of(2026, 11, 28)
        detail.habits!!.fixed shouldBe without.habits!!.fixed
    }

    @Test
    fun `coming up is what's due from today, the soonest first, and the overdue isn't`() = runTest {
        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.comingUp.map { it.title } shouldBe listOf("Gym", "Refund", "Card bill")
        detail.comingUp.map { it.amount } shouldBe listOf(-35.0, 100.0, -550.0)
        detail.comingUp.map { it.type } shouldBe
            listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.EXPENSE)
        detail.comingUp.first().account shouldBe Bank
        detail.moreComingUp shouldBe 0
        detail.plannedDays shouldBe setOf(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 25))
    }

    @Test
    fun `with a salary set, free to spend is what's left of the spending money for the days left`() = runTest {
        // given the Budget tab's sample month, seen on November 15th
        salary = 2_000.0
        setAside = 400.0
        accounts += Broker
        held[Broker] = 300.0
        transactions.clear()
        transactions += listOf(
            income(day = 1, amount = 2_000.0, title = "Salary"),
            expense(day = 1, amount = 400.0, title = "Rent", recurring = true),
            expense(day = 5, amount = 25.0, title = "Phone", recurring = true),
            expense(day = 10, amount = 40.0, title = "Internet", recurring = true),
            expense(day = 3, amount = 70.0, title = "Lidl", category = Groceries),
            expense(day = 12, amount = 48.40, title = "Lidl", category = Groceries, account = Card),
            expense(day = 7, amount = 62.30, title = "Dinner"),
            expense(day = 14, amount = 24.0, title = "Cinema"),
            expense(day = 15, amount = 14.50, title = "Bus"),
            transfer(day = 2, from = Bank, to = Broker, amount = 300.0),
            expense(day = 22, amount = 60.0, title = "Electricity", recurring = true, paid = false),
            expense(day = 20, amount = 35.0, title = "Gym", recurring = true, paid = false),
        )

        // when
        val detail = useCase(Fifteenth).detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then: 560 of bills, 300 invested and 400 set aside leave 740 of spending money, of which
        // 219.20 went by choice.
        val free = detail.freeToSpend!!
        free.spent shouldBe (219.20 plusOrMinus Cent)
        free.left shouldBe (520.80 plusOrMinus Cent)
        free.perDay shouldBe (34.72 plusOrMinus Cent)
        free.daysLeft shouldBe 15
        detail.needsSalary shouldBe false
    }

    @Test
    fun `without a salary there's nothing to spend from, and the month asks for one`() = runTest {
        // given no budget either
        budgets.clear()

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.freeToSpend.shouldBeNull()
        detail.needsSalary shouldBe true
    }

    @Test
    fun `with the salary taken from each month's income, the month asks for none, even before any comes in`() =
        runTest {
            // given nothing come in in November, nor planned
            fromIncome = true
            transactions.removeAll { it is Income }

            // when
            val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

            // then
            detail.needsSalary shouldBe false
            detail.freeToSpend.shouldBeNull()
        }

    @Test
    fun `a total budget alone gives nothing to spend from`() = runTest {
        // given the total budget of 1,500 the month starts with, and no salary

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.freeToSpend.shouldBeNull()
        detail.needsSalary shouldBe true
    }

    @Test
    fun `a month that isn't the current one has nothing to spend, and asks for nothing`() = runTest {
        // given
        salary = 2_000.0

        // when
        val months = listOf(October, December).map { useCase.detail(it, startDayOfMonth = 1, baseCurrency = "EUR") }

        // then
        months.forEach { detail ->
            detail.freeToSpend.shouldBeNull()
            detail.needsSalary shouldBe false
        }
    }

    @Test
    fun `on the month's last day nothing is left to spend, and nothing is asked`() = runTest {
        // given
        salary = 2_000.0

        // when
        val detail = useCase(LastDay).detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.today shouldBe LocalDate.of(2026, 11, 30)
        detail.freeToSpend.shouldBeNull()
        detail.needsSalary shouldBe false

        // and without a salary either
        salary = 0.0
        useCase(LastDay).detail(November, startDayOfMonth = 1, baseCurrency = "EUR").needsSalary shouldBe false
    }

    @Test
    fun `each budget's spending in the month, in the budgets' order, as Budgets counts it`() = runTest {
        // given
        budgets += budget("Shopping", 100.0, categories = listOf(Shopping))
        budgets += budget("Card", 50.0, accounts = listOf(Card))

        // when
        val listed = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").budgets

        // then
        listed.map { it.name } shouldBe listOf("Total", "Shopping", "Card")
        listed.map { it.limit } shouldBe listOf(1_500.0, 100.0, 50.0)
        listed[0].spent shouldBe (549.30 plusOrMinus Cent)
        listed[1].spent shouldBe (130.30 plusOrMinus Cent)
        listed[2].spent shouldBe (20.0 plusOrMinus Cent)
    }

    @Test
    fun `habits are the purchases of the accounts in the balance, a loan's money left out`() = runTest {
        // when
        val habits = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").habits!!

        // then
        habits.purchases shouldBe 2
        habits.spent shouldBe (150.30 plusOrMinus Cent)
        habits.savedShare!! shouldBe ((1_650.0 - 450.30) / 1_650.0 plusOrMinus Cent)
        // Of the first nine days of October, 200 went on shopping.
        habits.categories.first { it.category == Shopping }.change!! shouldBe
            ((130.30 - 200.0) / 200.0 plusOrMinus Cent)
    }

    @Test
    fun `a card's purchase counts on the day it's charged, and was made when it was bought`() = runTest {
        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.spentByPoint[8] shouldBe (20.0 plusOrMinus Cent)
        detail.habits!!.byWeekday[DayOfWeek.SATURDAY.ordinal] shouldBe (20.0 plusOrMinus Cent)
        detail.habits.timeOfDay!![Evening] shouldBe (20.0 / 150.30 plusOrMinus Cent)
    }

    @Test
    fun `the pace is set against as many days of the month before`() = runTest {
        // when
        val pace = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").pace!!

        // then
        pace.previousMonth shouldBe Month.fromMonthValue(10)
        pace.comparedTo shouldBe LocalDate.of(2026, 10, 9)
        pace.current.size shouldBe 9
        pace.current[4] shouldBe (130.30 plusOrMinus Cent)
        pace.current.last() shouldBe (150.30 plusOrMinus Cent)
        pace.previous.size shouldBe 31
        pace.previous[8] shouldBe (250.0 plusOrMinus Cent)
    }

    @Test
    fun `what's owned and owed, and how long it lasts at the last months' spending`() = runTest {
        // given October tracked from its first day, by what's kept apart
        transactions += expense(day = 1, month = 10, amount = 99.0, title = "Kept apart", account = Hidden)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.holdings.assets shouldBe listOf(Holding(Bank, 5_000.0))
        detail.holdings.debts shouldBe listOf(Holding(Card, -550.0))
        detail.holdings.balance shouldBe (4_450.0 plusOrMinus Cent)
        // Only October, of the three months before, had spending.
        detail.runway shouldBe Runway(months = 4_450.0 / 250.0, monthly = 250.0, over = 1)
    }

    @Test
    fun `amounts in another currency count at its rate, and without a rate are left out`() = runTest {
        // given
        val travel = account("Travel", n = 4, currency = "USD")
        accounts += travel
        held[travel] = 100.0
        transactions += expense(day = 8, amount = 50.0, title = "Museum", account = travel)
        coEvery { exchangeUseCase.convert(PositiveValue(PositiveDouble.unsafe(1.0), Usd), Eur) } returns
            Some(PositiveValue(PositiveDouble.unsafe(0.9), Eur))

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.holdings.assets shouldBe listOf(Holding(Bank, 5_000.0), Holding(travel, 90.0))
        detail.habits!!.spent shouldBe (150.30 + 45.0 plusOrMinus Cent)

        // given no rate
        coEvery { exchangeUseCase.convert(any<PositiveValue>(), any()) } returns None

        // when
        val unrated = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        unrated.holdings.assets shouldBe listOf(Holding(Bank, 5_000.0))
        unrated.habits!!.spent shouldBe (150.30 plusOrMinus Cent)
    }

    @Test
    fun `a month spent only where there's no rate tells no habits`() = runTest {
        // given every purchase this month made in dollars, with no rate to euros
        val travel = account("Travel", n = 4, currency = "USD")
        accounts += travel
        held[travel] = 100.0
        transactions.removeAll { it is Expense && it.settled }
        transactions += expense(day = 3, amount = 12.0, title = "Lunch", account = travel)
        transactions += expense(day = 4, amount = 30.0, title = "Groceries", account = travel)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.habits shouldBe null
    }

    @Test
    fun `a month gone by has no today, nothing coming up and nothing left to spend`() = runTest {
        // when
        val detail = useCase.detail(October, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.days.size shouldBe 31
        detail.today.shouldBeNull()
        detail.actualPoints shouldBe 31
        detail.balances.last() shouldBe (9_750.0 plusOrMinus Cent)
        detail.sinceStart.shouldBeNull()
        detail.lowest.shouldBeNull()
        detail.freeToSpend.shouldBeNull()
        detail.needsSalary shouldBe false
        detail.comingUp shouldBe emptyList()
        detail.plannedDays shouldBe emptySet()
        detail.habits!!.purchases shouldBe 2
        detail.pace!!.previousMonth shouldBe Month.fromMonthValue(9)
        detail.outlook.shouldBeNull()
        detail.unusual.shouldBeNull()
    }

    @Test
    fun `a month ahead is all planned, and has no habits yet`() = runTest {
        // when
        val detail = useCase.detail(December, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.actualPoints shouldBe 0
        detail.today.shouldBeNull()
        // All that's due from November's start has gone by then.
        detail.balances.first() shouldBe (10_449.70 plusOrMinus Cent)
        detail.habits.shouldBeNull()
        detail.pace.shouldBeNull()
        detail.freeToSpend.shouldBeNull()
    }

    @Test
    fun `a month ahead has coming up what's due in it, not what's due before it`() = runTest {
        // given November's payments, and seven of December's
        transactions += (4..10).map { day ->
            expense(day = day, month = 12, amount = 35.0, title = "December $day", paid = false)
        }

        // when
        val detail = useCase.detail(December, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.comingUp.map { it.title } shouldBe (4..8).map { "December $it" }
        detail.moreComingUp shouldBe 2
        // The balance steps from what November's leave, all the same.
        detail.balances.first() shouldBe (10_449.70 plusOrMinus Cent)
    }

    @Test
    fun `a range of days ahead has coming up what's due in it`() = runTest {
        // when, seen on November 9th
        val detail = useCase.detail(range(start(11, 15), end(11, 22)), startDayOfMonth = 1, baseCurrency = "EUR")

        // then neither the gym on the 10th nor the card's bill on the 25th
        detail.comingUp.map { it.title } shouldBe listOf("Refund")
    }

    @Test
    fun `the outlook spends ahead as the everyday days before did, on top of what's planned`() = runTest {
        // given a salary, 10 euros of everyday spending each day from October 2nd to yesterday, and a bill
        salary = 2_000.0
        transactions.removeAll { it is Expense && it.settled && it.time.isBefore(at(9, 0)) }
        transactions += (2..31).map { day -> expense(day = day, month = 10, amount = 10.0, title = "Bakery") }
        transactions += (1..8).map { day -> expense(day = day, amount = 10.0, title = "Bakery") }
        transactions += expense(day = 15, month = 10, amount = 40.0, title = "Phone", recurring = true)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then every day ahead spends the 10 euros, and the bill was no everyday spending
        val outlook = detail.outlook!!
        outlook.perDay shouldBe (10.0 plusOrMinus Cent)
        outlook.balances.size shouldBe 22
        outlook.balances.first().likely shouldBe (detail.balances[8] plusOrMinus Cent)
        outlook.balances.forEachIndexed { step, band ->
            band.likely shouldBe (detail.balances[8 + step] - 10.0 * step plusOrMinus Cent)
            band.low shouldBe (band.likely plusOrMinus Cent)
            band.high shouldBe (band.likely plusOrMinus Cent)
        }
        // So far 80 of everyday spending and 20 on the card today; the fine overdue, the gym and the
        // card's bill to come.
        val spentSoFar = 80.0 + 20.0
        outlook.spending.first().likely shouldBe (spentSoFar + 15.0 plusOrMinus Cent)
        outlook.spending.last().likely shouldBe (spentSoFar + 15.0 + 35.0 + 550.0 + 210.0 plusOrMinus Cent)
        outlook.left!!.likely shouldBe (detail.freeToSpend!!.left - 210.0 plusOrMinus Cent)
        outlook.lowest!!.day shouldBe LocalDate.of(2026, 11, 30)
    }

    @Test
    fun `the outlook spreads as the days before did, and holds still all day`() = runTest {
        // when
        val outlook = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").outlook!!

        // then
        outlook.balances.forEach { band ->
            band.low shouldBeLessThanOrEqualTo band.likely
            band.likely shouldBeLessThanOrEqualTo band.high
        }
        outlook.balances.last().high shouldBeLessThan outlook.balances.last().low + 1_000.0
        useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").outlook shouldBe outlook
    }

    @Test
    fun `there's no outlook without four weeks since the first paid transaction`() = runTest {
        // given nothing paid before November
        transactions.removeAll { it.time.isBefore(at(1, 0)) }

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.outlook.shouldBeNull()
    }

    @Test
    fun `what stands out is set against the months since the first paid transaction`() = runTest {
        // given, from May 1st to October, 50 euros of groceries by the 9th and small purchases
        transactions.removeAll { it.time.isBefore(at(1, 0)) }
        transactions += (5..10).flatMap { month ->
            listOf(
                expense(day = 1, month = month, amount = 50.0, title = "Lidl", category = Groceries),
                expense(day = 12, month = month, amount = 40.0, title = "Lidl", category = Groceries),
                expense(day = 4, month = month, amount = 30.0 + month, title = "Shoes", category = Shopping),
                expense(day = 20, month = month, amount = 20.0, title = "Socks", category = Shopping),
            )
        }
        // and, by November 9th, 120 euros of groceries in purchases of the usual size
        transactions += (5..8).map { day -> expense(day = day, amount = 30.0, title = "Lidl", category = Groceries) }

        // when
        val unusual = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").unusual!!

        // then groceries took more than by the 9th of any of the 6 months; the 130.30 of home goods
        // are the biggest shopping in all of them, and the shopping this month, so it shows alone
        unusual.categories shouldBe listOf(
            UnusualCategory(Groceries, 120.0, usual = 50.0, beaten = 6, months = 6, higher = true)
        )
        unusual.purchases.map { it.title to it.since } shouldBe listOf("Home goods" to null)
        unusual.purchases.single().months shouldBe 6
    }

    @Test
    fun `what a day took says a balance too where all it has is an adjusted one`() = runTest {
        // given: one on the 7th, alone, and one on the 5th, with the home goods
        transactions += expense(day = 7, amount = 3_000.0, title = AdjustTitle)
        transactions += expense(day = 5, amount = 500.0, title = AdjustTitle)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.spentByPoint[6] shouldBe (3_000.0 plusOrMinus Cent)
        detail.spentKindByPoint shouldBe List(30) { if (it == 6) AmountKind.Mixed else AmountKind.Spending }
        detail.spentKind shouldBe AmountKind.Spending
        detail.savedKind shouldBe AmountKind.Flow
        detail.pace!!.kind shouldBe AmountKind.Spending
    }

    @Test
    fun `the share saved and what the month compares to say a balance too where all of a side is adjusted ones`() =
        runTest {
            // given: all that October spent by the 9th, and all that went out in November
            transactions.removeAll { it is Expense }
            transactions += expense(day = 7, month = 10, amount = 3_000.0, title = AdjustTitle)
            transactions += expense(day = 7, amount = 500.0, title = AdjustTitle)

            // when
            val adjusted = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")
            transactions += expense(day = 8, amount = 12.0, title = "Lunch")
            val bought = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

            // then
            adjusted.savedKind shouldBe AmountKind.Mixed
            adjusted.pace!!.kind shouldBe AmountKind.Mixed
            bought.savedKind shouldBe AmountKind.Flow
            bought.pace!!.kind shouldBe AmountKind.Mixed
        }

    @Test
    fun `the month's detail reads its paid transactions once`() = runTest {
        // when: November, whose outlook, what stands out and runway all look back months
        useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        coVerify(exactly = 1) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `a range of four months steps by month, each point's balance and spending as of its last day`() = runTest {
        // when: September to December
        val detail = useCase.detail(range(from = start(9, 1), to = end(12, 31)), 1, "EUR")

        // then
        detail.days.size shouldBe 122
        detail.step shouldBe ChartStep.Month
        detail.points shouldBe (9..12).map { LocalDate.of(2026, it, 1) }
        detail.today shouldBe LocalDate.of(2026, 11, 9)
        detail.actualPoints shouldBe 3
        // Nothing paid in September; the sofa and the groceries in October; November's to today, then
        // all that's due by December's end.
        detail.balances[0] shouldBe (10_000.0 plusOrMinus Cent)
        detail.balances[1] shouldBe (9_750.0 plusOrMinus Cent)
        detail.balances[2] shouldBe (10_949.70 plusOrMinus Cent)
        detail.balances[3] shouldBe (10_449.70 plusOrMinus Cent)
        detail.spentByPoint.size shouldBe 4
        detail.spentByPoint[0] shouldBe (0.0 plusOrMinus Cent)
        detail.spentByPoint[1] shouldBe (250.0 plusOrMinus Cent)
        detail.spentByPoint[2] shouldBe (150.30 plusOrMinus Cent)
        detail.spentByPoint[3] shouldBe (0.0 plusOrMinus Cent)
        detail.sinceStart!! shouldBe (949.70 plusOrMinus Cent)
        detail.lowest!!.day shouldBe LocalDate.of(2026, 12, 31)
        // A balance a point, and the one before the range for how it moved since, worked out at once.
        coVerify(exactly = 1) { walletBalanceUseCase.balances(any(), match { it.size == 5 }) }
    }

    @Test(timeout = 20_000)
    fun `all time starts on the first paid transaction's day, and a range without an end ends today`() = runTest {
        // when: all time, as the period picker sets it; from October 15th on; up to November's end
        val allTime = useCase.detail(range(from = null, to = FixedTime.utcNow().plusSeconds(Day)), 1, "EUR")
        val fromOnly = useCase.detail(range(from = start(10, 15), to = null), 1, "EUR")
        val toOnly = useCase.detail(range(from = null, to = end(11, 30)), 1, "EUR")

        // then
        allTime.days.first() shouldBe LocalDate.of(2026, 10, 2)
        allTime.days.last() shouldBe LocalDate.of(2026, 11, 10)
        fromOnly.days.first() shouldBe LocalDate.of(2026, 10, 15)
        fromOnly.days.last() shouldBe LocalDate.of(2026, 11, 9)
        toOnly.days.first() shouldBe LocalDate.of(2026, 10, 2)
        toOnly.days.last() shouldBe LocalDate.of(2026, 11, 30)
        toOnly.step shouldBe ChartStep.Day
    }

    @Test
    fun `a range with today in it has nothing to spend, asks for no salary and lists no budgets`() = runTest {
        // given a salary, and the total budget
        salary = 2_000.0
        val range = range(from = start(11, 1), to = end(12, 31))

        // when
        val detail = useCase.detail(range, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        detail.today shouldBe LocalDate.of(2026, 11, 9)
        detail.freeToSpend.shouldBeNull()
        detail.needsSalary shouldBe false
        detail.budgets shouldBe emptyList()

        // and without a salary either
        salary = 0.0
        useCase.detail(range, startDayOfMonth = 1, baseCurrency = "EUR").needsSalary shouldBe false
    }

    @Test
    fun `a range up to three months goes day by day with its outlook, a longer one has none`() = runTest {
        // when: October to December, and October to January
        val threeMonths = useCase.detail(range(from = start(10, 1), to = end(12, 31)), 1, "EUR")
        val january = LocalDate.of(2027, 2, 1).atStartOfDay().toInstant(ZoneOffset.UTC).minusNanos(1)
        val fourMonths = useCase.detail(range(from = start(10, 1), to = january), 1, "EUR")

        // then
        threeMonths.step shouldBe ChartStep.Day
        threeMonths.points shouldBe threeMonths.days
        threeMonths.balances.size shouldBe 92
        threeMonths.actualPoints shouldBe 40
        threeMonths.outlook.shouldNotBeNull()
        fourMonths.step shouldBe ChartStep.Month
        fourMonths.points.size shouldBe 4
        fourMonths.outlook.shouldBeNull()
    }

    private companion object {
        const val Cent = 0.01
        const val Evening = 2
        const val StartingBalance = 10_000.0
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        const val Day = 24 * 60 * 60L

        fun range(from: Instant?, to: Instant?) = TimePeriod(fromToRange = FromToTimeRange(from, to))

        fun start(month: Int, day: Int): Instant =
            LocalDate.of(2026, month, day).atStartOfDay().toInstant(ZoneOffset.UTC)

        fun end(month: Int, day: Int): Instant = start(month, day).plusSeconds(Day).minusNanos(1)

        val Bank = account("Main Bank", n = 1)
        val Card = account("Credit card", n = 2, type = AccountType.CREDIT_CARD)
        val Hidden = account("Savings box", n = 3, inBalance = false)
        val Broker = account("Broker", n = 5, type = AccountType.INVESTMENT)
        val Shopping = Category(
            id = CategoryId(UUID(9L, 1L)),
            name = NotBlankTrimmedString.unsafe("Shopping"),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )
        val Groceries = Category(
            id = CategoryId(UUID(9L, 2L)),
            name = NotBlankTrimmedString.unsafe("Groceries"),
            color = ColorInt(0),
            icon = null,
            orderNum = 1.0,
        )

        /** November 9, 2026, noon, in UTC: a Monday. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
        val Fifteenth = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val LastDay = FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0))

        fun account(
            name: String,
            n: Long,
            currency: String = "EUR",
            type: AccountType = AccountType.BANK,
            inBalance: Boolean = true,
        ) = Account(
            id = AccountId(UUID(1L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.unsafe(currency),
            color = ColorInt(0),
            icon = null,
            includeInBalance = inBalance,
            type = type,
            archived = false,
            orderNum = n.toDouble(),
        )

        fun budget(
            name: String,
            amount: Double,
            categories: List<Category> = emptyList(),
            accounts: List<Account> = emptyList(),
        ) = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            amount = PositiveDouble.unsafe(amount),
            categories = categories.map { it.id },
            accounts = accounts.map { it.id },
            orderNum = 0.0,
        )

        fun at(day: Int, hour: Int, month: Int = 11): Instant =
            LocalDateTime.of(2026, month, day, hour, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            title: String,
            month: Int = 11,
            hour: Int = 9,
            account: Account = Bank,
            category: Category? = null,
            bought: Instant? = null,
            loan: Boolean = false,
            paid: Boolean = true,
            recurring: Boolean = false,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = category?.id,
            time = at(day, hour, month),
            settled = paid,
            metadata = Metadata.copy(
                purchaseDateTime = bought,
                loanId = if (loan) UUID(7L, 7L) else null,
                recurringRuleId = if (recurring) UUID(8L, 8L) else null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun income(day: Int, amount: Double, title: String, paid: Boolean = true) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = null,
            time = at(day, 9),
            settled = paid,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), Eur),
            account = Bank.id,
        )

        fun transfer(day: Int, from: Account, to: Account, amount: Double, paid: Boolean = true) = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = at(day, 9),
            settled = paid,
            metadata = Metadata,
            fromAccount = from.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(amount), from.asset),
            toAccount = to.id,
            toValue = PositiveValue(PositiveDouble.unsafe(amount), to.asset),
        )

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun Transaction.account(): AccountId = when (this) {
            is Income -> account
            is Expense -> account
            is Transfer -> fromAccount
        }

        // The fake wallet counts amounts as they are, all of its accounts being in euros.
        fun Transaction.signed(): Double = when (this) {
            is Income -> value.amount.value
            is Expense -> -value.amount.value
            is Transfer -> 0.0
        }
    }
}
