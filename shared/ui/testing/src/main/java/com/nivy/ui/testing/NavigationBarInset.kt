package com.nivy.ui.testing

import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * [content] in a window with a navigation bar of [height] and an optional [statusBar] height, and with
 * the phone's keyboard open once it has a [keyboard] height, from the screen's bottom edge.
 * The screenshot tests' window has no insets (PaparazziScreenshotTest), so what keeps clear of the
 * bar, as a dialog's row of buttons does, is drawn under the bar the test draws; here it's drawn
 * where a phone would show it.
 *
 * Compose reads the insets its view is given, and every insets on their way down to that view pass
 * its parent first: the parent sets the bar's height on them, and sends them once itself, as the
 * test's window may never do.
 *
 * The bar's height is sent once this is composed. Put around a preview, it's there before what the
 * preview composes once it's measured, as a sheet is: the sheet has it from its first frame, as on a
 * phone, rather than a frame later, which the picture may not wait for when no test ran before it.
 */
@Composable
fun WithNavigationBar(
    height: Dp,
    statusBar: Dp = 0.dp,
    keyboard: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    // Read before the insets are sent, so Compose listens to its view by then.
    val navigationBars = WindowInsets.navigationBars
    val view = LocalView.current
    val top = with(LocalDensity.current) { statusBar.roundToPx() }
    val bottom = with(LocalDensity.current) { height.roundToPx() }
    val typing = with(LocalDensity.current) { keyboard.roundToPx() }
    DisposableEffect(view, top, bottom, typing, navigationBars) {
        val parent = view.parent as View
        ViewCompat.setOnApplyWindowInsetsListener(parent) { _, insets ->
            WindowInsetsCompat.Builder(insets)
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0))
                .setVisible(WindowInsetsCompat.Type.statusBars(), top > 0)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
                .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, typing))
                .setVisible(WindowInsetsCompat.Type.ime(), typing > 0)
                .build()
        }
        ViewCompat.dispatchApplyWindowInsets(parent, WindowInsetsCompat.Builder().build())
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(parent, null) }
    }
    content()
}
