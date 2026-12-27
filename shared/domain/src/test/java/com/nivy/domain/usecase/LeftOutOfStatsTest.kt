package com.nivy.domain.usecase

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.category.CategoryIncomeExpenseUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletIncomeExpenseUseCase
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

/**
 * A transaction left out of the statistics: none of the income and expense figures counts it, the
 * day's line in a list included, while it stays listed and counts in the balances and in what's due.
 * Each wallet has the same ordinary transactions, and the left-out ones change nothing but the
 * balances.
 */
class LeftOutOfStatsTest {
    private val home = HomeNumbers()
    private val november = ClosedTimeRange(from = Nov1, to = Nov30)
    private val food = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )
    private val transactionsIncomeExpense = TransactionsIncomeExpenseUseCase(home.exchange, TestDispatchersProvider)

    // The ordinary month: 1,000 in, 40 and 25 out, 100 moved from Bank to Cash.
    private suspend fun ordinary(): Pair<Account, Account> {
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        home.income(bank, 1_000.0)
        home.expense(bank, 40.0, category = food.id.value)
        home.expense(cash, 25.0, category = food.id.value)
        home.transfer(bank, cash, 100.0)
        return bank to cash
    }

    // What was left out: a 10,000 expense paid back by a 10,000 income, and 500 moved.
    private suspend fun leftOut(bank: Account, cash: Account) {
        home.expense(bank, 10_000.0, category = food.id.value, leftOut = true)
        home.income(bank, 10_000.0, category = food.id.value, leftOut = true)
        home.transfer(bank, cash, 500.0, leftOut = true)
    }

    @Test
    fun `Home's month and the widget leave them out`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val useCase = WalletIncomeExpenseUseCase(home.accountTransactions, home.exchange, TestDispatchersProvider)

        // when
        val month = useCase.incomeExpense(Euros, home.accounts.findAll(), november)

        // then
        month.income.toDouble() shouldBe (1_000.0 plusOrMinus Cent)
        month.expense.toDouble() shouldBe (65.0 plusOrMinus Cent)
    }

    @Test
    fun `an account's income and expenses leave them out, transfers counted or not`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val useCase = AccountIncomeExpenseUseCase(home.accountTransactions, Today, TestDispatchersProvider)

        // when
        val bankAlone = useCase.incomeExpense(bank, november)
        val bankWithTransfers = useCase.incomeExpense(bank, november, includeTransfersInCalc = true)
        val cashWithTransfers = useCase.incomeExpense(cash, november, includeTransfersInCalc = true)

        // then
        bankAlone.income.toDouble() shouldBe (1_000.0 plusOrMinus Cent)
        bankAlone.expense.toDouble() shouldBe (40.0 plusOrMinus Cent)
        bankWithTransfers.expense.toDouble() shouldBe (140.0 plusOrMinus Cent)
        cashWithTransfers.income.toDouble() shouldBe (100.0 plusOrMinus Cent)
    }

    @Test
    fun `a list's totals leave them out, and say what was left out`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val all = home.transactions.findAll()

        // when
        val counted = transactionsIncomeExpense.incomeExpense(all, Euros, listOf(bank, cash))
        val left = transactionsIncomeExpense.leftOut(all, Euros, listOf(bank, cash))

        // then
        counted.income.toDouble() shouldBe (1_000.0 plusOrMinus Cent)
        counted.expense.toDouble() shouldBe (65.0 plusOrMinus Cent)
        counted.transferIncome.toDouble() shouldBe (100.0 plusOrMinus Cent)
        counted.transferExpense.toDouble() shouldBe (100.0 plusOrMinus Cent)
        left.income.toDouble() shouldBe (10_000.0 plusOrMinus Cent)
        left.expense.toDouble() shouldBe (10_000.0 plusOrMinus Cent)
        left.transferIncome.toDouble() shouldBe (500.0 plusOrMinus Cent)
        left.transferExpense.toDouble() shouldBe (500.0 plusOrMinus Cent)
    }

    @Test
    fun `what's due counts them, as it will reach the balance`() = runTest {
        // given
        val bank = home.account("Bank")
        home.planned(bank, TransactionType.EXPENSE, 300.0, due = Nov30)
        home.planned(bank, TransactionType.EXPENSE, 10_000.0, due = Nov30, leftOut = true)
        val due = home.transactions.findAllDueToBetween(Nov1, Nov30)

        // when
        val dueTotals = transactionsIncomeExpense.incomeExpense(due, Euros, listOf(bank), countLeftOut = true)
        val rates = BaseCurrencyRates(home.exchange, AssetCode.EUR)
        val dueBalance = home.countedDue.balanceMoves(Nov1, Nov30, setOf(bank.id), rates).sumOf { it.amount }

        // then
        dueTotals.expense.toDouble() shouldBe (10_300.0 plusOrMinus Cent)
        dueBalance shouldBe (-10_300.0 plusOrMinus Cent)
    }

    @Test
    fun `a category's income and expenses leave them out`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val useCase = CategoryIncomeExpenseUseCase(transactionsIncomeExpense, TestDispatchersProvider)

        // when
        val food = useCase.incomeExpense(home.transactions.findAll(), listOf(bank, cash), food, Euros)

        // then
        food.expense.toDouble() shouldBe (65.0 plusOrMinus Cent)
        food.income.toDouble() shouldBe (0.0 plusOrMinus Cent)
    }

    @Test
    fun `a day's line leaves them out, and the day still lists them`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val useCase =
            TransactionsWithDateDividersUseCase(home.exchange, home.tags, timeConverter, TestDispatchersProvider)

        // when
        val items = useCase.withDateDividers(Euros, home.transactions.findAll())

        // then
        val day = items.filterIsInstance<TransactionHistoryDateDivider>().single()
        day.income shouldBe (1_000.0 plusOrMinus Cent)
        day.expenses shouldBe (65.0 plusOrMinus Cent)
        items.filterIsInstance<TransactionHistoryEntry>().size shouldBe 7
        items.filterIsInstance<TransactionHistoryEntry>().count { it.transaction.metadata.leftOut } shouldBe 3
    }

    @Test
    fun `the balances still count them`() = runTest {
        // given
        val (bank, cash) = ordinary()
        leftOut(bank, cash)
        val wallet = WalletBalanceUseCase(home.accounts, home.accountBalance, home.exchange, TestDispatchersProvider)

        // when
        val bankBalance = home.accountBalance.balance(bank).balance.toDouble()
        val cashBalance = home.accountBalance.balance(cash).balance.toDouble()

        // then: 1,000 - 40 - 100 - 10,000 + 10,000 - 500, and 100 - 25 + 500
        bankBalance shouldBe (360.0 plusOrMinus Cent)
        cashBalance shouldBe (575.0 plusOrMinus Cent)
        wallet.balance(Euros).toDouble() shouldBe (935.0 plusOrMinus Cent)
    }

    private companion object {
        const val Cent = 0.005
    }
}
