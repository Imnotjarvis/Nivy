package com.nivy.importdata.csv

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The import of a CSV file: with a file and with a date's sheet open, in light and dark, in both color
 * modes; before a file, in light and dark; and, in light alone, with needed columns missing and with
 * an amount's and a type's sheets open.
 */
@RunWith(TestParameterInjector::class)
class CSVPagePaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a file, its columns matched`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        page(theme, colors) { Page(SampleFile.state()) }

    @Test
    fun `snapshot a date's sheet`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        page(theme, colors) {
            Page(SampleFile.state())
            Sheet(SampleFile.field(CSVField.Date))
        }

    @Test
    fun `snapshot the page before there's a file`(@TestParameter theme: PaparazziTheme) = page(theme) {
        Page(CSVState(UIState.Idle, csv = null, fields = persistentListOf()))
    }

    @Test
    fun `snapshot a file with needed columns missing`() = page(PaparazziTheme.Light) {
        Page(SampleFile.state(without = setOf(CSVField.Date, CSVField.Type)))
    }

    @Test
    fun `snapshot an amount's sheet`() = page(PaparazziTheme.Light) {
        Page(SampleFile.state())
        Sheet(SampleFile.field(CSVField.Amount))
    }

    @Test
    fun `snapshot a type's sheet, with the file's own words`() = page(PaparazziTheme.Light) {
        Page(SampleFile.state())
        Sheet(SampleFile.typeWithItsWords())
    }

    @Composable
    private fun BoxWithConstraintsScope.Page(state: CSVState) =
        CSVPage(state = state, launchedFromOnboarding = false, onEvent = {})

    @Composable
    private fun BoxWithConstraintsScope.Sheet(field: MappedField) =
        ColumnSheet(
            field = field,
            fields = SampleFile.state().fields,
            csv = SampleFile.rows,
            columns = SampleFile.columns,
            onEvent = {},
            dismiss = {},
        )

    private fun page(
        theme: PaparazziTheme,
        colors: Colors = Colors.Default,
        content: @Composable BoxWithConstraintsScope.() -> Unit,
    ) = snapshot(theme, minimal = colors == Colors.Minimal) {
        NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, content = content)
    }
}
