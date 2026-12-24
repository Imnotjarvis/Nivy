package com.nivy.piechart

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.category.CategoryIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsInRangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.piechart.usecase.PieChartUseCase
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.ioThread
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** A category's page, opened from Expenses, counts the accounts that the row tapped there counts. */
class CategoryPageAccountsTest {
    private var accounts = listOf(Bank, Shared)
    private val stored = listOf(spent(Bank, 100.0), spent(Shared, 50.0))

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
    fun `an account left out of the balance isn't in the row, nor on the page it opens`() {
        opened(PieChartStatisticScreen(type = TransactionType.EXPENSE)) {
            totalAmount shouldBe 100.0
            accountIdFilterList shouldBe listOf(Bank.id.value)
        }
    }

    @Test
    fun `with every account in the balance, the page counts them all, one added since too`() {
        accounts = listOf(Bank, Shared.copy(includeInBalance = true))

        opened(PieChartStatisticScreen(type = TransactionType.EXPENSE)) {
            totalAmount shouldBe 150.0
            accountIdFilterList shouldBe emptyList()
        }
    }

    @Test
    fun `an account's own expenses open that account's, in the balance or not`() {
        val shared = persistentListOf(Shared.id.value)

        opened(PieChartStatisticScreen(type = TransactionType.EXPENSE, accountList = shared)) {
            totalAmount shouldBe 50.0
            accountIdFilterList shouldBe shared
        }
    }

    @Test
    fun `a search's expenses open all it found, whatever account they're of`() {
        opened(PieChartStatisticScreen(TransactionType.EXPENSE, transactions = stored.toImmutableList())) {
            totalAmount shouldBe 150.0
            accountIdFilterList shouldBe emptyList()
        }
    }

    private fun opened(screen: PieChartStatisticScreen, verify: PieChartStatisticState.() -> Unit) =
        viewModel().runTest(events = listOf(PieChartStatisticEvent.OnStart(screen)), verify = verify)

    private fun viewModel(): PieChartStatisticViewModel {
        val transactions = mockk<TransactionRepository> {
            coEvery { findAllBetween(any(), any()) } answers {
                stored.filter { it.time >= firstArg<Instant>() && it.time <= secondArg<Instant>() }
            }
        }
        val incomeExpense = TransactionsIncomeExpenseUseCase(mockk(), TestDispatchersProvider)
        return PieChartStatisticViewModel(
            currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
            transactionRepository = transactions,
            periodState = PeriodState(FixedTime),
            pieChartUseCase = PieChartUseCase(
                accountRepository = mockk { coEvery { findAll() } returns accounts },
                transactionsInRangeUseCase = TransactionsInRangeUseCase(transactions, TestDispatchersProvider),
                transactionsIncomeExpenseUseCase = incomeExpense,
                categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
                categoryIncomeExpenseUseCase = CategoryIncomeExpenseUseCase(incomeExpense, TestDispatchersProvider),
                resourceProvider = mockk { every { getString(any()) } returns "Account transfers" },
                dispatchers = TestDispatchersProvider,
            ),
            appPreferences = mockk {
                coEvery { transfersAsIncomeExpense() } returns false
                coEvery { pieChartByAccount() } returns false
            },
            timeProvider = FixedTime,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        )
    }

    private companion object {
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val Bank = previewAccount("Bank", Palette.Blue, currency = "EUR", id = UUID(1L, 1L))
        val Shared = previewAccount(
            name = "Shared",
            color = Palette.Green,
            currency = "EUR",
            includeInBalance = false,
            id = UUID(1L, 2L),
        )

        fun spent(account: Account, amount: Double): Transaction =
            previewTransaction(TransactionType.EXPENSE, account, amount, Instant.parse("2026-11-02T10:00:00Z"))
    }
}
