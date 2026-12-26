package com.nivy.balance.usecase

import arrow.core.None
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.MonthLinks
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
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
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.spending.FigureTransactionsUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.Screen
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.spending.FigureKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * The Balance page's amounts against the pages they open, from the same transactions: each comes to
 * the amount tapped. Today is November 9, 2026.
 */
class MonthDetailLinksTest {
    private val transactions = mutableListOf(
        expense(day = 5, amount = 130.30, title = "Home goods", category = Shopping),
        // Bought on the 7th, charged on the 9th; then a loan's money, and an account out of the balance's.
        expense(day = 9, amount = 20.0, title = "Lidl", bought = at(day = 7)),
        expense(day = 6, amount = 300.0, title = "Loan back", loan = true),
        expense(day = 4, amount = 99.0, title = "Kept apart", account = Hidden),
        expense(day = 22, amount = 75.0, title = "Its fee", account = Hidden, bill = true, paid = false),
        expense(day = 7, amount = 900.0, title = "Sofa", category = Shopping, leftOut = true),
        expense(day = 1, amount = 400.0, title = "Rent", bill = true),
        expense(day = 2, amount = 15.0, title = "Parking permit", bill = true, paid = false),
        expense(day = 20, amount = 12.0, title = "Music", bill = true, paid = false),
        expense(day = 25, amount = 550.0, title = "Card bill", paid = false),
        // Charged on the 15th, and on December 15th.
        expense(day = 25, month = 10, amount = 18.0, title = "Cloud", bill = true, paid = false, card = Visa),
        expense(day = 21, amount = 22.0, title = "Phone", bill = true, paid = false, card = Visa),
        expense(day = 2, month = 10, amount = 200.0, title = "Desk", category = Shopping),
        expense(day = 5, month = 10, amount = 50.0, title = "Bakery"),
    )

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            transactions.filter { it.settled && it.time in firstArg<Instant>()..secondArg() }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            transactions.filter { !it.settled && it.time in firstArg<Instant>()..secondArg() }
        }
        coEvery { findFirstPaidTime() } answers { transactions.filter { it.settled }.minOfOrNull { it.time } }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } returns emptyList()
    }

    private val accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank, Hidden) }
    private val categoryRepository =
        mockk<CategoryRepository> { coEvery { findAll() } returns listOf(Shopping, Groceries) }

    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } returns 0.0
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { startDayOfMonth() } returns 1
        coEvery { settings() } returns AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(Visa) },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val useCase = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balances(any(), any()) } answers { secondArg<List<Instant>>().map { 10_000.0 } }
        },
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
            timeProvider = Running,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        carriedOverUseCase = mockk<CarriedOverUseCase> {
            coEvery { carriedInto(any(), any(), any(), any(), any()) } returns null
        },
        exchangeUseCase = exchangeUseCase,
        timeProvider = Running,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    private val figureTransactions = FigureTransactionsUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        appPreferences = appPreferences,
        exchangeUseCase = exchangeUseCase,
        timeProvider = Running,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the fixed and the flexible costs, each category and each day come to what they open`() = runTest {
        // given
        transactions += expense(day = 8, amount = 45.0, title = "Lidl", category = Groceries)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then the fixed costs count what's still due too, the overdue as well, and a card's bills as it charges them
        val habits = detail.habits!!
        habits.fixed.amount shouldBe (445.0 plusOrMinus Cent)
        opened(detail) { figure(FigureKind.Fixed, "Fixed") } shouldBe (habits.fixed.count to habits.fixed.amount)
        opened(detail) { figure(FigureKind.Chosen, "Flexible") } shouldBe
            (habits.flexible.count to habits.flexible.amount)
        habits.categories.map { it.category }.toSet() shouldBe setOf(null, Shopping, Groceries)
        habits.categories.forEach { change ->
            opened(detail) { category(FigureKind.Purchases, change.category, "") }.second shouldBe
                (change.amount plusOrMinus Cent)
        }
        detail.opensEachPoint()
    }

    @Test
    fun `a bill paid but charged by its card later in the month is in the fixed costs, and on their page`() = runTest {
        // given the cloud's bill, charged on the 15th, paid already
        val before = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR").habits!!.fixed
        transactions.removeAll { it.title?.value == "Cloud" }
        transactions += expense(
            day = 15,
            amount = 18.0,
            title = "Cloud",
            bought = at(day = 25, month = 10),
            bill = true,
            card = Visa,
        )

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        val fixed = detail.habits!!.fixed
        fixed shouldBe before
        opened(detail) { figure(FigureKind.Fixed, "Fixed") } shouldBe (fixed.count to fixed.amount)
    }

    @Test
    fun `up to now, what's overdue is in the fixed costs, on the page they open a moment later too`() = runTest {
        // when
        val lastTen = TimePeriod(lastNRange = LastNTimeRange(periodN = 10, periodType = IntervalType.DAY))
        val detail = useCase.detail(lastTen, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        val fixed = detail.habits!!.fixed
        fixed.amount shouldBe (415.0 plusOrMinus Cent)
        opened(detail) { figure(FigureKind.Fixed, "Fixed") } shouldBe (fixed.count to fixed.amount)
        detail.opensEachPoint()
    }

    @Test
    fun `a category out of the ordinary opens what was bought in it by choice, without its bills`() = runTest {
        // given 50 euros of groceries by the 9th in each of six months, then 120 and a box by subscription
        transactions += (5..10).flatMap { month ->
            listOf(1, 12).map { day ->
                expense(day = day, month = month, amount = 50.0, title = "Lidl", category = Groceries)
            }
        }
        transactions += (5..8).map { day -> expense(day = day, amount = 30.0, title = "Lidl", category = Groceries) }
        transactions += expense(day = 3, amount = 30.0, title = "Vegetable box", category = Groceries, bill = true)

        // when
        val detail = useCase.detail(November, startDayOfMonth = 1, baseCurrency = "EUR")

        // then
        val unusual = detail.unusual!!.categories.single { it.category == Groceries }
        unusual.amount shouldBe (120.0 plusOrMinus Cent)
        opened(detail) { category(FigureKind.Chosen, Groceries, "Groceries") } shouldBe (4 to unusual.amount)
    }

    @Test
    fun `a point of a longer range opens its month, from the range's first day on`() = runTest {
        // when: October 5th to January, a month a point
        val range = FromToTimeRange(from = at(day = 5, month = 10, hour = 0), to = January31)
        val detail = useCase.detail(TimePeriod(fromToRange = range), startDayOfMonth = 1, baseCurrency = "EUR")

        // then October's desk, bought on the 2nd, isn't in it
        detail.step shouldBe ChartStep.Month
        detail.spentByPoint.first() shouldBe (50.0 plusOrMinus Cent)
        detail.opensEachPoint()
    }

    private suspend fun MonthDetail.opensEachPoint() = spentByPoint.forEachIndexed { index, spent ->
        opened(this) { point(index, "Expenses", "") }.second shouldBe (spent plusOrMinus Cent)
    }

    // How many transactions the page a link of the [detail] opens lists, and what they come to.
    private suspend fun opened(detail: MonthDetail, link: MonthLinks.() -> (() -> Unit)): Pair<Int, Double> {
        val screens = mutableListOf<Screen>()
        MonthLinks(detail, named = "November 2026", converter = TestTimeConverter(), open = screens::add).link()()
        val figure = (screens.single() as FigureScreen).figure
        return figureTransactions.transactions(figure, AssetCode.EUR).let { it.count to it.total }
    }

    private companion object {
        const val Cent = 0.01
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val January31: Instant = LocalDate.of(2027, 2, 1).atStartOfDay().toInstant(ZoneOffset.UTC).minusNanos(1)

        /** Noon, moving on by a millisecond each time it's asked, as a clock does from a page's reading to a tap. */
        val Running = object : TimeProvider by FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0)) {
            private var now = at(day = 9, hour = 12)
            override fun utcNow(): Instant = now.also { now = it.plusMillis(1) }
        }

        val Bank = account("Main Bank", n = 1, inBalance = true)
        val Hidden = account("Savings box", n = 2, inBalance = false)
        val Shopping = category("Shopping", n = 1)
        val Groceries = category("Groceries", n = 2)

        // Its statement closes with the month, and it charges on the 15th of the next.
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun account(name: String, n: Long, inBalance: Boolean) = Account(
            id = AccountId(UUID(1L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = inBalance,
            type = AccountType.BANK,
            archived = false,
            orderNum = n.toDouble(),
        )

        fun category(name: String, n: Long) = Category(
            id = CategoryId(UUID(9L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            color = ColorInt(0),
            icon = null,
            orderNum = n.toDouble(),
        )

        fun at(day: Int, month: Int = 11, hour: Int = 9): Instant =
            LocalDateTime.of(2026, month, day, hour, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            title: String,
            month: Int = 11,
            account: Account = Bank,
            category: Category? = null,
            bought: Instant? = null,
            loan: Boolean = false,
            paid: Boolean = true,
            bill: Boolean = false,
            leftOut: Boolean = false,
            card: CreditCard? = null,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = category?.id,
            time = at(day, month),
            settled = paid,
            metadata = TransactionMetadata(
                recurringRuleId = if (bill) UUID(8L, 8L) else null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = bought,
                loanId = if (loan) UUID(7L, 7L) else null,
                creditCard = card?.id,
                leftOut = leftOut,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = account.id,
        )
    }
}
