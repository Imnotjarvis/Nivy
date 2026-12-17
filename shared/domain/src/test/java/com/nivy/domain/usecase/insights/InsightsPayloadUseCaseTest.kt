package com.nivy.domain.usecase.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.LoanEntity
import com.nivy.data.db.entity.LoanRecordEntity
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
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** On the real repositories over in-memory DAOs, euros the base currency, November 15, 2026 today. */
class InsightsPayloadUseCaseTest {
    private val numbers = HomeNumbers()
    private val categoryDao = FakeCategoryDao()
    private val budgetDao = FakeBudgetDao()
    private val loanDao = FakeLoanDao()
    private val loanRecordDao = FakeLoanRecordDao()
    private var salary = 0.0
    private val preferences = mockk<AppPreferences> {
        every { dateFormat } returns flowOf(DateDisplayFormat.Default)
        coEvery { salary() } answers { salary }
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { settings() } returns null
    }
    private val useCase = InsightsPayloadUseCase(
        transactionRepository = numbers.transactions,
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
        monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = numbers.transactions,
            exchangeUseCase = numbers.exchange,
            appPreferences = preferences,
            timeProvider = HomeNumbers.Today,
            timeConverter = HomeNumbers.timeConverter,
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = numbers.exchange,
        appPreferences = preferences,
        timeProvider = HomeNumbers.Today,
        timeConverter = HomeNumbers.timeConverter,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a day's income and spending count as Balance's month counts them`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val dollars = numbers.account("Dollars", currency = "USD")
        val hidden = numbers.account("Hidden", included = false)
        numbers.rate("USD", perEuro = 2.0)
        numbers.income(bank, 2_000.0, on = at("2026-11-03"))
        numbers.expense(bank, 40.0, on = at("2026-11-03"))
        numbers.expense(dollars, 100.0, on = at("2026-11-05"))
        // Not in the balance, left out of the statistics, and still planned: none of them counts.
        numbers.expense(hidden, 70.0, on = at("2026-11-05"))
        numbers.expense(bank, 10_000.0, on = at("2026-11-05"), leftOut = true)
        numbers.planned(bank, TransactionType.EXPENSE, 300.0, due = at("2026-11-12"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then: from the day tracking started, to today
        payload.grouping shouldBe InsightsGrouping.Day
        payload.period shouldBe InsightsPeriod(day("2026-11-03"), day("2026-11-30"))
        payload.buckets.map { it.key } shouldBe (3..15).map { "2026-11-%02d".format(it) }
        payload.buckets.last().finished shouldBe false
        payload.lookup("income.2026-11-03") shouldBe FigureValue.Amount(2_000.0)
        payload.lookup("spending.2026-11-03") shouldBe FigureValue.Amount(40.0)
        payload.lookup("spending.2026-11-05") shouldBe FigureValue.Amount(50.0)
        payload.lookup("spending.total") shouldBe FigureValue.Amount(90.0)
        payload.lookup("saved.total") shouldBe FigureValue.Amount(1_910.0)
        payload.lookup("savedShare.total") shouldBe FigureValue.Share(0.955)
        payload.lookup("2026-11-05") shouldBe FigureValue.Text("Nov 5")
        payload.lookup("savedShare.2026-11-04").shouldBeNull()
        payload.lookup("spending.2026-10-31").shouldBeNull()
    }

    @Test
    fun `all time, and a period that starts before tracking did, start where tracking started`() = runTest {
        // given: nothing paid yet
        useCase.period(from = null, to = null) shouldBe InsightsPeriod(day("2026-11-15"), day("2026-11-15"))
        numbers.income(numbers.account("Bank"), 100.0, on = at("2026-10-20"))

        // then
        useCase.period(from = null, to = null) shouldBe InsightsPeriod(day("2026-10-20"), day("2026-11-15"))
        useCase.period(from = at("2025-11-15"), to = at("2026-11-15")) shouldBe
            InsightsPeriod(day("2026-10-20"), day("2026-11-15"))
        useCase.period(from = at("2026-11-01"), to = at("2026-11-30")) shouldBe
            InsightsPeriod(day("2026-11-01"), day("2026-11-30"))
    }

    @Test
    fun `categories go by ids of their own, the biggest spending first`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val rent = category("Rent")
        val groceries = category("Groceries")
        numbers.expense(bank, 500.0, on = at("2026-11-03"), category = rent)
        numbers.expense(bank, 40.0, on = at("2026-11-04"), category = groceries)
        numbers.expense(bank, 30.0, on = at("2026-11-05"), category = groceries)
        numbers.expense(bank, 20.0, on = at("2026-11-06"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.categories.map { it.id to it.name } shouldBe listOf(
            "c.1" to "Rent",
            "c.2" to "Groceries",
            "c.3" to "Unspecified",
        )
        payload.lookup("c.2.total") shouldBe FigureValue.Amount(70.0)
        payload.lookup("c.2.2026-11-04") shouldBe FigureValue.Amount(40.0)
        payload.toJson() shouldNotContain rent.toString()
        payload.toJson() shouldNotContain groceries.toString()
    }

    @Test
    fun `averages are over the finished buckets all in the period, the running one apart`() = runTest {
        // given: six months of income and spending, November's running
        val bank = numbers.account("Bank")
        listOf("06" to 1_000.0, "07" to 1_200.0, "08" to 800.0, "09" to 1_000.0, "10" to 1_000.0, "11" to 300.0)
            .forEach { (month, spent) ->
                numbers.income(bank, 2_000.0, on = at("2026-$month-01"))
                numbers.expense(bank, spent, on = at("2026-$month-10"))
            }

        // when
        val payload = payload(from = at("2026-06-01"), to = at("2026-11-30"))

        // then
        payload.grouping shouldBe InsightsGrouping.Month
        payload.buckets.map { it.name } shouldBe listOf("June", "July", "August", "September", "October", "November")
        payload.lookup("buckets.finished") shouldBe FigureValue.Count(5.0)
        payload.lookup("spending.avg") shouldBe FigureValue.Amount(1_000.0)
        payload.lookup("income.avg") shouldBe FigureValue.Amount(2_000.0)
        payload.lookup("saved.avg") shouldBe FigureValue.Amount(1_000.0)
        payload.lookup("savedShare.avg") shouldBe FigureValue.Share(0.5)
        payload.lookup("spending.total") shouldBe FigureValue.Amount(5_300.0)
        val json = Json.parseToJsonElement(payload.toJson()).jsonObject
        json.getValue("notFinished").jsonArray.map { it.jsonPrimitive.content } shouldBe listOf("2026-11")
        json.getValue("grouping").jsonPrimitive.content shouldBe "month"
    }

    @Test
    fun `habits count as Balance's habit tiles do`() = runTest {
        // given: three purchases by choice, a bill a planned payment paid, and a loan's money
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        numbers.income(bank, 2_000.0, on = at("2026-11-01"))
        numbers.expense(bank, 30.0, on = at("2026-11-07"), category = groceries)
        numbers.expense(bank, 10.0, on = at("2026-11-09"))
        numbers.expense(bank, 20.0, on = at("2026-11-10"))
        save(bank, 100.0, at("2026-11-02"), recurring = true)
        save(bank, 500.0, at("2026-11-04"), loan = true)

        // when
        val habits = payload(from = at("2026-11-01"), to = at("2026-11-30")).habits

        // then
        habits?.purchases shouldBe 3
        habits?.typical shouldBe 20.0
        habits?.weekendShare shouldBe 0.5
        habits?.busiest shouldBe "Saturday"
        habits?.trackedDays shouldBe 15
        habits?.noSpendDays shouldBe 12
        habits?.fixed shouldBe 100.0
        habits?.chosen shouldBe 60.0
        habits?.biggest shouldBe BiggestPurchase(30.0, "Groceries", "Nov 7")
        // 3 in the 14 days finished
        habits?.purchasesAverage shouldBe (3.0 / 14 plusOrMinus 0.0001)
    }

