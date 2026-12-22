package com.nivy.search

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class SearchPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Search Screen`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme) {
            NivyPreview(if (dark) Theme.DARK else Theme.LIGHT) {
                NivyMaterial3Preview(dark) {
                    SearchUi(
                        uiState = NothingTyped,
                        // Focusing asks for the keyboard, and the screenshot tests' renderer can crash
                        // starting it (the input method's latency tracker, on a thread it starts).
                        focusSearch = false,
                        onEvent = {},
                    )
                }
            }
        }
    }
}

// Search as it opens.
private val NothingTyped = SearchState(
    searchQuery = "",
    transactions = persistentListOf(),
    upcoming = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
    overdue = DueSection(trns = persistentListOf(), expanded = false, stats = IncomeExpensePair.zero()),
    income = 0.0,
    expenses = 0.0,
    baseCurrency = "",
    accounts = persistentListOf(),
    categories = persistentListOf(),
    shouldShowAccountSpecificColorInTransactions = false,
)
