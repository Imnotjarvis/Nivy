package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A page's back bar along the bottom, as Categories has it: back at the start and the main action
 * at the end, apart, with no line drawn through them. Without the phone's bars, which the test
 * would draw over it. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class BackBottomBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a page's back bar with its main action`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    BackBottomBar(onBack = {}, bottomInset = 0.dp) {
                        NivyButton(text = stringResource(R.string.add_category), iconStart = R.drawable.ic_plus) {}
                    }
                }
            }
        }
    }
}
