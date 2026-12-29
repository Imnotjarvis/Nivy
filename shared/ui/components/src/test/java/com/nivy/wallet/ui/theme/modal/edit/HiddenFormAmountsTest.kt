package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AmountGroup
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** An account's balance and a card's limit in their dialogs: hidden as they were saved, and shown once typed. */
class HiddenFormAmountsTest : HiddenAmountsTest() {
    @Test
    fun `an account's dialog hides its saved balance`() {
        amountsLeftOn { Dialog { AccountDialog(balance = 2_500.0) } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a balance typed in it shows, and hides again as it's typed back`() {
        AmountPrivacy.hidden = true

        // when
        typed("7", "7") { AccountDialog(balance = 2_500.0) }

        // then
        words shouldContain "77.00 EUR"

        // when
        typed("2", "5", "0", "0") { AccountDialog(balance = 2_500.0) }

        // then
        words shouldNotContain "2,500.00 EUR"
        said shouldContain "Hidden"
    }

    @Test
    fun `a new account's balance of 0 shows`() {
        AmountPrivacy.hidden = true

        tapThrough { Dialog { AccountDialog(balance = 0.0, new = true) } }

        words shouldContain "0.00 EUR"
    }

    @Test
    fun `a card's dialog hides its saved limit, and shows the one typed`() {
        amountsLeftOn { Dialog { CardDialog() } } shouldBe emptySet()
        words shouldContain "**** EUR"

        // when
        AmountPrivacy.hidden = true
        tapThrough(tap("**** EUR"), tap("7"), tap("7"), tap("Enter")) { Dialog { CardDialog() } }

        // then
        words shouldContain "77.00 EUR"
        words shouldNotContain "**** EUR"
    }

    @Test
    fun `an account's saved balance hides with the balances, and a card's limit with the spending`() {
        // given
        val account = @Composable { Dialog { AccountDialog(balance = 2_500.0) } }
        val card = @Composable { Dialog { CardDialog() } }

        // then
        AmountGroup.entries.associateWith { amountsLeftOn(hiding = setOf(it), page = account) } shouldBe mapOf(
            AmountGroup.BALANCES to emptySet(),
            AmountGroup.INCOME to setOf("2,500.00 EUR"),
            AmountGroup.SPENDING to setOf("2,500.00 EUR"),
        )
        AmountGroup.entries.associateWith { amountsLeftOn(hiding = setOf(it), page = card) } shouldBe mapOf(
            AmountGroup.BALANCES to setOf("1,500.00 EUR"),
            AmountGroup.INCOME to setOf("1,500.00 EUR"),
            AmountGroup.SPENDING to emptySet(),
        )
    }

    @Test
    fun `the question before an account's currency changes hides its balance as its dialog does`() {
        listOf(2_500.0 to "****", -2_500.0 to "-****").forEach { (balance, hidden) ->
            // when
            amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) {
                Dialog { CurrencyQuestion(balance) }
            } shouldBe emptySet()

            // then
            words shouldContain
                "The amounts in Bank keep their numbers, so $hidden\u00A0EUR becomes $hidden\u00A0USD."
        }
    }

    private fun typed(vararg keys: String, dialog: @Composable BoxWithConstraintsScope.() -> Unit) =
        tapThrough(tapNamed("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter")) { Dialog(dialog) }

    @Composable
    private fun BoxWithConstraintsScope.AccountDialog(balance: Double, new: Boolean = false) = AccountModal(
        modal = AccountModalData(
            account = Bank.takeUnless { new },
            baseCurrency = "EUR",
            balance = balance,
            autoFocusKeyboard = false,
            id = Id,
        ),
        onCreateAccount = {},
        onEditAccount = { _, _, _ -> },
        dismiss = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.CurrencyQuestion(balance: Double) = AccountCurrencyQuestion(
        modal = AccountModalData(account = Bank, baseCurrency = "EUR", balance = balance, id = Id),
        currency = "USD",
        visible = true,
        dismiss = {},
        onConfirm = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.CardDialog() = CreditCardModal(
        modal = CreditCardModalData(card = Card, account = Bank.id, currency = "EUR", saved = true, id = Id),
        onSave = {},
        onDelete = {},
        dismiss = {},
    )

    @Composable
    private fun Dialog(content: @Composable BoxWithConstraintsScope.() -> Unit) = NivyPreview {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) { content() }
    }

    private companion object {
        val Id = UUID(0, 1)
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val Card = CreditCard(
            id = CreditCardId(UUID(0, 20)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = PositiveDouble.unsafe(1_500.0),
        )
    }
}
