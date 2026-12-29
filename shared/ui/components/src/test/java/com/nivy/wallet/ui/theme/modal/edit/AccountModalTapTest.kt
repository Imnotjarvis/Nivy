package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** What an account's dialog asks before it saves or takes off something, and what it saves. */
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

    /** The names of the cards of each account saved. */
    private val savedCards = mutableListOf<List<String>>()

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

    private fun on(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AccountModal(
                    modal = dialog,
                    onCreateAccount = {},
                    onEditAccount = { _, _, cards -> savedCards += cards.orEmpty().map { it.name.value } },
                    dismiss = { dialog = null },
                )
            }
        }
    }

    private companion object {
        // After the account's name and its color's code.
        const val CardName = 2

        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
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