    @Test
    fun `budgets count over the period's months, each named by its categories, never by its own name`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val groceries = category("Groceries")
        val rent = category("Rent")
        budget("Food fun", 100.0, listOf(groceries), order = 0.0)
        budget("Everything", 1_000.0, emptyList(), order = 1.0)
        numbers.income(bank, 3_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 500.0, on = at("2026-10-03"), category = rent)
        numbers.expense(bank, 150.0, on = at("2026-10-05"), category = groceries)
        numbers.expense(bank, 40.0, on = at("2026-11-05"), category = groceries)

        // when
        val payload = payload(from = at("2026-10-01"), to = at("2026-11-30"))

        // then: October finished, November running
        payload.budgets shouldBe Budgets(
            months = 1,
            items = listOf(
                BudgetFigures("budget.1", "Groceries", limit = 200.0, spent = 190.0, overMonths = 1),
                BudgetFigures("budget.2", "All spending", limit = 2_000.0, spent = 690.0, overMonths = 0),
            ),
        )
        payload.lookup("budget.1.left") shouldBe FigureValue.Amount(10.0)
        payload.lookup("budget.1.overMonths") shouldBe FigureValue.Count(1.0)
        payload.toJson() shouldNotContain "Food fun"
        payload.toJson() shouldNotContain "Everything"
    }

    @Test
    fun `the salary split is this month's, and there's none without a salary`() = runTest {
        // given
        numbers.income(numbers.account("Bank"), 100.0, on = at("2026-11-01"))
        payload(from = at("2026-11-01"), to = at("2026-11-30")).split.shouldBeNull()
        salary = 3_000.0

        // when
        val split = payload(from = at("2026-11-01"), to = at("2026-11-30")).split

        // then
        split?.month shouldBe "November"
        split?.salary shouldBe 3_000.0
        split?.spendingMoney shouldBe 3_000.0
    }

    @Test
    fun `planned payments count from tomorrow to the month's last day, out and in`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 100.0, on = at("2026-11-01"))
        numbers.planned(bank, TransactionType.EXPENSE, 100.0, due = at("2026-11-20"))
        numbers.planned(bank, TransactionType.INCOME, 500.0, due = at("2026-11-25"))
        // Today's, and next month's, are left out.
        numbers.planned(bank, TransactionType.EXPENSE, 70.0, due = at("2026-11-15"))
        numbers.planned(bank, TransactionType.EXPENSE, 80.0, due = at("2026-12-02"))

        // when
        val planned = payload(from = at("2026-11-01"), to = at("2026-11-30")).planned

        // then
        planned shouldBe Planned(until = "Nov 30", outCount = 1, outTotal = 100.0, inCount = 1, inTotal = 500.0)
    }

    @Test
    fun `open loans count what's left of each in the base currency, never their names`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val dollars = numbers.account("Dollars", currency = "USD")
        numbers.rate("USD", perEuro = 2.0)
        numbers.income(bank, 100.0, on = at("2026-11-01"))
        val car = loan("Car loan", 1_000.0, LoanType.BORROW, bank)
        loanRecordDao.save(LoanRecordEntity(loanId = car, amount = 400.0, dateTime = at("2026-11-02")))
        val paidBack = loan("To Sam", 200.0, LoanType.LEND, bank)
        loanRecordDao.save(LoanRecordEntity(loanId = paidBack, amount = 200.0, dateTime = at("2026-11-03")))
        loan("To Alex", 300.0, LoanType.LEND, dollars)

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.loans shouldBe OpenLoans(owe = 600.0, oweCount = 1, owed = 150.0, owedCount = 1)
        listOf("Car loan", "To Sam", "To Alex").forEach { payload.toJson() shouldNotContain it }
    }

    @Test
    fun `the balance today, and the months of the finished months' spending it covers`() = runTest {
        // given
        val bank = numbers.account("Bank")
        numbers.income(bank, 3_000.0, on = at("2026-10-01"))
        numbers.expense(bank, 1_000.0, on = at("2026-10-10"))
        numbers.expense(bank, 200.0, on = at("2026-11-03"))

        // when
        val payload = payload(from = at("2026-10-01"), to = at("2026-11-30"))

        // then: October is the one finished month
        payload.balance shouldBe Balance(now = 1_800.0, monthlySpending = 1_000.0)
        payload.lookup("balance.monthsCovered") shouldBe FigureValue.Text("1.8")
    }

    @Test
    fun `an amount without a rate counts as nothing`() = runTest {
        // given
        val bank = numbers.account("Bank")
        val yen = numbers.account("Yen", currency = "JPY")
        numbers.expense(bank, 40.0, on = at("2026-11-03"))
        numbers.expense(yen, 5_000.0, on = at("2026-11-04"))

        // when
        val payload = payload(from = at("2026-11-01"), to = at("2026-11-30"))

        // then
        payload.lookup("spending.total") shouldBe FigureValue.Amount(40.0)
    }

    @Test
    fun `nothing in it names a transaction, an account, a tag, a loan or a budget`() = runTest {
        // given
        val savings = numbers.account("Rainy day savings")
        val dinner = numbers.expense(savings, 80.0, on = at("2026-11-03"))
        numbers.tag("Anniversary", dinner)
        transactionTitled(savings, "Dinner at Luigi's", "With the in-laws")
        loan("Loan from Grandma", 500.0, LoanType.BORROW, savings)
        budget("Treats", 100.0, emptyList(), order = 0.0)

        // when
        val json = payload(from = at("2026-11-01"), to = at("2026-11-30")).toJson()

        // then
        listOf("Rainy day savings", "Anniversary", "Luigi", "in-laws", "Grandma", "Treats", "T12:00")
            .forEach { json shouldNotContain it }
    }

    private suspend fun payload(from: Instant?, to: Instant?): InsightsPayload {
        val period = useCase.period(from, to)
        return useCase.payload(period, InsightsGrouping.of(period.days), startDayOfMonth = 1, baseCurrency = "EUR")
    }

    private suspend fun category(name: String): UUID {
        val entity = CategoryEntity(name = name, color = 0)
        categoryDao.save(entity)
        return entity.id
    }

    private suspend fun budget(name: String, amount: Double, categories: List<UUID>, order: Double) {
        budgetDao.save(
            BudgetEntity(
                name = name,
                amount = amount,
                categoryIdsSerialized = categories.joinToString(","),
                accountIdsSerialized = null,
                orderId = order,
            )
        )
    }

    private suspend fun loan(name: String, amount: Double, type: LoanType, account: Account): UUID {
        val entity = LoanEntity(name = name, amount = amount, type = type, accountId = account.id.value)
        loanDao.save(entity)
        return entity.id
    }

    // An expense a planned payment paid, a bill, or a loan's money.
    private suspend fun save(
        account: Account,
        amount: Double,
        on: Instant,
        recurring: Boolean = false,
        loan: Boolean = false,
    ) {
        numbers.transactionDao.save(
            TransactionEntity(
                accountId = account.id.value,
                type = TransactionType.EXPENSE,
                amount = amount,
                dateTime = on,
                recurringRuleId = if (recurring) UUID.randomUUID() else null,
                loanId = if (loan) UUID.randomUUID() else null,
            )
        )
    }

    private suspend fun transactionTitled(account: Account, title: String, description: String) {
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

    private fun at(day: String): Instant = Instant.parse("${day}T12:00:00Z")

    private fun day(day: String): LocalDate = LocalDate.parse(day)
}
