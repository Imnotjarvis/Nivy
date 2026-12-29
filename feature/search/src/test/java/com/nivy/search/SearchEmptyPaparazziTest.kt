package com.nivy.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.PreviewDarkGreen
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Search before anything is typed, its field alone though there are categories and accounts; and
 * with nothing found.
 */
@RunWith(TestParameterInjector::class)
class SearchEmptyPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot before anything is typed`() = scene(state(query = ""))

    @Test
    fun `snapshot nothing found`() = scene(state(query = "dentist"))

    private fun scene(state: SearchState) {
        snapshot(theme) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SearchSample.November18,
            ) {
                BoxWithConstraints(Modifier.background(MaterialTheme.colorScheme.background)) {
                    SearchUi(uiState = state, focusSearch = false, onEvent = {})
                }
            }
        }
    }

    private fun state(query: String) = SearchState(
        searchQuery = query,
        transactions = persistentListOf(),
        upcoming = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
        overdue = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
        income = 0.0,
        expenses = 0.0,
        baseCurrency = "EUR",
        accounts = persistentListOf(
            previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(5, 1)),
            previewAccount("Cash", PreviewDarkGreen, icon = "cash", currency = "EUR", id = UUID(5, 2)),
            previewAccount("Savings", Palette.Green, icon = "safe", currency = "EUR", id = UUID(5, 3)),
            previewAccount("Old card", Palette.Blue, currency = "EUR", id = UUID(5, 4)).copy(archived = true),
        ),
        categories = persistentListOf(
            previewCategory("Groceries", Palette.Green2, "groceries", id = UUID(6, 1)),
            previewCategory("Eating out", Palette.Red3, "restaurant", id = UUID(6, 2)),
            previewCategory("Transport", Palette.Blue, "transport", id = UUID(6, 3)),
            previewCategory("Housing", Palette.Orange, "house", id = UUID(6, 4)),
            previewCategory("Leisure", Palette.Yellow, "music", id = UUID(6, 5)),
            previewCategory("Salary", Palette.Green, "work", id = UUID(6, 6)),
        ),
        shouldShowAccountSpecificColorInTransactions = false,
    )
}
