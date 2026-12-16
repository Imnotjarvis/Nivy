package com.nivy.budgets

import androidx.compose.ui.graphics.toArgb
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The budget sheet, editing a budget for two of ten categories, or for all spending from two of four
 * accounts: every category and account is in sight, on as many lines as they need, the chosen ones
 * filled with the accent, and each section says what its choice means.
 */
@RunWith(TestParameterInjector::class)
class BudgetModalPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the budget sheet with two of ten categories chosen`() {
        sheet(categories = listOf(Categories[2].id, Categories[4].id), accounts = emptyList())
    }

    @Test
    fun `snapshot the budget sheet with no category and two of four accounts chosen`() {
        sheet(categories = emptyList(), accounts = listOf(Accounts[0].id, Accounts[3].id))
    }

    // The sheet editing "Food", 450.00 EUR, for [categories] from [accounts].
    private fun sheet(categories: List<CategoryId>, accounts: List<AccountId>) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                BudgetModal(
                    modal = BudgetModalData(
                        budget = Budget(
                            id = BudgetId(UUID(7L, 1L)),
                            name = NotBlankTrimmedString.unsafe("Food"),
                            amount = PositiveDouble.unsafe(450.0),
                            categories = categories,
                            accounts = accounts,
                            orderNum = 0.0,
                        ),
                        baseCurrency = "EUR",
                        categories = Categories,
                        accounts = Accounts,
                        autoFocusKeyboard = false,
                    ),
                    onCreate = { _, _, _, _ -> },
                    onEdit = {},
                    onDelete = {},
                    dismiss = {},
                )
            }
        }
    }

    private companion object {
        val Categories = listOf(
            Triple("Housing", "house", Palette.Blue),
            Triple("Bills", "bills", Palette.Orange),
            Triple("Groceries", "groceries", Palette.Green),
            Triple("Transport", "transport", Palette.Blue),
            Triple("Eating out", "restaurant", Palette.Orange),
            Triple("Health", "health", Palette.Red),
            Triple("Shopping", "shopping", Palette.Purple1),
            Triple("Leisure", "game", Palette.Green),
            Triple("Gifts", "gift", Palette.Red),
            Triple("Travel", "travel", Palette.Blue),
        ).mapIndexed { i, (name, icon, color) ->
            Category(
                id = CategoryId(UUID(3L, i.toLong())),
                name = NotBlankTrimmedString.unsafe(name),
                color = ColorInt(color.toArgb()),
                icon = IconAsset.unsafe(icon),
                orderNum = i.toDouble(),
            )
        }

        val Accounts = listOf("Main bank" to "bank", "Cash" to "cash", "Savings" to "safe", "Visa" to "revolut")
            .mapIndexed { i, (name, icon) ->
                Account(
                    id = AccountId(UUID(4L, i.toLong())),
                    name = NotBlankTrimmedString.unsafe(name),
                    asset = AssetCode.unsafe("EUR"),
                    color = ColorInt(Palette.Green.toArgb()),
                    icon = IconAsset.unsafe(icon),
                    includeInBalance = true,
                    type = AccountType.BANK,
                    archived = false,
                    orderNum = i.toDouble(),
                )
            }
    }
}
