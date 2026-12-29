package com.nivy.domain.usecase.account

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** An account's income and expenses, and adjusting its balance, from the real use cases. */
class AccountNumbersTest {
    private val home = HomeNumbers()
    private val incomeExpense = AccountIncomeExpenseUseCase(
        accountTransactionsUseCase = home.accountTransactions,
        dispatchers = TestDispatchersProvider,
    )
    private val adjust = AdjustAccountBalanceUseCase(
        accountBalanceUseCase = home.accountBalance,
        transactionRepository = home.transactions,
        timeProvider = Today,
    )

    @Test
    fun `an account's income and expenses leave its transfers out, unless they're asked for`() = runTest {
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        home.income(bank, 1_000.0)
        home.expense(bank, 40.0)
        home.transfer(bank, cash, 300.0)
        home.transfer(cash, bank, 50.0)
        val allTime = ClosedTimeRange.to(Today.utcNow())

        val without = incomeExpense.incomeExpense(bank, allTime)
        without.income.toDouble() shouldBe (1_000.0 plusOrMinus Cent)
        without.expense.toDouble() shouldBe (40.0 plusOrMinus Cent)

        val with = incomeExpense.incomeExpense(bank, allTime, includeTransfersInCalc = true)
        with.income.toDouble() shouldBe (1_050.0 plusOrMinus Cent)
        with.expense.toDouble() shouldBe (340.0 plusOrMinus Cent)
    }

    @Test
    fun `an account's income tells its balance while all of it is what the account was added with`() = runTest {
        // given: 100 the account was added with
        val bank = home.account("Bank")
        val allTime = ClosedTimeRange.to(Today.utcNow())
        adjust.adjust(bank, newBalance = 100.0)

        // when
        val atFirst = incomeExpense.incomeExpense(bank, allTime)
        home.income(bank, 1_000.0)
        val paid = incomeExpense.incomeExpense(bank, allTime)

        // then
        atFirst.incomeKind shouldBe AmountKind.Mixed
        atFirst.expenseKind shouldBe AmountKind.Spending
        paid.incomeKind shouldBe AmountKind.Income
    }

    @Test
    fun `raising a balance adds an income of the difference`() = runTest {
        val bank = home.account("Bank")
        home.income(bank, 100.0)

        adjust.adjust(bank, newBalance = 150.0)

        val adjustment = home.transactions.findAll().single { it.title?.value == "Adjust balance" }
        adjustment.shouldBeInstanceOf<Income>().value.amount.value shouldBe (50.0 plusOrMinus Cent)
        home.accountBalance.balance(bank).balance.toDouble() shouldBe (150.0 plusOrMinus Cent)
    }

    @Test
    fun `lowering a balance adds an expense of the difference`() = runTest {
        val bank = home.account("Bank")
        home.income(bank, 100.0)

        adjust.adjust(bank, newBalance = 70.0)

        val adjustment = home.transactions.findAll().single { it.title?.value == "Adjust balance" }
        adjustment.shouldBeInstanceOf<Expense>().value.amount.value shouldBe (30.0 plusOrMinus Cent)
        home.accountBalance.balance(bank).balance.toDouble() shouldBe (70.0 plusOrMinus Cent)
    }

    @Test
    fun `the same balance adds nothing`() = runTest {
        val bank = home.account("Bank")
        home.income(bank, 100.0)

        adjust.adjust(bank, newBalance = 100.0)

        home.transactions.findAll().size shouldBe 1
    }

    @Test
    fun `the balance as it's shown adds nothing, though the sum of its cents is a hair off`() = runTest {
        // given: 41.30 less ten times 1.10 comes to 30.299999999999983, shown as 30.30
        val bank = home.account("Bank")
        home.income(bank, 41.3)
        repeat(10) { home.expense(bank, 1.1) }

        // when
        adjust.adjust(bank, newBalance = 30.30)

        // then
        home.transactions.findAll().size shouldBe 11
    }

    private companion object {
        const val Cent = 0.005
    }
}
