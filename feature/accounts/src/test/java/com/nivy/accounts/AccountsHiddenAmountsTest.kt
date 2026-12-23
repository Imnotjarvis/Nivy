package com.nivy.accounts

import com.nivy.base.model.AccountType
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
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID

/**
 * Accounts with its amounts hidden: the totals, and every kind of card's, in the base currency too;
 * the codes, the signs and an investment's percentage stay.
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

    private fun state(compact: Boolean) = AccountsState(
        baseCurrency = "EUR",
        accountsData = Accounts,
        shownAccountsData = Accounts,
        accountTypes = persistentListOf(AccountType.OTHER, AccountType.INVESTMENT),
        typeFilter = null,
        archivedCount = 0,
        showArchived = false,
        totalBalanceWithExcluded = "7550.25",
        totalBalanceWithoutExcluded = "2050.25",
        reorderVisible = false,
        compactAccountsModeEnabled = compact,
        hideTotalBalance = false,
        loaded = true,
    )

    private companion object {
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
