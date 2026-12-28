package com.nivy.design.utils

import android.app.Activity
import android.view.View
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.nivy.design.system.motion.CoveredDimAlpha

// What the status bar follows of the page under it: the icons its header asks for, null for the
// theme's, and how far each dialog or menu open over it has dimmed it, from 0 to 1 ([PageDim]).
internal class PageUnderStatusBar {
    var headerDarkText: Boolean? by mutableStateOf(null)
    val dims = mutableStateListOf<Dim>()

    /** How much of the page's light its dims take, from 0 to 1. */
    fun dim(): Float = taken(dims)

    /** How much of it those under the shade take, which the shade takes too: one drawn over it dims it already. */
    fun shadeDim(): Float = taken(dims.filterNot { it.overShade })

    private fun taken(dims: List<Dim>): Float =
        1f - dims.fold(1f) { light, dim -> light * (1f - CoveredDimAlpha * dim.shown()) }

    /** A dim over the page, as far as it's [shown], drawn over the status bar's shade when [overShade]. */
    class Dim(val shown: () -> Float, val overShade: Boolean)
}

internal val LocalPageUnderStatusBar = staticCompositionLocalOf<PageUnderStatusBar> { error("No status bar") }

/**
 * Whether the status bar is over this page, and its icons are the page's: not while it's behind
 * another, on its way out, or drawn back from the top of the screen.
 */
val LocalPageHasStatusBar = compositionLocalOf<() -> Boolean> { { true } }

// A tinted header can need the opposite icon color from the rest of the page.
@Composable
fun StatusBarDarkText(darkText: Boolean) {
    val page = LocalPageUnderStatusBar.current
    DisposableEffect(page, darkText) {
        page.headerDarkText = darkText
        onDispose { page.headerDarkText = null }
    }
}

@Composable
fun BoxScope.WithStatusBarShade(
    darkText: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val page = remember { PageUnderStatusBar() }
    CompositionLocalProvider(LocalPageUnderStatusBar provides page, content = content)

    val view = LocalView.current
    val darkIcons = page.headerDarkText ?: darkText
    // Over a dimmed page, whatever its color, only light icons read.
    val dimmed by remember { derivedStateOf { page.dim() > CoveredDimAlpha / 2 } }
    val currentHasStatusBar by rememberUpdatedState(LocalPageHasStatusBar.current)
    val hasStatusBar by remember { derivedStateOf { currentHasStatusBar() } }
    if (hasStatusBar) {
        SideEffect {
            setStatusBarDarkTextCompat(view = view, darkText = darkIcons && !dimmed)
        }
    }

    val bars = WindowInsets.statusBars
    val colors = MaterialTheme.colorScheme
    val shade = if (darkIcons == darkText) colors.background else colors.onBackground
    Spacer(
        modifier.matchParentSize().drawWithCache {
            val color = Color.Black.copy(alpha = page.shadeDim()).compositeOver(shade)
            pageFade(color, edge = 0f, end = bars.getTop(this) * FadePerBar)
        }
    )
}

// Dark status-bar icons and text, for light screens.
private fun setStatusBarDarkTextCompat(view: View, darkText: Boolean) {
    val window = (view.context as? Activity)?.window ?: return
    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkText
}
