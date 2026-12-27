package com.nivy.transactions

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeProvider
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
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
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

    private val periodState = PeriodState(FixedTime)
    private val loader = loader(FixedTime)

    private fun loader(timeProvider: TimeProvider) = CategoryPeriodLoader(
        periodState = periodState,
        categoryLogic = CategoryTransactionsLogic(
            transactionRepository = transactionRepository,
            currencyRepository = currencyRepository,
            transactionAmountsUseCase = amounts,
            transactionsWithDateDividersUseCase = mockk(relaxed = true),
            timeProvider = timeProvider,
        ),
        transactionsIncomeExpenseUseCase = mockk(relaxed = true),
        timeProvider = timeProvider,
        timeConverter = TestTimeConverter(),
        resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Account transfers" },
    )

    // The page before its category's part is read.
    private val page = PageContent(
        period = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
        baseCurrency = "EUR",
        accounts = persistentListOf(bank, cash),
    )

    @Test
    fun `a category's page for one account lists and totals only that account's due payments`() = runTest {
        // when
        val content = loader.forCategory(page, food, accountFilterList = listOf(bank.id.value))

        // then
        content.upcoming.transactions shouldBe listOf(bankUpcoming)
        content.upcoming.expenses shouldBe 40.0
        content.overdue.transactions shouldBe listOf(bankOverdue)
        content.overdue.expenses shouldBe 60.0
    }

    @Test
    fun `a category's page for every account lists all its due payments`() = runTest {
        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList())

        // then
        content.upcoming.transactions shouldBe listOf(bankUpcoming, cashUpcoming)
        content.upcoming.expenses shouldBe 55.0
        content.overdue.transactions shouldBe listOf(bankOverdue, cashOverdue)
        content.overdue.expenses shouldBe 65.0
    }

    @Test
    fun `a category's page lists and totals what's overdue since before its month, as Home does`() = runTest {
        // given: October's rent was never paid
        val rent = expense(bank, 800.0, "2026-10-28T10:00:00Z")
        coEvery { transactionRepository.findAllDueToBetweenByCategory(any(), any(), any()) } answers {
            listOf(rent, bankOverdue, bankUpcoming).filter { it.time in firstArg<Instant>()..secondArg<Instant>() }
        }

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList())

        // then
        content.overdue.transactions shouldBe listOf(rent, bankOverdue)
        content.overdue.expenses shouldBe 860.0
        content.upcoming.transactions shouldBe listOf(bankUpcoming)

        // when: in October
        val october = page.copy(period = TimePeriod(month = Month.fromMonthValue(10), year = 2026))

        // then: what was due by its end
        loader.forCategory(october, food, accountFilterList = emptyList()).overdue.transactions shouldBe listOf(rent)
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

        // when
        val content = loader.forCategory(page, pageCategory = null, accountFilterList = listOf(bank.id.value))

        // then
        content.upcoming.transactions shouldBe listOf(into, outOf)
    }

    @Test
    fun `a payment moved from overdue to upcoming is in upcoming alone`() = runTest {
        // given: the page lists it as overdue, and it's due on the 20th now
        val left = loader.forCategory(page, food, accountFilterList = emptyList())
        val moved = bankOverdue.copy(time = bankUpcoming.time)
        coEvery { transactionRepository.findAllDueToBetweenByCategory(any(), any(), any()) } returns listOf(moved)

        // when
        val content = loader.forCategory(left, food, accountFilterList = emptyList())

        // then
        content.upcoming.transactions shouldBe listOf(moved)
        content.overdue.transactions shouldBe emptyList()
    }

    @Test
    fun `a category's page charts its spending to today, over the month before's`() = runTest {
        // given: it's November 15
        val now = listOf(spent(20.0, "2026-11-02T10:00:00Z"), spent(30.0, "2026-11-14T10:00:00Z"))
        val before = listOf(spent(25.0, "2026-10-03T10:00:00Z"), spent(40.0, "2026-10-20T10:00:00Z"))
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } answers {
            if (secondArg<Instant>() < Instant.parse("2026-11-01T00:00:00Z")) before else now
        }

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList())

        // then
        val chart = content.chart!!
        chart.expenses!!.size shouldBe 15
        chart.expenses.last() shouldBe 50.0
        chart.before!!.addedUp.last() shouldBe 65.0
        chart.before.sameDay shouldBe LocalDate.of(2026, 10, 15)
        chart.before.bySameDay shouldBe 25.0
    }

    @Test
    fun `a category's chart says a balance while all it counts does, in the month or in the one before`() = runTest {
        // given
        val food = spent(20.0, "2026-11-02T10:00:00Z")
        val adjusted = previewTransaction(TransactionType.EXPENSE, bank, amount = 900.0, title = "Adjust balance")
        suspend fun kind(now: List<Transaction>, before: List<Transaction>): AmountKind {
            coEvery { transactionRepository.findAllByCategoryAndBetween(any(), any(), any()) } answers {
                if (secondArg<Instant>() < Instant.parse("2026-11-01T00:00:00Z")) before else now
            }
            return loader.forCategory(page, this@CategoryPeriodLoaderTest.food, emptyList()).chart!!.expensesKind
        }

        // then
        kind(now = listOf(food), before = listOf(food)) shouldBe AmountKind.Spending
        kind(now = listOf(food, adjusted), before = emptyList()) shouldBe AmountKind.Spending
        kind(now = listOf(adjusted), before = listOf(food)) shouldBe AmountKind.Mixed
        kind(now = listOf(food), before = listOf(adjusted)) shouldBe AmountKind.Mixed
    }

    @Test
    fun `from a day some months don't have, a category's month before is the days that are that month's`() = runTest {
        // given: months from the 31st, and it's November 15, in October's
        periodState.setStartDayOfMonth(31)
        stores(
            spent(12.0, "2026-11-05T10:00:00Z"),
            spent(20.0, "2026-09-30T10:00:00Z"),
            spent(5.0, "2026-10-15T10:00:00Z"),
            spent(8.0, "2026-10-16T10:00:00Z"),
        )
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)

        // when: its page, and the one a budget's page opens, which says the month by its days
        val byName = loader.forCategory(page.copy(period = october), food, emptyList()).chart!!.before!!
        val days = TimePeriod(fromToRange = october.toRange(31, TestTimeConverter(), FixedTime))
        val byDays = loader.forCategory(page.copy(period = days), food, emptyList()).chart!!.before!!

        // then: from September 30, by October 15
        byName.points.first() shouldBe LocalDate.of(2026, 9, 30)
        byName.points.last() shouldBe LocalDate.of(2026, 10, 30)
        byName.sameDay shouldBe LocalDate.of(2026, 10, 15)
        byName.bySameDay shouldBe 25.0
        byDays shouldBe byName
    }

    @Test
    fun `from the 29th, the 30th or the 31st, a category's month before is that month's own range`() = runTest {
        // given: a common year and a leap one, long finished
        val later = FixedTimeProvider(LocalDateTime.of(2029, 6, 1, 12, 0))
        val read = mutableListOf<Pair<Instant, Instant>>()
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } answers {
            read += secondArg<Instant>() to thirdArg<Instant>()
            listOf(spent(1.0, secondArg<Instant>().toString()), spent(2.0, thirdArg<Instant>().toString()))
        }

        for (startDay in 29..31) {
            periodState.setStartDayOfMonth(startDay)
            for (month in (0L until 24L).map { YearMonth.of(2027, 1).plusMonths(it) }) {
                fun range(of: YearMonth) = TimePeriod(month = Month.fromMonthValue(of.monthValue), year = of.year)
                    .toRange(startDay, TestTimeConverter(), later)
                val period = TimePeriod(month = Month.fromMonthValue(month.monthValue), year = month.year)
                read.clear()

                // when
                val content = loader(later).forCategory(page.copy(period = period), food, emptyList())

                // then: all of it counts, its first day and its last
                val before = range(month.minusMonths(1))
                withClue("$month from day $startDay") {
                    read shouldBe listOf(range(month), before).map { it.from() to it.to() }
                    content.chart!!.before!!.points shouldBe before.days(TestTimeConverter())
                    content.chart.before.sameDay shouldBe before.days(TestTimeConverter()).last()
                    content.chart.before.bySameDay shouldBe 3.0
                }
            }
        }
    }

    @Test
    fun `a finished month's category is set against all of a longer month before, as Expenses is`() = runTest {
        // given: September and August 31
        stores(spent(50.0, "2026-09-03T10:00:00Z"), spent(70.0, "2026-08-31T10:00:00Z"))
        val september = TimePeriod(month = Month.fromMonthValue(9), year = 2026)

        // when
        val before = loader.forCategory(page.copy(period = september), food, emptyList()).chart!!.before!!

        // then
        before.sameDay shouldBe LocalDate.of(2026, 8, 31)
        before.bySameDay shouldBe 70.0
    }

    @Test
    fun `a category's page reads its transactions in the period once, for its totals, history and chart`() = runTest {
        // given: it's November 15
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
            listOf(spent(20.0, "2026-11-02T10:00:00Z"))

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList())

        // then: November once, and October once for the chart's month before
        coVerify(exactly = 2) { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) }
        content.expenses shouldBe 20.0
        content.income shouldBe 0.0
    }

    @Test
    fun `a category opened from a budget charts the transactions it was given, over the month before's`() = runTest {
        // given
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z")).also { stored = it }
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } returns
            listOf(spent(8.0, "2026-10-05T10:00:00Z"))

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList(), given = given)

        // then
        val chart = content.chart!!
        chart.expenses!!.last() shouldBe 12.0
        chart.before!!.bySameDay shouldBe 8.0
    }

    @Test
    fun `a category opened from a search or a report is of what they found, with nothing of the month's`() = runTest {
        // given: found this month and a year ago, while the category has more in October, and some due
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z"), spent(2_000.0, "2025-03-05T10:00:00Z"))
        stored = given
        stores(spent(8.0, "2026-10-05T10:00:00Z"))

        // when
        val content = loader.forCategory(page, food, emptyList(), given, withoutPeriod = true)

        // then
        content.expenses shouldBe 2_012.0
        content.category shouldBe food
        content.chart shouldBe null
        content.upcoming shouldBe Due()
        content.overdue shouldBe Due()
    }

    @Test
    fun `a search's or a report's slice without a category has nothing of the month's either`() = runTest {
        // given
        val given = listOf(spent(2_000.0, "2025-03-05T10:00:00Z").copy(category = null)).also { stored = it }
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns emptyList()
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(bankUpcoming, bankOverdue)

        // when
        val content = loader.forCategory(page, pageCategory = null, emptyList(), given, withoutPeriod = true)

        // then
        content.expenses shouldBe 2_000.0
        content.chart shouldBe null
        content.upcoming shouldBe Due()
        content.overdue shouldBe Due()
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

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList(), given = listOf(lunch, dinner))

        // then
        content.expenses shouldBe 30.0

        // when: the other one goes too
        stored = emptyList()
        val emptied = loader.forCategory(page, food, accountFilterList = emptyList(), given = listOf(lunch, dinner))

        // then
        emptied.expenses shouldBe 0.0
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

            // when
            val content = loader.forCategory(page, food, accountFilterList = emptyList())

            // then
            content.expenses shouldBe 20.0
            content.chart!!.expenses!!.last() shouldBe 20.0
            content.upcoming.transactions shouldBe listOf(bankUpcoming, leftOutDue)
            content.upcoming.expenses shouldBe 340.0
        }

    @Test
    fun `a pie chart's slice leaves out what's left out of the statistics`() = runTest {
        // given
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z"), spent(10_000.0, "2026-11-06T10:00:00Z").leftOut())
        stored = given

        // when
        val content = loader.forCategory(page, food, accountFilterList = emptyList(), given = given)

        // then
        content.expenses shouldBe 12.0
        content.chart!!.expenses!!.last() shouldBe 12.0
    }

    @Test
    fun `the page of what has no category reads its transactions, and what's due of them, once`() = runTest {
        // given: it's November 15
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns
            listOf(spent(20.0, "2026-11-02T10:00:00Z"))
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(bankUpcoming, bankOverdue)

        // when
        val content = loader.forCategory(page, pageCategory = null, accountFilterList = emptyList())

        // then: November once, and October once for the chart's month before; what's upcoming, then overdue
        coVerify(exactly = 2) {
            transactionRepository.findAllUnspecifiedAndBetween(any(), any())
            transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any())
        }
        content.expenses shouldBe 20.0
        content.upcoming.transactions shouldBe listOf(bankUpcoming)
        content.upcoming.expenses shouldBe 40.0
        content.overdue.transactions shouldBe listOf(bankOverdue)
        content.overdue.expenses shouldBe 60.0
    }

    @Test
    fun `a pie chart's slice without a category lists what's due without one, and its transfers nothing`() = runTest {
        // given
        coEvery { transactionRepository.findAllUnspecifiedAndBetween(any(), any()) } returns emptyList()
        coEvery { transactionRepository.findAllDueToBetweenByCategoryUnspecified(any(), any()) } returns
            listOf(cashUpcoming)
        val given = listOf(spent(12.0, "2026-11-05T10:00:00Z").copy(category = null)).also { stored = it }

        // when
        val content = loader.forCategory(page, pageCategory = null, accountFilterList = emptyList(), given = given)

        // then
        content.expenses shouldBe 12.0
        content.upcoming.transactions shouldBe listOf(cashUpcoming)
        content.overdue.transactions shouldBe emptyList()

        // when
        val transfers = loader.forAccountTransfers(page, accountFilterList = emptyList(), transactions = given)

        // then
        transfers.upcoming shouldBe Due()
        transfers.overdue shouldBe Due()
    }

    // The category's [spent] transactions, each read with the days it's in.
    private fun stores(vararg spent: Expense) {
        coEvery { transactionRepository.findAllByCategoryAndBetween(food.id.value, any(), any()) } answers {
            spent.filter { it.time in secondArg<Instant>()..thirdArg<Instant>() }
        }
    }

    private fun Expense.leftOut(): Expense = copy(metadata = metadata.copy(leftOut = true))

    private fun spent(amount: Double, time: String) = expense(bank, amount, time).copy(settled = true)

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
