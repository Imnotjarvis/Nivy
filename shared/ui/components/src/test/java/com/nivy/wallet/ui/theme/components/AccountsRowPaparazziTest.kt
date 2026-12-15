package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The accounts row with the first account picked, then one already in full view, which stays where
 * it is, then the last, out of view until the row scrolls: it comes to rest 24 dp in, where the
 * first one starts, the one before it peeking out.
 */
@RunWith(TestParameterInjector::class)
class AccountsRowPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot the picked account in view`() {
        snapshot(theme) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    listOf(Bank, Revolut, Shared).forEach { picked ->
                        AccountsRow(
                            accounts = Accounts,
                            selectedAccount = picked,
                            onSelectedAccountChanged = {},
                            onAddNewAccount = {},
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val Bank = account("Bank", Palette.Blue, "bank", 1)
        val Revolut = account("Revolut", Palette.Nivy, "revolut", 2)
        val Shared = account("Shared", Palette.Orange, "house", 6)

        val Accounts = listOf(
            Bank,
            Revolut,
            account("Cash", Palette.Green, "cash", 3),
            account("Savings", Palette.Purple1, "safe", 4),
            account("Holiday fund", Palette.Yellow, "travel", 5),
            Shared,
        )

        fun account(name: String, color: Color, icon: String, id: Long) =
            previewAccount(name, color, icon = icon, currency = "EUR", id = UUID(0, id))
    }
}
