package com.nivy.domain.usecase.account

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class ShownBalancesUseCaseTest {
    private val transactionRepository = mockk<TransactionRepository>()
    private val accountValueRepository = mockk<AccountValueRepository>()
    private val appPreferences = mockk<AppPreferences> { coEvery { hideCurrentBalance() } returns false }
    private val timeProvider = mockk<TimeProvider> { every { utcNow() } returns Now }

    private val useCase = ShownBalancesUseCase(
        accountBalanceUseCase = AccountBalanceUseCase(
            transactionRepository,
            accountValueRepository,
            timeProvider,
            TestDispatchersProvider,
        ),
        appPreferences = appPreferences,
        timeProvider = timeProvider,
    )

    @Test
    fun `each account has what it holds now, in its own currency`() = runTest {
        // given: 200 euros less 40 in the bank, 210.50 dollars on the travel card, nothing moved in cash
        val bank = account("Bank")
        val travel = account("Travel card", currency = "USD")
        val cash = account("Cash")
        changes(change(bank, 200.0), change(bank, -40.0), change(travel, 210.5))

        // when
        val balances = useCase.shownBalances(listOf(bank, travel, cash))

        // then
        balances shouldBe mapOf(bank.id to 160.0, travel.id to 210.5, cash.id to 0.0)
        // Counted up to now, as Accounts counts them.
        coVerify(exactly = 1) { transactionRepository.balanceChanges(any(), Now) }
    }

    @Test
    fun `an investment account has its value`() = runTest {
        // given: 1,000 put in, worth 1,300 since
        val portfolio = account("Portfolio", type = AccountType.INVESTMENT)
        changes(change(portfolio, 1_000.0))
        coEvery { accountValueRepository.findByAccount(portfolio.id) } returns listOf(
            AccountValue(
                id = AccountValueId(UUID.randomUUID()),
                account = portfolio.id,
                time = Yesterday,
                value = NonNegativeDouble.unsafe(1_300.0),
                cash = null,
            )
        )

        // then
        useCase.shownBalances(listOf(portfolio)) shouldBe mapOf(portfolio.id to 1_300.0)
    }

    @Test
    fun `with the balance hidden there are none, and nothing is read`() = runTest {
        // given
        coEvery { appPreferences.hideCurrentBalance() } returns true

        // then
        useCase.shownBalances(listOf(account("Bank"))) shouldBe emptyMap()
        coVerify(exactly = 0) { transactionRepository.balanceChanges(any(), any()) }
    }

    private fun changes(vararg changes: BalanceChange) {
        coEvery { transactionRepository.balanceChanges(any(), any()) } returns changes.toList()
    }

    private fun change(account: Account, amount: Double) = BalanceChange(account.id.value, Yesterday, amount)

    private fun account(name: String, currency: String = "EUR", type: AccountType = AccountType.BANK) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe(currency),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = type,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        val Now: Instant = Instant.parse("2026-11-07T12:00:00Z")
        val Yesterday: Instant = Instant.parse("2026-11-06T12:00:00Z")
    }
}
