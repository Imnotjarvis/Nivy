package com.nivy.piechart

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.category.CategoryIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsInRangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.monthBefore
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/** How much more or less a month comes to than the one before, on November 9, 2026. */
class PieChartChangeFromBeforeTest {
    private var stored = emptyList<Transaction>()

    @Test
    fun `a finished month is compared with all of the one before`() {
        // given
        stored = listOf(
            expense(214.0, "2026-09-30"),
            expense(100.0, "2026-10-02"),
            expense(200.0, "2026-10-31"),
            // another month's, and income
            expense(1_000.0, "2026-11-01"),
            income(900.0, "2026-09-15"),
        )

        // then
        change(october) shouldBe ChangeFromBefore(86.0, month = september, sameDay = null)
    }

    @Test
    fun `the running month is compared with the same days of the one before`() {
        // given
        stored = listOf(
            expense(100.0, "2026-10-02"),
            expense(20.0, "2026-10-09"),
            expense(500.0, "2026-10-10"),
            expense(50.0, "2026-11-03"),
            expense(30.0, "2026-11-09"),
            // dated ahead: in the page's total, not in the days gone
            expense(700.0, "2026-11-20"),
        )

        // then
        change(november) shouldBe ChangeFromBefore(-40.0, month = october, sameDay = LocalDate.of(2026, 10, 9))
    }

    @Test
    fun `the running month is compared with a month before that had spent nothing by the same day`() {
        // given
        stored = listOf(expense(500.0, "2026-10-10"), expense(50.0, "2026-11-03"))

        // then
        change(november)?.amount shouldBe 50.0
    }

    @Test
    fun `income is compared with income`() {
        // given
        stored = listOf(
            income(2_400.0, "2026-09-01"),
            income(2_300.0, "2026-10-01"),
            expense(100.0, "2026-09-01"),
            expense(900.0, "2026-10-01"),
        )

        // then
        change(october, TransactionType.INCOME)?.amount shouldBe -100.0
    }

    @Test
    fun `what's left out of the statistics counts in neither month`() {
        // given
        stored = listOf(
            expense(100.0, "2026-09-02"),
            expense(5_000.0, "2026-09-03", leftOut = true),
            expense(130.0, "2026-10-02"),
            expense(9_000.0, "2026-10-03", leftOut = true),
        )

        // then
        change(october)?.amount shouldBe 30.0
    }

    @Test
    fun `only the page's accounts count, or without any chosen those in the balance`() {
        // given
        stored = listOf(
            expense(100.0, "2026-09-02"),
            expense(120.0, "2026-10-02"),
            expense(7.0, "2026-10-02", from = Card),
            expense(3_000.0, "2026-10-02", from = OutOfBalance),
        )

        // then
        change(october, accounts = listOf(Bank))?.amount shouldBe 20.0
        change(october)?.amount shouldBe 27.0
    }

    @Test
    fun `transfers count where the page counts them as income and expenses, and only there`() {
        // given
        stored = listOf(
            expense(100.0, "2026-09-02"),
            transfer(40.0, "2026-09-05"),
            expense(120.0, "2026-10-02"),
            transfer(400.0, "2026-10-05"),
        )

        // then
        change(october, accounts = listOf(Bank), transfers = true)?.amount shouldBe 380.0
        change(october, accounts = listOf(Bank))?.amount shouldBe 20.0
    }

    @Test
    fun `nothing is said when the month before had nothing that counts`() {
        // given
        stored = listOf(
            expense(5_000.0, "2026-09-03", leftOut = true),
            income(2_400.0, "2026-09-01"),
            expense(120.0, "2026-10-02"),
        )

        // then
        change(october) shouldBe null
    }

    @Test
    fun `nothing is said when the two months come to the same, to the cent`() {
        // given: three times 0.1 comes to a hair more than 0.3
        stored = listOf(
            expense(0.3, "2026-09-02"),
            expense(0.1, "2026-10-02"),
            expense(0.1, "2026-10-03"),
            expense(0.1, "2026-10-04"),
        )

        // then
        change(october) shouldBe null
    }

    private fun change(
        month: YearMonth,
        type: TransactionType = TransactionType.EXPENSE,
        accounts: List<Account> = emptyList(),
        transfers: Boolean = false,
    ): ChangeFromBefore? = runBlocking {
        val period = TimePeriod(month = Month.fromMonthValue(month.monthValue), year = month.year)
        useCase.pieChart(
            baseCurrency = "EUR",
            range = period.toRange(1, TestTimeConverter(), November9),
            type = type,
            accountIdFilterList = accounts.map { it.id.value },
            treatTransferAsIncExp = transfers,
            monthBefore = monthBefore(period, startDayOfMonth = 1, TestTimeConverter(), November9),
        ).change
    }

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            stored.filter { it.time >= firstArg<Instant>() && it.time <= secondArg<Instant>() }
        }
    }
    private val incomeExpense = TransactionsIncomeExpenseUseCase(mockk(), TestDispatchersProvider)
    private val useCase = PieChartUseCase(
        accountRepository = mockk { coEvery { findAll() } returns listOf(Bank, Card, OutOfBalance) },
        transactionsInRangeUseCase = TransactionsInRangeUseCase(transactionRepository, TestDispatchersProvider),
        transactionsIncomeExpenseUseCase = incomeExpense,
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        categoryIncomeExpenseUseCase = CategoryIncomeExpenseUseCase(incomeExpense, TestDispatchersProvider),
        resourceProvider = mockk { every { getString(any()) } returns "Account transfers" },
        dispatchers = TestDispatchersProvider,
    )

    // Each late on its [day], in UTC.
    private fun expense(amount: Double, day: String, leftOut: Boolean = false, from: Account = Bank) =
        previewTransaction(TransactionType.EXPENSE, from, amount, late(day), leftOut = leftOut)

    private fun income(amount: Double, day: String) =
        previewTransaction(TransactionType.INCOME, Bank, amount, late(day))

    private fun transfer(amount: Double, day: String) =
        previewTransaction(TransactionType.TRANSFER, Bank, amount, late(day), toAccount = Card)

    private fun late(day: String) = Instant.parse("${day}T23:30:00Z")

    private companion object {
        val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
        val september: YearMonth = YearMonth.of(2026, 9)
        val october: YearMonth = YearMonth.of(2026, 10)
        val november: YearMonth = YearMonth.of(2026, 11)
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(1L, 1L))
        val Card = previewAccount("Card", color = Palette.Purple1, currency = "EUR", id = UUID(1L, 2L))
        val OutOfBalance = previewAccount(
            name = "Loan",
            color = Palette.Green,
            currency = "EUR",
            includeInBalance = false,
            id = UUID(1L, 3L),
        )
    }
}
