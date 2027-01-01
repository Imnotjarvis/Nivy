package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** What an account's dialog asks before it takes off something, what it saves, and when it closes. */
class AccountModalTapTest : PageTapTest() {
    private var dialog by mutableStateOf<AccountModalData?>(
        AccountModalData(
            account = Bank,
            baseCurrency = "EUR",
            balance = 1_240.5,
            creditCards = listOf(Visa),
            autoFocusKeyboard = false,
        )
    )

    /** The names of the new accounts, and of those saved; and of the cards of each account saved. */
    private val created = mutableListOf<String>()
    private val saved = mutableListOf<String>()
    private val savedCards = mutableListOf<List<String>>()

    /** The last of the new accounts, and the last saved with its balance. */
    private var new: CreateAccountData? = null
    private var edited: Account? = null
    private var balance: Double? = null

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a saved card is taken off its account once the question before it is answered`() {
        // when
        on(tap("Visa"), tapNamed("Delete"))

        // then
        words shouldContainAll listOf(
            "Delete Visa?",
            "What you bought with it stays, paid from the account on the day it's charged. " +
                "The card goes once you save the account.",
        )

        // when
        on(tap("Visa"), tapNamed("Delete"), tap("Delete"))

        // then
        words shouldContain "Edit account"
        words shouldNotContain "Visa"
        savedCards shouldBe emptyList()

        // when
        on(tap("Visa"), tapNamed("Delete"), tap("Delete"), tap("Save"))

        // then
        savedCards shouldBe listOf(emptyList())
    }

    @Test
    fun `the question before a card goes, closed, leaves the card as it was typed`() {
        // when
        on(tap("Visa"), type("Visa Gold", field = CardName), tapNamed("Delete"), closeSheet())

        // then
        words shouldContainAll listOf("Edit credit card", "Visa Gold")
        words shouldNotContain "Delete Visa?"
    }

    @Test
    fun `a card added in the dialog and not saved yet goes without a question`() {
        // when
        on(
            tap("Add a credit card"),
            type("Amex", field = CardName),
            tap("Charge day"),
            tap("Done"),
            tap("Add"),
            tap("Amex"),
            tapNamed("Delete"),
        )

        // then
        read.any { "Amex" in it && "Edit credit card" in it } shouldBe true
        read.none { "Delete Amex?" in it } shouldBe true
        words shouldContain "Visa"
        words shouldNotContain "Amex"
    }

    @Test
    fun `a saved account's dialog tapped on Save stays open, as typed, until its page closes it`() {
        // when
        on(type("Main bank", field = 0), tap("Save"))

        // then
        saved shouldBe listOf("Main bank")
        words shouldContainAll listOf("Edit account", "Main bank")

        // given: opened on its balance, of 0
        dialog = dialog?.copy(balance = 0.0, adjustBalanceMode = true)

        // when
        on(*keys("50"), tap("Enter"))

        // then
        saved shouldBe listOf("Main bank", "Bank")
        words shouldContainAll listOf("Edit account", "50.00 EUR")
    }

    @Test
    fun `what's open over the dialog as its save ends goes with it`() {
        // given
        val opened = dialog

        // when
        on(tap("Save"), tap("Visa"), tapNamed("Delete"), look, { dialog = null })

        // then
        seen shouldContain "Delete Visa?"
        words.shouldBeEmpty()

        // given: opened on its balance
        dialog = opened?.copy(adjustBalanceMode = true)

        // when
        on(look, { dialog = null })

        // then
        seen shouldContain "Enter"
        words.shouldBeEmpty()
    }

    @Test
    fun `a new account's dialog closes as it's added`() {
        // given
        dialog = AccountModalData(account = null, baseCurrency = "EUR", balance = 0.0)

        // when
        on(type("Savings", field = 0), tap("Add"))

        // then
        created shouldBe listOf("Savings")
        words.shouldBeEmpty()
    }

    @Test
    fun `all that's typed and chosen in the dialog is saved, and the rest stays as it was`() {
        // when
        on(
            type("Main bank", field = 0),
            type(OrangeCode, field = 1),
            tap("Savings"),
            tap("Include account"),
            tap("Archive (hide from lists)"),
            tap("1,240.50 EUR"),
            *keys("75"),
            tap("Enter"),
            tap("Save"),
        )

        // then
        edited shouldBe Bank.copy(
            name = NotBlankTrimmedString.unsafe("Main bank"),
            color = ColorInt(Palette.Orange.toArgb()),
            type = AccountType.SAVINGS,
            includeInBalance = false,
            archived = true,
        )
        balance shouldBe 75.0
        savedCards shouldBe listOf(listOf("Visa"))
    }

    @Test
    fun `a new account is added with all that's typed and chosen in its dialog`() {
        // given
        dialog = AccountModalData(account = null, baseCurrency = "EUR", balance = 0.0, autoFocusKeyboard = false)

        // when
        on(
            type(" Savings ", field = 0),
            type(OrangeCode, field = 1),
            tap("Savings"),
            tap("Include account"),
            tap("0.00 EUR"),
            *keys("75"),
            tap("Enter"),
            tap("Add"),
        )

        // then
        new shouldBe CreateAccountData(
            name = "Savings",
            currency = "EUR",
            color = Palette.Orange,
            icon = null,
            balance = 75.0,
            includeBalance = false,
            type = AccountType.SAVINGS,
        )
    }

    private fun on(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AccountModal(
                    modal = dialog,
                    onCreateAccount = {
                        new = it
                        created += it.name
                    },
                    onEditAccount = { account, newBalance, cards ->
                        edited = account
                        balance = newBalance
                        saved += account.name.value
                        savedCards += cards.orEmpty().map { it.name.value }
                    },
                    dismiss = { dialog = null },
                )
            }
        }
    }

    private companion object {
        // After the account's name and its color's code.
        const val CardName = 2

        val OrangeCode = "%06X".format(Palette.Orange.toArgb() and 0xFFFFFF)

        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Visa = CreditCard(
            id = CreditCardId(UUID(0, 20)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )
    }
}
