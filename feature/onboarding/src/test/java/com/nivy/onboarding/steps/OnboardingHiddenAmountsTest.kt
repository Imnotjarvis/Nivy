package com.nivy.onboarding.steps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** While the app hides its amounts, as after a backup that does, an account added in onboarding hides its balance. */
class OnboardingHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the accounts step hides each account's balance, and so does its dialog`() {
        // when: on the step, then with the account's dialog over it
        amountsLeftOn(tap("Bank")) { AccountsStep() } shouldBe emptySet()

        // then
        words shouldContain "Edit account"
        said shouldContain "Hidden"
    }

    @Test
    fun `an account's balance hides with the balances alone`() {
        amountsLeftOn(tap("Bank"), hiding = setOf(BALANCES)) { AccountsStep() } shouldBe emptySet()
        amountsLeftOn(tap("Bank"), hiding = setOf(INCOME, SPENDING)) { AccountsStep() } shouldBe
            setOf("2,500.00 EUR")
    }

    @Test
    fun `a balance typed in an account's dialog shows`() {
        AmountPrivacy.hidden = true

        tapThrough(tap("Bank"), tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) { AccountsStep() }

        words shouldContain "77.00 EUR"
    }

    @Composable
    private fun AccountsStep() = NivyPreview {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            var dialog by remember { mutableStateOf<AccountModalData?>(null) }
            OnboardingAccounts(
                baseCurrency = "EUR",
                suggestions = emptyList(),
                accounts = listOf(InTheBank),
                accountModalData = dialog,
                onAccountModalData = { dialog = it },
            )
        }
    }

    private companion object {
        val InTheBank = AccountBalance(
            account = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10)),
            balance = 2_500.0,
        )
    }
}
