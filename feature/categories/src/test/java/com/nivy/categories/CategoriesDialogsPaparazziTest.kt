package com.nivy.categories

import androidx.compose.ui.graphics.Color
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.SortOrder
import com.nivy.wallet.ui.PreviewDarkGreen
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Categories screen's dialogs, each with an option chosen: in light and dark.
 * Without the system bars, which would be drawn over a dialog's row of buttons.
 */
@RunWith(TestParameterInjector::class)
class CategoriesDialogsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest(showSystemUi = false) {
    // The sort dialog open over the screen, the order chosen on the accent with a tick.
    @Test
    fun `snapshot the sort dialog, expenses chosen`() {
        snapshot(theme) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                UI(state = SortDialogState)
            }
        }
    }
}

// The previews' categories, sorted by their expenses, with the sort dialog open.
private val SortDialogState = CategoriesScreenState(
    baseCurrency = "BGN",
    compactCategoriesModeEnabled = false,
    showCategorySearchBar = false,
    categories = persistentListOf(
        sample("Food", Palette.GreenLight, "atom", balance = 12125.21, expenses = 1350.50, income = 8000.48),
        sample("Groceries", Palette.Green, "groceries", balance = 2125.0, expenses = 920.0, income = 3045.0),
        sample("Fun", Palette.Orange, "game", balance = 1200.0, expenses = 750.0, income = 0.0),
        sample("Shisha", PreviewDarkGreen, "drink", balance = 820.0, expenses = 340.0, income = 400.0),
        sample("Nivy", Palette.NivyDark, "star", balance = 1200.0, expenses = 0.0, income = 5000.0),
    ),
    sortModalVisible = true,
    sortOrder = SortOrder.EXPENSES,
)

private fun sample(name: String, color: Color, icon: String, balance: Double, expenses: Double, income: Double) =
    CategoryData(
        category = previewCategory(name, color, icon),
        monthlyBalance = balance,
        monthlyExpenses = expenses,
        monthlyIncome = income,
    )
