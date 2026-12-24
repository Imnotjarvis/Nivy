package com.nivy.transactions

import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.transaction.TransactionAmountsUseCase
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.ioThread
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class CategoryPeriodLoaderTest {

    private val bank = account("Bank")
    private val cash = account("Cash")
    private val food = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )

    // It's November 15: due on the 20th is upcoming, on the 10th overdue.
    private val bankUpcoming = expense(bank, 40.0, "2026-11-20T10:00:00Z")
    private val cashUpcoming = expense(cash, 15.0, "2026-11-20T10:00:00Z")
    private val bankOverdue = expense(bank, 60.0, "2026-11-10T10:00:00Z")
    private val cashOverdue = expense(cash, 5.0, "2026-11-10T10:00:00Z")

    // Those a pie chart gives, as they are now.
    private var stored = listOf<Transaction>()
    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllDueToBetweenByCategory(any(), any(), any()) } returns
            listOf(bankUpcoming, cashUpcoming, bankOverdue, cashOverdue)
        coEvery { findAllByCategoryAndBetween(any(), any(), any()) } returns emptyList()
        coEvery { findByIds(any()) } answers { stored.filter { it.id in firstArg<List<TransactionId>>() } }
    }
    private val amounts = mockk<TransactionAmountsUseCase> {
        coEvery { total(any(), any()) } answers {
            firstArg<List<Transaction>>().sumOf { (it as Expense).value.amount.value }
        }
        coEvery { balance(any(), any()) } returns 0.0
        coEvery { amounts(any(), any()) } answers {
            firstArg<List<Transaction>>().map { (it as Expense).value.amount.value }
        }
    }
    private val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur }

    private val loader = CategoryPeriodLoader(
        periodState = PeriodState(FixedTime),
        categoryLogic = CategoryTransactionsLogic(
            transactionRepository = transactionRepository,
            currencyRepository = currencyRepository,
            transactionAmountsUseCase = amounts,
            transactionsWithDateDividersUseCase = mockk(relaxed = true),
            timeProvider = FixedTime,
        ),
        transactionsIncomeExpenseUseCase = mockk(relaxed = true),
        timeProvider = FixedTime,
        timeConverter = TestTimeConverter(),
        resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Account transfers" },
    )

    @Before
    fun setUp() {
        mockkStatic("com.nivy.wallet.utils.MVVMExtKt")
        coEvery { ioThread<Any?>(any()) } coAnswers { firstArg<suspend () -> Any?>().invoke() }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `a category's page for one account lists and totals only that account's due payments`() = runTest {
        // given
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = listOf(bank.id.value))

        // then
        state.upcoming.value shouldBe listOf(bankUpcoming)
        state.upcomingExpenses.doubleValue shouldBe 40.0
        state.overdue.value shouldBe listOf(bankOverdue)
        state.overdueExpenses.doubleValue shouldBe 60.0
    }

    @Test
    fun `a category's page for every account lists all its due payments`() = runTest {
        // given
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList())

        // then
        state.upcoming.value shouldBe listOf(bankUpcoming, cashUpcoming)
        state.upcomingExpenses.doubleValue shouldBe 55.0
        state.overdue.value shouldBe listOf(bankOverdue, cashOverdue)
        state.overdueExpenses.doubleValue shouldBe 65.0
    }

    @Test
    fun `a page for one account lists a transfer due into it, not only out of it`() = runTest {
        // given: transfers have no category
        fun transfer(from: Account, to: Account) = previewTransaction(
            type = TransactionType.TRANSFER,
            account = from,
            toAccount = to,
            amount = 100.0,
            time = bankUpcoming.time,
            settled = false,
        )
        val into = transfer(from = cash, to = bank)
        val outOf = transfer(from = bank, to = cash)
        val elsewhere = transfer(from = cash, to = cash)
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns emptyList()
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(into, outOf, elsewhere)
        val state = newState()

        // when
        loader.initForCategory(state, pageCategory = null, accountFilterList = listOf(bank.id.value))

        // then
        state.upcoming.value shouldBe listOf(into, outOf)
    }

    @Test
    fun `a payment moved from overdue to upcoming is never in both, while their totals are added up`() = runTest {
        // given: the page lists it as overdue, and it's due on the 20th now
        val state = newState()
        loader.initForCategory(state, food, accountFilterList = emptyList())
        val moved = bankOverdue.copy(time = bankUpcoming.time)
        coEvery { transactionRepository.findAllDueToBetweenByCategory(any(), any(), any()) } returns listOf(moved)
        val inBoth = mutableListOf<TransactionId>()
        coEvery { amounts.total(any(), any()) } answers {
            inBoth += state.upcoming.value.map { it.id }.intersect(state.overdue.value.map { it.id }.toSet())
            0.0
        }

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList())

        // then
        inBoth shouldBe emptyList()
        state.upcoming.value shouldBe listOf(moved)
        state.overdue.value shouldBe emptyList()
    }

    @Test
    fun `a category's page charts its spending to today, over the month before's`() = runTest {
        // given: it's November 15
        val now = listOf(spent(20.0, "2026-11-02T10:00:00Z"), spent(30.0, "2026-11-14T10:00:00Z"))
        val before = listOf(spent(25.0, "2026-10-03T10:00:00Z"), spent(40.0, "2026-10-20T10:00:00Z"))
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } answers {
            if (secondArg<Instant>() < Instant.parse("2026-11-01T00:00:00Z")) before else now
        }
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList())

        // then
        val chart = state.chart.value!!
        chart.expenses!!.size shouldBe 15
        chart.expenses.last() shouldBe 50.0
        chart.before!!.addedUp.last() shouldBe 65.0
        chart.before.sameDay shouldBe LocalDate.of(2026, 10, 15)
        chart.before.bySameDay shouldBe 25.0
    }

    @Test
    fun `a category's page reads its transactions in the period once, for its totals, history and chart`() = runTest {
        // given: it's November 15
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
            listOf(spent(20.0, "2026-11-02T10:00:00Z"))
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList())

        // then: November once, and October once for the chart's month before
        coVerify(exactly = 2) { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) }
        state.expenses.doubleValue shouldBe 20.0
        state.income.doubleValue shouldBe 0.0
    }

    @Test
    fun `a category opened from Reports charts the transactions it was given, over the month before's`() = runTest {
        // given
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z")).also { stored = it }
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
            listOf(spent(8.0, "2026-10-05T10:00:00Z"))
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList(), given = given)

        // then
        val chart = state.chart.value!!
        chart.expenses!!.last() shouldBe 12.0
        chart.before!!.bySameDay shouldBe 8.0
    }

    @Test
    fun `a pie chart's slice leaves out a transaction deleted from it, and is empty without its last one`() = runTest {
        // given: two transactions, and one of them deleted
        val lunch = spent(12.0, "2026-11-05T10:00:00Z")
        val dinner = spent(30.0, "2026-11-06T10:00:00Z")
        stored = listOf(dinner)
        // The category has others in the month, which the chart didn't count.
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
            listOf(spent(500.0, "2026-11-07T10:00:00Z"))
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList(), given = listOf(lunch, dinner))

        // then
        state.expenses.doubleValue shouldBe 30.0

        // when: the other one goes too
        stored = emptyList()
        loader.initForCategory(state, food, accountFilterList = emptyList(), given = listOf(lunch, dinner))

        // then
        state.expenses.doubleValue shouldBe 0.0
    }

    @Test
    fun `a category's totals and chart leave out what's left out of the statistics, and its due payments count it`() =
        runTest {
            // given: it's November 15
            val leftOutDue = expense(bank, 300.0, "2026-11-20T10:00:00Z").leftOut()
            coEvery { transactionRepository.findAllDueToBetweenByCategory(any(), any(), any()) } returns
                listOf(bankUpcoming, leftOutDue)
            coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
                listOf(spent(20.0, "2026-11-02T10:00:00Z"), spent(10_000.0, "2026-11-03T10:00:00Z").leftOut())
            val state = newState()

            // when
            loader.initForCategory(state, food, accountFilterList = emptyList())

            // then
            state.expenses.doubleValue shouldBe 20.0
            state.chart.value!!.expenses!!.last() shouldBe 20.0
            state.upcoming.value shouldBe listOf(bankUpcoming, leftOutDue)
            state.upcomingExpenses.doubleValue shouldBe 340.0
        }

    @Test
    fun `a pie chart's slice leaves out what's left out of the statistics`() = runTest {
        // given
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z"), spent(10_000.0, "2026-11-06T10:00:00Z").leftOut())
        stored = given
        val state = newState()

        // when
        loader.initForCategory(state, food, accountFilterList = emptyList(), given = given)

        // then
        state.expenses.doubleValue shouldBe 12.0
        state.chart.value!!.expenses!!.last() shouldBe 12.0
    }

    @Test
    fun `the page of what has no category reads its transactions, and what's due of them, once`() = runTest {
        // given: it's November 15
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns
            listOf(spent(20.0, "2026-11-02T10:00:00Z"))
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(bankUpcoming, bankOverdue)
        val state = newState()

        // when
        loader.initForCategory(state, pageCategory = null, accountFilterList = emptyList())

        // then: November once, and October once for the chart's month before; what's upcoming, then overdue
        coVerify(exactly = 2) {
            transactionRepository.findAllUnspecifiedAndBetween(any(), any())
            transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any())
        }
        state.expenses.doubleValue shouldBe 20.0
        state.upcoming.value shouldBe listOf(bankUpcoming)
        state.upcomingExpenses.doubleValue shouldBe 40.0
        state.overdue.value shouldBe listOf(bankOverdue)
        state.overdueExpenses.doubleValue shouldBe 60.0
    }

    @Test
    fun `a pie chart's slices without a category list what's due without one, never another page's`() = runTest {
        // given: the page of a category, with its bills due, then two slices of a pie chart
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns emptyList()
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(cashUpcoming)
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z").copy(category = null)).also { stored = it }
        val state = newState()
        loader.initForCategory(state, food, accountFilterList = emptyList())

        // when
        loader.initForCategory(state, pageCategory = null, accountFilterList = emptyList(), given = given)

        // then
        state.expenses.doubleValue shouldBe 12.0
        state.upcoming.value shouldBe listOf(cashUpcoming)
        state.overdue.value shouldBe emptyList()

        // when
        loader.initForAccountTransfersCategory(state, accountFilterList = emptyList(), transactions = given)

        // then
        state.upcoming.value shouldBe emptyList()
        state.upcomingExpenses.doubleValue shouldBe 0.0
    }

    private fun Expense.leftOut(): Expense = copy(metadata = metadata.copy(leftOut = true))

    private fun spent(amount: Double, time: String) = expense(bank, amount, time).copy(settled = true)

    private fun newState() = CategoryLoadState(
        period = mutableStateOf(TimePeriod(month = Month.fromMonthValue(11), year = 2026)),
        baseCurrency = mutableStateOf("EUR"),
        accounts = mutableStateOf(persistentListOf(bank, cash)),
        category = mutableStateOf(null),
        initWithTransactions = mutableStateOf(false),
        balance = mutableDoubleStateOf(0.0),
        income = mutableDoubleStateOf(0.0),
        expenses = mutableDoubleStateOf(0.0),
        history = mutableStateOf(persistentListOf()),
        upcoming = mutableStateOf(persistentListOf()),
        upcomingIncome = mutableDoubleStateOf(0.0),
        upcomingExpenses = mutableDoubleStateOf(0.0),
        overdue = mutableStateOf(persistentListOf()),
        overdueIncome = mutableDoubleStateOf(0.0),
        overdueExpenses = mutableDoubleStateOf(0.0),
        chart = mutableStateOf(null),
    )

    private fun expense(account: Account, amount: Double, due: String) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = food.id,
        time = Instant.parse(due),
        settled = false,
        metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanId = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(PositiveDouble.unsafe(amount), Eur),
        account = account.id,
    )

    private fun account(name: String) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = Eur,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
