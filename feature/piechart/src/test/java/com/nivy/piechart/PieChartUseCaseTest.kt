package com.nivy.piechart

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.copy
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsInRangeUseCase
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpenseTransferPair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class PieChartUseCaseTest {
    private val trnsInRange = mockk<TransactionsInRangeUseCase> {
        coEvery { transactions(any(), any()) } returns emptyList()
    }
    private val useCase = PieChartUseCase(
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns persistentListOf() },
        transactionsInRangeUseCase = trnsInRange,
        transactionsIncomeExpenseUseCase = mockk<TransactionsIncomeExpenseUseCase> {
            coEvery { incomeExpense(any(), any(), any()) } returns IncomeExpenseTransferPair.zero()
            coEvery { leftOut(any(), any(), any()) } returns IncomeExpenseTransferPair.zero()
        },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Account transfers" },
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `without transactions given, the page reads the month's, and nothing else`() = runBlocking {
        val output = useCase.pieChart(
            baseCurrency = "EUR",
            range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
            type = TransactionType.EXPENSE,
            accountIdFilterList = emptyList(),
        )

        output.totalAmount shouldBe 0.0
        output.categoryAmounts.shouldBeEmpty()
        output.change shouldBe null
        coVerify(exactly = 1) { trnsInRange.transactions(any(), any()) }
    }

    @Test
    fun `given transactions none of which are left, the page shows none of the month's`() = runBlocking {
        val output = useCase.pieChart(
            baseCurrency = "EUR",
            range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
            type = TransactionType.EXPENSE,
            accountIdFilterList = emptyList(),
            existingTransactions = emptyList(),
        )

        output.categoryAmounts.shouldBeEmpty()
        coVerify(exactly = 0) { trnsInRange.transactions(any(), any()) }
    }

    @Test
    fun `split by account, each account's expenses come largest first, without transfers or accounts with none`() =
        runBlocking<Unit> {
            val output = byAccount(TransactionType.EXPENSE)

            output.accountAmounts.map { it.account to it.amount } shouldBe listOf(Bank to 70.0, Card to 20.0)
            output.accountsCovered shouldBe 3
        }

    @Test
    fun `split by account, income counts for the account it came into`() = runBlocking<Unit> {
        val output = byAccount(TransactionType.INCOME)

        output.accountAmounts.map { it.account to it.amount } shouldBe listOf(Bank to 500.0)
    }

    @Test
    fun `left out of the statistics, a transaction is in no part and no total, and the page says how much`() =
        runBlocking<Unit> {
            // given: with transfers as income and expenses, one of each kind counted and one left out
            val useCase = chartOf(Bank, Card)
            val transactions = listOf(
                previewTransaction(TransactionType.EXPENSE, Bank, 30.0),
                previewTransaction(TransactionType.EXPENSE, Bank, 10_000.0).leftOut(),
                previewTransaction(TransactionType.INCOME, Bank, 500.0),
                previewTransaction(TransactionType.INCOME, Bank, 9_000.0).leftOut(),
                previewTransaction(TransactionType.TRANSFER, Bank, 100.0, toAccount = Card),
                previewTransaction(TransactionType.TRANSFER, Bank, 700.0, toAccount = Card).leftOut(),
            )
            suspend fun chart(type: TransactionType) = useCase.pieChart(
                baseCurrency = "EUR",
                range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
                type = type,
                accountIdFilterList = listOf(Bank.id.value, Card.id.value),
                treatTransferAsIncExp = true,
                existingTransactions = transactions,
            )

            // when
            val expenses = chart(TransactionType.EXPENSE)
            val income = chart(TransactionType.INCOME)

            // then
            expenses.totalAmount shouldBe 130.0
            expenses.categoryAmounts.map { it.amount } shouldBe listOf(100.0, 30.0)
            expenses.accountAmounts.map { it.account to it.amount } shouldBe listOf(Bank to 30.0)
            expenses.leftOut shouldBe 10_700.0
            income.totalAmount shouldBe 600.0
            income.leftOut shouldBe 9_700.0
        }

    @Test
    fun `transfers are no part of income when they only take money out`() = runBlocking<Unit> {
        // given: the page of an account that sent money away, with transfers as income and expenses
        val useCase = chartOf(Bank, Card)

        // when
        val output = useCase.pieChart(
            baseCurrency = "EUR",
            range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
            type = TransactionType.INCOME,
            accountIdFilterList = listOf(Bank.id.value),
            treatTransferAsIncExp = true,
            existingTransactions = listOf(
                previewTransaction(TransactionType.INCOME, Bank, 500.0),
                previewTransaction(TransactionType.TRANSFER, Bank, 100.0, toAccount = Card),
            ),
        )

        // then
        output.categoryAmounts.map { it.amount } shouldBe listOf(500.0)
    }

    @Test
    fun `given its transactions, the page splits them all, those of an account out of the balance too`() =
        runBlocking<Unit> {
            // given: what a search found, some of it paid from an account out of the balance
            val shared = Card.copy(includeInBalance = false)
            val useCase = chartOf(Bank, shared)

            // when
            val output = useCase.pieChart(
                baseCurrency = "EUR",
                range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
                type = TransactionType.EXPENSE,
                accountIdFilterList = emptyList(),
                existingTransactions = listOf(
                    previewTransaction(TransactionType.EXPENSE, Bank, 60.0),
                    previewTransaction(TransactionType.EXPENSE, shared, 40.0),
                ),
            )

            // then
            output.totalAmount shouldBe 100.0
            output.categoryAmounts.sumOf { it.amount } shouldBe 100.0
            output.accountAmounts.map { it.account to it.amount } shouldBe listOf(Bank to 60.0, shared to 40.0)
        }

    @Test
    fun `given its transactions, each category has its own, and of two that come to the same the first is first`() =
        runBlocking<Unit> {
            // given: the rent found before the food, which comes first in Categories
            val rent = previewTransaction(TransactionType.EXPENSE, Bank, 50.0, category = Rent.id)
            val lunch = previewTransaction(TransactionType.EXPENSE, Card, 30.0, category = Food.id)
            val refund = previewTransaction(TransactionType.INCOME, Bank, 5.0, category = Food.id)
            val dinner = previewTransaction(TransactionType.EXPENSE, Bank, 20.0, category = Food.id)
            val cash = previewTransaction(TransactionType.EXPENSE, Bank, 10.0)

            // when
            val output = chartOf(Bank, Card, categories = listOf(Pets, Food, Rent)).pieChart(
                baseCurrency = "EUR",
                range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
                type = TransactionType.EXPENSE,
                accountIdFilterList = emptyList(),
                existingTransactions = listOf(rent, lunch, refund, dinner, cash),
            )

            // then
            output.categoryAmounts.map { Triple(it.category, it.amount, it.associatedTransactions) } shouldBe listOf(
                Triple(Food, 50.0, listOf(lunch, dinner)),
                Triple(Rent, 50.0, listOf(rent)),
                Triple(null, 10.0, listOf(cash)),
            )
        }

    @Test
    fun `transfers counted are a part of Expenses as they leave the page's accounts, of Income as they reach them`() =
        runBlocking<Unit> {
            // given
            val toCard = previewTransaction(TransactionType.TRANSFER, Bank, 100.0, toAccount = Card)
            val fromCard = previewTransaction(TransactionType.TRANSFER, Card, 40.0, toAccount = Bank)
            suspend fun parts(type: TransactionType) = chartOf(Bank, Card).pieChart(
                baseCurrency = "EUR",
                range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
                type = type,
                accountIdFilterList = listOf(Bank.id.value),
                treatTransferAsIncExp = true,
                existingTransactions = listOf(toCard, fromCard),
            ).categoryAmounts.map { it.amount to it.associatedTransactions }

            // then
            parts(TransactionType.EXPENSE) shouldBe listOf(100.0 to listOf(toCard))
            parts(TransactionType.INCOME) shouldBe listOf(40.0 to listOf(fromCard))
        }

    private fun chartOf(vararg accounts: Account, categories: List<Category> = emptyList()): PieChartUseCase {
        val incomeExpense = TransactionsIncomeExpenseUseCase(mockk<ExchangeUseCase>(), TestDispatchersProvider)
        return PieChartUseCase(
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns accounts.toList() },
            transactionsInRangeUseCase = trnsInRange,
            transactionsIncomeExpenseUseCase = incomeExpense,
            categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns categories },
            resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Account transfers" },
            dispatchers = TestDispatchersProvider,
        )
    }

    // The month: two expenses from the bank, one from the card, a transfer between them, a salary
    // into the bank, and nothing in cash.
    private suspend fun byAccount(type: TransactionType) = PieChartUseCase(
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank, Card, Cash) },
        transactionsInRangeUseCase = trnsInRange,
        // As the real one: income and expenses of all the transactions it's given, whatever the accounts.
        transactionsIncomeExpenseUseCase = mockk<TransactionsIncomeExpenseUseCase> {
            coEvery { incomeExpense(any(), any(), any()) } coAnswers {
                val transactions = firstArg<List<Transaction>>()
                IncomeExpenseTransferPair(
                    income = transactions.filterIsInstance<Income>().sumOf { it.value.amount.value.toBigDecimal() },
                    expense = transactions.filterIsInstance<Expense>().sumOf { it.value.amount.value.toBigDecimal() },
                    transferIncome = BigDecimal.ZERO,
                    transferExpense = BigDecimal.ZERO,
                )
            }
            coEvery { leftOut(any(), any(), any()) } returns IncomeExpenseTransferPair.zero()
        },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        resourceProvider = mockk<ResourceProvider> { every { getString(any()) } returns "Account transfers" },
        dispatchers = TestDispatchersProvider,
    ).pieChart(
        baseCurrency = "EUR",
        range = FromToTimeRange(from = Instant.EPOCH, to = Instant.EPOCH),
        type = type,
        accountIdFilterList = emptyList(),
        existingTransactions = listOf(
            previewTransaction(TransactionType.EXPENSE, Bank, 30.0),
            previewTransaction(TransactionType.EXPENSE, Bank, 40.0),
            previewTransaction(TransactionType.EXPENSE, Card, 20.0),
            previewTransaction(TransactionType.TRANSFER, Bank, 100.0, toAccount = Card),
            previewTransaction(TransactionType.INCOME, Bank, 500.0),
        ),
    )

    private fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(1L, 1L))
        val Card = previewAccount("Card", color = Palette.Purple1, currency = "EUR", id = UUID(1L, 2L))
        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR", id = UUID(1L, 3L))
        val Pets = previewCategory("Pets")
        val Food = previewCategory("Food")
        val Rent = previewCategory("Rent")
    }
}
