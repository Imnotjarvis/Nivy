package com.nivy.reports

import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * [content] in a window whose navigation bar is [height] tall, as one of three buttons is on a phone.
 * The screenshot tests' window has no insets (PaparazziScreenshotTest), so what keeps clear of the
 * bar, as a dialog's row of buttons does, is drawn under the bar the test draws; here it's drawn
 * where a phone would show it.
 *
 * Compose reads the insets its view is given, and every insets on their way down to that view pass
 * its parent first: the parent sets the bar's height on them, and sends them once itself, as the
 * test's window may never do.
 */
@Composable
internal fun WithNavigationBar(height: Dp, content: @Composable () -> Unit) {
    // Read before the insets are sent, so Compose listens to its view by then.
    val navigationBars = WindowInsets.navigationBars
    val view = LocalView.current
    val bottom = with(LocalDensity.current) { height.roundToPx() }
    DisposableEffect(view, bottom, navigationBars) {
        val parent = view.parent as View
        ViewCompat.setOnApplyWindowInsetsListener(parent) { _, insets ->
            WindowInsetsCompat.Builder(insets)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
                .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                .build()
        }
        ViewCompat.dispatchApplyWindowInsets(parent, WindowInsetsCompat.Builder().build())
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(parent, null) }
    }
    content()
}
