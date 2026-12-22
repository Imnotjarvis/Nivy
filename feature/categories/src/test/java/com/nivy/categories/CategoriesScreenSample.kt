package com.nivy.categories

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import com.nivy.wallet.NivyPreview
import com.nivy.base.model.Theme
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

@Composable
private fun CategoriesSample(isDark: Boolean, compact: Boolean = false, searchBar: Boolean = false) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        val state = CategoriesScreenState(
            baseCurrency = "BGN",
            compactCategoriesModeEnabled = compact,
            showCategorySearchBar = searchBar,
            categories = persistentListOf(
                CategoryData(
                    category = Category(
                        id = CategoryId(UUID.nameUUIDFromBytes("Groceries".toByteArray())),
                        name = NotBlankTrimmedString.unsafe("Groceries"),
                        color = ColorInt(Palette.Green.toArgb()),
                        icon = IconAsset.unsafe("groceries"),
                        orderNum = 0.0,
                    ),
                    monthlyBalance = 2125.0,
                    monthlyExpenses = 920.0,
                    monthlyIncome = 3045.0
                ),
                CategoryData(
                    category = Category(
                        id = CategoryId(UUID.nameUUIDFromBytes("Fun".toByteArray())),
                        name = NotBlankTrimmedString.unsafe("Fun"),
                        color = ColorInt(Palette.Orange.toArgb()),
                        icon = IconAsset.unsafe("game"),
                        orderNum = 0.0,
                    ),
                    monthlyBalance = 1200.0,
                    monthlyExpenses = 750.0,
                    monthlyIncome = 0.0
                ),
                CategoryData(
                    category = Category(
                        id = CategoryId(UUID.nameUUIDFromBytes("Nivy".toByteArray())),
                        name = NotBlankTrimmedString.unsafe("Nivy"),
                        color = ColorInt(Palette.NivyDark.toArgb()),
                        icon = IconAsset.unsafe("star"),
                        orderNum = 0.0,
                    ),
                    monthlyBalance = 1200.0,
                    monthlyExpenses = 0.0,
                    monthlyIncome = 5000.0
                ),
                CategoryData(
                    category = Category(
                        id = CategoryId(UUID.nameUUIDFromBytes("Food".toByteArray())),
                        name = NotBlankTrimmedString.unsafe("Food"),
                        color = ColorInt(Palette.GreenLight.toArgb()),
                        icon = IconAsset.unsafe("atom"),
                        orderNum = 0.0,
                    ),
                    monthlyBalance = 12125.21,
                    monthlyExpenses = 1350.50,
                    monthlyIncome = 8000.48
                ),
                CategoryData(
                    category = Category(
                        id = CategoryId(UUID.nameUUIDFromBytes("Shisha".toByteArray())),
                        name = NotBlankTrimmedString.unsafe("Shisha"),
                        color = ColorInt(Palette.GreenDark.toArgb()),
                        icon = IconAsset.unsafe("drink"),
                        orderNum = 0.0,
                    ),
                    monthlyBalance = 820.0,
                    monthlyExpenses = 340.0,
                    monthlyIncome = 400.0
                ),
            )
        )
        UI(state = state)
    }
}

@Composable
fun CategoriesScreenUiTest(isDark: Boolean) = CategoriesSample(isDark)

@Composable
fun CategoriesScreenWithSearchBarUiTest(isDark: Boolean) = CategoriesSample(isDark, searchBar = true)

@Composable
fun CategoriesScreenCompactUiTest(isDark: Boolean) = CategoriesSample(isDark, compact = true)

@Composable
fun CategoriesScreenWithSearchBarCompactUiTest(isDark: Boolean) =
    CategoriesSample(isDark, compact = true, searchBar = true)
