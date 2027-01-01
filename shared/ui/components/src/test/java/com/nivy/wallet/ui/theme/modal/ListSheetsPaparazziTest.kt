package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.accountColor
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.theme.components.ReorderModal
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The sheets that are a list: the currencies, under the search over them, and a page's items to put in
 * another order, here accounts, in their colors; in light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class ListSheetsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the currencies`() = shot {
        CurrencyModal(
            title = "Set currency",
            initialCurrency = NivyCurrency.fromCode("EUR"),
            visible = true,
            dismiss = {},
            onSetCurrency = {},
        )
    }

    @Test
    fun `snapshot accounts to put in another order`() = shot {
        ReorderModal(
            visible = true,
            initialItems = Accounts,
            dismiss = {},
            onReordered = {},
            color = { accountColor(it.color.value) },
        ) { it.name.value }
    }

    private fun shot(sheet: @Composable BoxWithConstraintsScope.() -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) { sheet() }
        }

    private companion object {
        // One's name goes on onto a second line.
        val Accounts = listOf(
            previewAccount("Bank", Palette.Blue),
            previewAccount("Joint household account at the bank", Palette.Green),
            previewAccount("Savings", Palette.Purple1),
        )
    }
}
