package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A page's main action at its foot, as Categories has it, at the end. Over the page's rows, scrolled
 * halfway: they pass whole beside it and behind it, and fade out as far at the screen's bottom edge as
 * at its top. Without the phone's bars, which the test would draw over it. In light and dark, in both
 * color modes.
 */
@RunWith(TestParameterInjector::class)
class MainActionBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a page's main action`() = shot { AddCategory() }

    @Test
    fun `snapshot a page's main action over its rows`() = shot(statusBar = 32.dp, navigationBar = 24.dp) {
        Column(
            modifier = Modifier.fillMaxSize().wrapContentHeight(unbounded = true).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            repeat(Rows) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Category ${row + 1}", style = MaterialTheme.typography.bodyMedium)
                    Text("120.00 EUR", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        AddCategory(bottomInset = 24.dp)
    }

    @Composable
    private fun BoxWithConstraintsScope.AddCategory(bottomInset: Dp = 0.dp) = MainActionBar(bottomInset = bottomInset) {
        NivyButton(text = stringResource(R.string.add_category), iconStart = R.drawable.ic_plus) {}
    }

    // In a window with the phone's bars, for what they change: none, unless a picture gives them.
    private fun shot(
        statusBar: Dp = 0.dp,
        navigationBar: Dp = 0.dp,
        page: @Composable BoxWithConstraintsScope.() -> Unit,
    ) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(navigationBar, statusBar) {
                NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        content = page,
                    )
                }
            }
        }
    }
}

// More than a screen's, so they pass under both of its edges.
private const val Rows = 24
