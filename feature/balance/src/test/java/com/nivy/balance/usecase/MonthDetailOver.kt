package com.nivy.balance.usecase

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.repository.BudgetRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.ui.testing.SplitNumbers
import io.mockk.coEvery
import io.mockk.mockk
import java.math.BigDecimal
import java.time.Instant

/** The Balance page's month over [numbers] on [today], with these [budgets], [wallet] and what each account [held]. */
internal fun monthDetailOver(
    numbers: SplitNumbers,
    today: TimeProvider,
    budgets: () -> List<Budget> = { emptyList() },
    held: (Account) -> Double = { 5_000.0 },
    wallet: WalletBalanceUseCase = walletOf { 10_000.0 },
) = MonthDetailUseCase(
    transactionRepository = numbers.transactionRepository,
    countedDueUseCase = numbers.countedDue,
    accountRepository = numbers.accountRepository,
    categoryRepository = numbers.categoryRepository,
    budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } answers { budgets() } },
    walletBalanceUseCase = wallet,
    accountBalanceUseCase = mockk<AccountBalanceUseCase> {
        coEvery { balance(any(), any()) } answers {
            AccountBalanceDetails(firstArg(), BigDecimal.valueOf(held(firstArg())))
        }
    },
    runningMonthUseCase = numbers.runningMonth(today),
    exchangeUseCase = numbers.exchange,
    timeProvider = today,
    timeConverter = TestTimeConverter(),
    dispatchers = TestDispatchersProvider,
)

/** A wallet with this [balance] at each time. */
internal fun walletOf(balance: (Instant) -> Double) = mockk<WalletBalanceUseCase> {
    coEvery { balances(any(), any()) } answers { secondArg<List<Instant>>().map(balance) }
}
