package com.nivy.widget.balance

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import org.junit.Test

class WalletBalanceWidgetStateTest {
    @Test
    fun `the widget draws all the worker kept, its settings with its numbers`() {
        // given
        val shown = WalletBalanceWidgetNumbers.Shown(
            appLocked = true,
            currency = "EUR",
            balance = 2_419.5,
            income = 2_500.0,
            expense = 80.5,
            period = "Nov 15 - Dec 14",
            hideBalance = true,
            hideIncome = true,
            theme = Theme.AMOLED_DARK,
            palette = ColorPalette.SUNSET,
            minimalColors = true,
        )

        // when
        val kept = mutablePreferencesOf().apply { store(shown) }

        // then
        kept.shown() shouldBe shown
    }

    @Test
    fun `until the worker has kept anything, the widget follows the phone in Nivy's colors and hides nothing`() {
        emptyPreferences().shown() shouldBe WalletBalanceWidgetNumbers.Shown(
            appLocked = false,
            currency = "USD",
            balance = 0.0,
            income = 0.0,
            expense = 0.0,
            period = "",
            hideBalance = false,
            hideIncome = false,
            theme = Theme.AUTO,
            palette = ColorPalette.NIVY,
            minimalColors = false,
        )
    }
}
