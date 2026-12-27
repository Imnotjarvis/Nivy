package com.nivy.importdata.csvimport.flow

import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.data.backup.ImportResult
import com.nivy.data.backup.RowNotImported
import com.nivy.data.backup.RowProblem
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/** A CSV file's result, in light and dark, in both color modes; and a backup that couldn't be restored. */
@RunWith(TestParameterInjector::class)
class ImportResultPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot an import with rows it couldn't read`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = page(theme, colors) {
        ImportResultUI(
            result = ImportResult(
                rowsFound = 48,
                transactionsImported = 41,
                accountsImported = 3,
                categoriesImported = 7,
                failedRows = persistentListOf(
                    failed(6, RowProblem.ZeroAmount, "05/11/2026", "Nothing", "", "Bank", "0.00", "EUR", "Expense"),
                    failed(7, RowProblem.NoType, "06/11/2026", "Card payment", "", "Bank", "200.00"),
                    failed(12, RowProblem.NoDate, "", "Coffee", "Food", "Cash", "3.20", "EUR", "Expense"),
                    failed(19, RowProblem.NoAmount, "09/11/2026", "Refund", "Shopping", "Card", "-", "EUR", "Income"),
                    failed(23, RowProblem.NoAccount, "11/11/2026", "Dinner", "Food", "", "38.00", "EUR", "Expense"),
                    failed(31, RowProblem.ZeroAmount, "14/11/2026", "Gift", "Gifts", "Cash", "0.00", "EUR", "Expense"),
                    failed(40, RowProblem.NoAmount, "20/11/2026", "Train", "Travel", "Card", "abc", "EUR", "Expense"),
                ),
            ),
            launchedFromOnboarding = false,
            isManualCsvImport = true,
            onFinish = {},
        )
    }

    @Test
    fun `snapshot a backup that couldn't be restored`() = page(PaparazziTheme.Light) {
        ImportResultUI(
            result = ImportResult(
                rowsFound = 0,
                transactionsImported = 0,
                accountsImported = 0,
                categoriesImported = 0,
                failedRows = persistentListOf(),
                error = "Unexpected end of ZLIB input stream",
            ),
            launchedFromOnboarding = false,
            onFinish = {},
        )
    }

    private fun failed(row: Int, problem: RowProblem, vararg content: String) =
        RowNotImported(row, content.toList(), problem)

    private fun page(theme: PaparazziTheme, colors: Colors = Colors.Default, content: @Composable () -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) { content() }
        }
}
