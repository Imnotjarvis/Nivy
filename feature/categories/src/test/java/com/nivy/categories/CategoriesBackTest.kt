package com.nivy.categories

import com.nivy.navigation.CategoriesScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** Where the categories are, once one's page is gone back from and as they're opened anew. */
class CategoriesBackTest : BackToPageTest() {
    private val state = CategoriesScreenState(
        baseCurrency = "EUR",
        categories = (1..12).map {
            CategoryData(
                category = previewCategory("Food $it"),
                monthlyBalance = -20.0,
                monthlyExpenses = 20.0,
                monthlyIncome = 0.0,
            )
        }.toImmutableList(),
        compactCategoriesModeEnabled = true,
        showCategorySearchBar = false,
    )

    @Test
    fun `back from a category's page, the list is where it was left`() {
        foundWhereItWasLeft(CategoriesScreen, open = tap("Food 4")) { UI(state = state) }
    }

    @Test
    fun `opened anew, the list is at its top`() {
        startsAtItsTop(CategoriesScreen) { UI(state = state) }
    }
}
