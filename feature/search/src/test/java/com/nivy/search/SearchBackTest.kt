package com.nivy.search

import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.SearchScreen
import com.nivy.ui.testing.BackToPageTest
import org.junit.Test

/** Where the results of a search are once one opened from them is gone back from. */
class SearchBackTest : BackToPageTest() {
    @Test
    fun `back from one that was found, the results are where they were left`() {
        val found = EditTransactionScreen(initialTransactionId = null, type = TransactionType.INCOME)

        foundWhereItWasLeft(
            screen = SearchScreen,
            timeProvider = SearchSample.November18,
            open = { navigation.navigateTo(found) },
        ) {
            SearchUi(uiState = SearchSample.Salary, focusSearch = false, onEvent = {})
        }
    }
}
