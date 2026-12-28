package com.nivy.onboarding.steps

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountBalance
import com.nivy.wallet.ui.previewAccount
import org.junit.Test

/** Onboarding's import choice, and its accounts step with one added, which can't be skipped: in light alone. */
class OnboardingOtherStepsPaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot the import choice`() = shot { OnboardingType(onStartImport = {}, onStartFresh = {}) }

    @Test
    fun `snapshot the accounts step with one added`() = shot {
        val bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR")
        OnboardingAccounts(
            baseCurrency = "EUR",
            suggestions = emptyList(),
            accounts = listOf(AccountBalance(bank, balance = 2_500.0)),
        )
    }

    private fun shot(step: @Composable BoxWithConstraintsScope.() -> Unit) = snapshot(PaparazziTheme.Light) {
        NivyPreview(theme = Theme.LIGHT) { step() }
    }
}
