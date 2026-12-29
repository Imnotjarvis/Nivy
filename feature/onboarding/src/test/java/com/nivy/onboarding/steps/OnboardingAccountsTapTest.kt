package com.nivy.onboarding.steps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** The accounts step of the first start, and the dialog it edits an account in. */
class OnboardingAccountsTapTest : PageTapTest() {
    /** The currency of each account saved. */
    private val saved = mutableListOf<String>()

    @Test
    fun `an account takes another currency without a question, whatever its balance`() {
        // when: the search field comes after the account's name and its color's code
        val toDollars = arrayOf(tap("EUR"), type("us dollar", field = 2), tap("USD"), tap("Save"))
        tapThrough(tap("Bank"), *toDollars, tap("Save")) { AccountsStep() }

        // then
        saved shouldBe listOf("USD")
        read.none { "Change the currency?" in it } shouldBe true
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
                onEditAccount = { account, _ -> saved += account.asset.code },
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
