package com.nivy.domain.usecase.wallet

import com.nivy.base.TestDispatchersProvider
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Oct20
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Home's balance and its month's income and expenses, from the real use cases. */
class WalletNumbersTest {
    private val home = HomeNumbers()
    private val balance = WalletBalanceUseCase(
        accountRepository = home.accounts,
        accountBalanceUseCase = home.accountBalance,
        exchangeUseCase = home.exchange,
        dispatchers = TestDispatchersProvider,
    )
    private val incomeExpense = WalletIncomeExpenseUseCase(
        accountTransactionsUseCase = home.accountTransactions,
        exchangeUseCase = home.exchange,
        dispatchers = TestDispatchersProvider,
    )
    private val november = ClosedTimeRange(from = Nov1, to = Nov30)

    @Test
    fun `the balance adds up the accounts in the balance, in the base currency`() = runTest {
        val bank = home.account("Bank")
        val dollars = home.account("Dollars", currency = "USD")
        val savings = home.account("Savings", included = false)
        home.rate("USD", perEuro = 1.1)
        home.income(bank, 1_000.0)
        home.expense(bank, 40.0)
        home.income(dollars, 110.0)
        home.income(savings, 500.0)

        // 960 euros, and 110 dollars as 100 euros; the savings aren't in the balance.
        balance.balance(Euros).toDouble() shouldBe (1_060.0 plusOrMinus Cent)
    }

    @Test
    fun `asked for at many times, the balance is each time's own`() = runTest {
        val bank = home.account("Bank")
        val dollars = home.account("Dollars", currency = "USD")
        val savings = home.account("Savings", included = false)
        home.rate("USD", perEuro = 1.1)
        home.income(bank, 1_000.0, on = Oct20)
        home.income(savings, 500.0, on = Oct20)
        home.income(dollars, 110.0, on = Nov1)
        home.expense(bank, 40.0, on = Nov30)

        val times = listOf(Oct20.minusMillis(1), Oct20, Nov30, Nov1, Nov30.minusMillis(1))
        val balances = balance.balances(Euros, times)
        balances shouldBe times.map { balance.balance(Euros, it).toDouble() }
        balances.zip(listOf(0.0, 1_000.0, 1_060.0, 1_100.0, 1_100.0)) { balance, expected ->
            balance shouldBe (expected plusOrMinus Cent)
        }
        balance.balances(Euros, emptyList()) shouldBe emptyList()
    }

    @Test
    fun `an account in a currency without a rate counts as nothing`() = runTest {
        val bank = home.account("Bank")
        val pounds = home.account("Pounds", currency = "GBP")
        home.income(bank, 100.0)
        home.income(pounds, 50.0)

        balance.balance(Euros).toDouble() shouldBe (100.0 plusOrMinus Cent)
    }

    @Test
    fun `the month's income and expenses, of the accounts in the balance, in the base currency`() = runTest {
        val bank = home.account("Bank")
        val dollars = home.account("Dollars", currency = "USD")
        val savings = home.account("Savings", included = false)
        home.rate("USD", perEuro = 1.1)
        home.income(bank, 1_000.0)
        home.expense(bank, 40.0)
        home.income(dollars, 110.0)
        home.expense(dollars, 22.0)
        home.income(savings, 500.0)
        // October's, out of the month.
        home.expense(bank, 75.0, on = Oct20)

        val month = incomeExpense.incomeExpense(Euros, home.accounts.findAll(), november)

        month.income.toDouble() shouldBe (1_100.0 plusOrMinus Cent)
        month.expense.toDouble() shouldBe (60.0 plusOrMinus Cent)
    }

    @Test
    fun `the month's expenses tell a balance while all of them only bring one down`() = runTest {
        // given
        val bank = home.account("Bank")
        home.income(bank, 1_000.0)
        AdjustAccountBalanceUseCase(home.accountBalance, home.transactions, Today).adjust(bank, newBalance = 970.0)

        // when
        val before = incomeExpense.incomeExpense(Euros, home.accounts.findAll(), november)
        home.expense(bank, 40.0)
        val after = incomeExpense.incomeExpense(Euros, home.accounts.findAll(), november)

        // then
        before.incomeKind shouldBe AmountKind.Income
        before.expenseKind shouldBe AmountKind.Mixed
        after.expenseKind shouldBe AmountKind.Spending
    }

    @Test
    fun `income and expenses in a currency without a rate count as nothing`() = runTest {
        val bank = home.account("Bank")
        val pounds = home.account("Pounds", currency = "GBP")
        home.income(bank, 100.0)
        home.expense(bank, 10.0)
        home.income(pounds, 50.0)
        home.expense(pounds, 20.0)

        val month = incomeExpense.incomeExpense(Euros, home.accounts.findAll(), november)

        month.income.toDouble() shouldBe (100.0 plusOrMinus Cent)
        month.expense.toDouble() shouldBe (10.0 plusOrMinus Cent)
    }

    private companion object {
        const val Cent = 0.005
    }
}
