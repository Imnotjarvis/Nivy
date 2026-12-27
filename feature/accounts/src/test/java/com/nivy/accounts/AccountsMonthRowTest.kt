package com.nivy.accounts

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.wallet.data.model.AccountData
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** The month the cards' income and expenses are of is said once, over them, when a card shows them. */
class AccountsMonthRowTest {
    private val bank = previewAccount("Bank", Color.Black)
    private val stocks = previewAccount("Stocks", Color.Black).copy(type = AccountType.INVESTMENT)

    @Test
    fun `full cards show the month's income and expenses`() {
        // given
        val state = state(listOf(data(bank)), compact = false)

        // when
        val shown = state.showsMonthRow()

        // then
        shown shouldBe true
    }

    @Test
    fun `compact cards don't`() {
        // given
        val state = state(listOf(data(bank)), compact = true)

        // when
        val shown = state.showsMonthRow()

        // then
        shown shouldBe false
    }

    @Test
    fun `investments with a value show what they made instead, unless a card beside them has the month`() {
        // given
        val investments = state(listOf(data(stocks, gain = 120.0)), compact = false)
        val mixed = state(listOf(data(stocks, gain = 120.0), data(bank)), compact = false)
        val noValueYet = state(listOf(data(stocks)), compact = false)

        // when
        val shown = listOf(investments, mixed, noValueYet).map { it.showsMonthRow() }

        // then
        shown shouldBe listOf(false, true, true)
    }

    private fun data(account: Account, gain: Double? = null) = AccountData(
        account = account,
        balance = 1_000.0,
        balanceBaseCurrency = null,
        monthlyExpenses = 340.0,
        monthlyIncome = 400.0,
        creditCards = persistentListOf(),
        gain = gain,
    )

    private fun state(shown: List<AccountData>, compact: Boolean) = AccountsState(
        baseCurrency = "USD",
        accountsData = shown.toImmutableList(),
        shownAccountsData = shown.toImmutableList(),
        accountTypes = persistentListOf(),
        typeFilter = null,
        archivedCount = 0,
        showArchived = false,
        totalBalanceWithExcluded = 1_000.0,
        totalBalanceWithoutExcluded = 1_000.0,
        reorderVisible = false,
        compactAccountsModeEnabled = compact,
        hideTotalBalance = false,
        loaded = true,
    )
}
