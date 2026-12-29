package com.nivy.wallet.ui.theme.modal.edit

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/**
 * The question before an account's currency changes: when it's asked, what it says changes, and that the dialog
 * is as it was once it's closed.
 */
class AccountCurrencyQuestionTest : PageTapTest() {
    private var dialog = AccountModalData(
        account = Bank,
        baseCurrency = "EUR",
        balance = 1_240.5,
        autoFocusKeyboard = false,
        asksCurrencyChange = true,
    )

    /** The currency and the balance of each account saved. */
    private val saved = mutableListOf<Pair<String, Double>>()

    private var saving by mutableStateOf(false)

    private val back = TestBack()
    private val toDollars = pick("USD", "us dollar", from = "EUR")

    @Test
    fun `another currency asks before the account is saved in it`() {
        // when
        on(*toDollars, tap("Save"))

        // then
        question() shouldBe "The amounts in Bank keep their numbers, so 1,240.50\u00A0EUR becomes 1,240.50\u00A0USD."
        saved.shouldBeEmpty()

        // when
        on(*toDollars, tap("Save"), tap("Change currency"))

        // then
        saved shouldBe listOf("USD" to 1_240.5)
        words shouldNotContain Question
    }

    @Test
    fun `it names the balance the dialog opened with, not the one typed since`() {
        // given
        dialog = dialog.copy(balance = 0.0)
        val typed = arrayOf(tap("0.00 EUR"), *keys("75"), tap("Enter"), *toDollars, tap("Save"))

        // when
        on(*typed)

        // then
        question() shouldBe "The amounts in Bank keep their numbers, in USD instead of EUR."

        // when
        on(*typed, tap("Change currency"))

        // then
        saved shouldBe listOf("USD" to 75.0)
    }

    @Test
    fun `the number keys that save the balance ask too`() {
        // given
        dialog = dialog.copy(balance = 0.0, adjustBalanceMode = true)
        val typed = arrayOf(closeSheet(), *toDollars, tap("0.00 USD"), *keys("75"), tap("Enter"))

        // when
        on(*typed)

        // then
        words shouldContain Question
        saved.shouldBeEmpty()

        // when
        on(*typed, tap("Change currency"))

        // then
        saved shouldBe listOf("USD" to 75.0)
    }

    @Test
    fun `it says that loan payments count at today's rate only when some will be in another currency`() {
        // given
        val amounts = "The amounts in Bank keep their numbers, so 1,240.50\u00A0EUR becomes 1,240.50\u00A0USD."
        dialog = dialog.copy(loanCurrencies = setOf("EUR", "USD"))

        // when
        on(*toDollars, tap("Save"))

        // then
        question() shouldBe "$amounts Loan payments in another currency count at today's rate."

        // given
        dialog = dialog.copy(loanCurrencies = setOf("USD"))

        // when
        on(*toDollars, tap("Save"))

        // then
        question() shouldBe amounts
    }

    @Test
    fun `closed, the dialog stays as it was typed, the new currency too`() {
        listOf(closeSheet(), tapOutside(), back::letGo).forEach { close ->
            // when
            on(type("Main bank", field = 0), *toDollars, tap("Save"), close)

            // then
            words shouldNotContain Question
            words shouldContainAll listOf("Edit account", "Main bank", "1,240.50 USD")
            saved.shouldBeEmpty()
        }
    }

    @Test
    fun `nothing is asked of the currency it had, nor of an account without amounts`() {
        // when: another one picked, and its own again
        on(*toDollars, *pick("EUR", "euro", from = "USD"), tap("Save"))

        // then
        saved shouldBe listOf("EUR" to 1_240.5)

        // given
        dialog = dialog.copy(balance = 0.0, asksCurrencyChange = false)

        // when
        on(*toDollars, tap("Save"))

        // then
        saved shouldBe listOf("EUR" to 1_240.5, "USD" to 0.0)
        read.none { Question in it } shouldBe true
    }

    @Test
    fun `Save asks nothing while the account is being saved, and asks again once that was refused`() {
        // given
        val savedOnce = arrayOf(*toDollars, tap("Save"), tap("Change currency"), { saving = true })

        // when
        on(*savedOnce, tap("Save"))

        // then
        words shouldNotContain Question
        words shouldContainAll listOf("Edit account", "1,240.50 USD")
        saved shouldBe listOf("USD" to 1_240.5)

        // given
        saving = false

        // when
        on(*savedOnce, tap("Save"), { saving = false }, tap("Save"))

        // then
        words shouldContain Question
        saved shouldBe listOf("USD" to 1_240.5, "USD" to 1_240.5)
    }

    // What the question says, under its title.
    private fun question(): String = words[words.lastIndexOf(Question) + 1]

    // Picks the currency [code], found by its [name], for the one the dialog is in.
    private fun pick(code: String, name: String, from: String): Array<() -> Unit> =
        arrayOf(tap(from), type(name, field = CurrencySearch), tap(code), tap("Save"))

    private fun on(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalOnBackPressedDispatcherOwner provides back,
            ) {
                AccountModal(
                    modal = dialog,
                    onCreateAccount = {},
                    onEditAccount = { account, balance, _ -> saved += account.asset.code to balance },
                    saving = saving,
                    dismiss = {},
                )
            }
        }
    }

    private companion object {
        const val Question = "Change the currency?"

        // After the account's name and its color's code.
        const val CurrencySearch = 2

        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
    }
}
