package com.nivy.accounts

import com.nivy.base.model.AccountType
import com.nivy.base.model.AmountGroup
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountData
import com.nivy.wallet.data.model.CreditCardUse
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID

/**
 * Accounts with its amounts hidden: the totals, and every kind of card's, in the base currency too;
 * the codes, the signs and an investment's percentage stay. With only some of them hidden, the others can
 * be read, and the percentage goes with the investment's amounts.
 */
class AccountsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on Accounts`() {
        // when
        val left = amountsLeftOn { NivyPreview { UI(state = state(compact = false)) } }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "**** EUR",
            "Income this month, **** EUR",
            "Expenses this month, **** USD",
            "Visa used  **** of **** EUR",
            "Amex used  **** EUR",
        )
        said.filter { "%" in it }.size shouldBe 1
    }

    @Test
    fun `nor on its compact cards`() {
        amountsLeftOn { NivyPreview { UI(state = state(compact = true)) } } shouldBe emptySet()
    }

    @Test
    fun `with only the balances hidden, the month and what the cards used can be read`() {
        // when
        val left = leftHiding(AmountGroup.BALANCES)

        // then: an investment's gain says no percentage, nor whether it's one
        left shouldBe Income + Spending
        said shouldContain "Gain"
    }

    @Test
    fun `with only the income hidden, all but it can be read`() {
        leftHiding(AmountGroup.INCOME) shouldBe Balances + Spending + Investment
    }

    @Test
    fun `with only the spending hidden, the balances and the income can be read`() {
        // when
        val left = leftHiding(AmountGroup.SPENDING)

        // then: what was invested is what was moved there
        left shouldBe Balances + Income
        said shouldContainAll listOf("Visa used  **** of **** EUR", "Amex used  **** EUR", "Gain")
    }

    @Test
    fun `with the balances and the income hidden, only the spending can be read`() {
        leftHiding(AmountGroup.BALANCES, AmountGroup.INCOME) shouldBe Spending
    }

    @Test
    fun `an account with only what it was added with hides its income with its balance`() {
        // given
        val added = Accounts.first().copy(incomeKind = AmountKind.Mixed, creditCards = persistentListOf())
        val state = state(compact = false).copy(shownAccountsData = persistentListOf(added))

        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { NivyPreview { UI(state = state) } }

        // then
        left shouldBe setOf("1,255.59 EUR", "Expenses this month, 1,255.59 EUR")
    }

    private fun leftHiding(vararg groups: AmountGroup): Set<String> =
        amountsLeftOn(hiding = groups.toSet(), shares = true) { NivyPreview { UI(state = state(compact = false)) } }

    private fun state(compact: Boolean) = AccountsState(
        baseCurrency = "EUR",
        accountsData = Accounts,
        shownAccountsData = Accounts,
        accountTypes = persistentListOf(AccountType.OTHER, AccountType.INVESTMENT),
        typeFilter = null,
        archivedCount = 0,
        showArchived = false,
        totalBalanceWithExcluded = 7_550.25,
        totalBalanceWithoutExcluded = 2_050.25,
        reorderVisible = false,
        compactAccountsModeEnabled = compact,
        hideTotalBalance = false,
        loaded = true,
    )

    private companion object {
        // What the page says of each group, and of the investment, which is of two: a month's figures as
        // they're written, and with their label, as TalkBack reads them.
        val Balances = setOf(
            "2,050.25 EUR",
            "7,550.25 EUR",
            "1,850.25 EUR",
            "-220.00 USD",
            "-200.50 EUR",
            "5,500.00 EUR",
        )
        val Income = setOf(
            "3,045.00 EUR",
            "Income this month, 3,045.00 EUR",
            "0.00 USD",
            "Income this month, 0.00 USD",
        )
        val Spending = setOf(
            "1,255.59 EUR",
            "Expenses this month, 1,255.59 EUR",
            "340.00 USD",
            "Expenses this month, 340.00 USD",
            "Visa used  212.40 of 1,500.00 EUR",
            "Amex used  80.00 EUR",
        )
        val Investment = setOf("5,190.00 EUR", "310.00 EUR", "Gain · +6.0%")

        val Bank = previewAccount("Bank", Palette.Blue, currency = "EUR")

        val Accounts = persistentListOf(
            AccountData(
                account = Bank,
                balance = 1_850.25,
                balanceBaseCurrency = null,
                monthlyExpenses = 1_255.59,
                monthlyIncome = 3_045.0,
                creditCards = persistentListOf(
                    CreditCardUse(card("Visa", limit = 1_500.0), used = 212.4),
                    CreditCardUse(card("Amex", limit = null), used = 80.0),
                ),
            ),
            // Below zero, and in another currency than the base one.
            AccountData(
                account = previewAccount("Dollars", Palette.Green, currency = "USD"),
                balance = -220.0,
                balanceBaseCurrency = -200.5,
                monthlyExpenses = 340.0,
                monthlyIncome = 0.0,
                creditCards = persistentListOf(),
            ),
            AccountData(
                account = previewAccount("Stocks", Palette.Purple1, currency = "EUR")
                    .copy(type = AccountType.INVESTMENT),
                balance = 5_500.0,
                balanceBaseCurrency = null,
                monthlyExpenses = 0.0,
                monthlyIncome = 0.0,
                creditCards = persistentListOf(),
                gain = 310.0,
            ),
        )

        fun card(name: String, limit: Double?) = CreditCard(
            id = CreditCardId(UUID.nameUUIDFromBytes(name.toByteArray())),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe(name),
            chargeDay = 5,
            statementClosingDay = null,
            creditLimit = limit?.let(PositiveDouble::unsafe),
        )
    }
}
