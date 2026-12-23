package com.nivy.piechart

import androidx.compose.ui.res.stringResource
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.TotalPageHeader
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class PieChartHeaderPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    // Collapsed, with a total too wide to show whole after its label: shortened, its number before
    // its code, and the label whole.
    @Test
    fun `snapshot the collapsed header with a shortened total`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                TotalPageHeader(
                    title = stringResource(R.string.expenses),
                    folded = true,
                    label = stringResource(R.string.expenses),
                    currency = "EUR",
                    amount = 123_456_789.0,
                    change = rememberChangeInPlace(target = Unit),
                    onBack = {},
                )
            }
        }
    }
}
