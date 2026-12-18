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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LocalHeaderDarkText = staticCompositionLocalOf<MutableState<Boolean?>> { error("No status bar") }

// A tinted header can need the opposite icon color from the rest of the page.
@Composable
fun StatusBarDarkText(darkText: Boolean) {
    val header = LocalHeaderDarkText.current
    DisposableEffect(header, darkText) {
        header.value = darkText
        onDispose { header.value = null }
    }
}

@Composable
fun BoxScope.WithStatusBarShade(
    darkText: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val header = remember { mutableStateOf<Boolean?>(null) }
    CompositionLocalProvider(LocalHeaderDarkText provides header, content = content)

    val view = LocalView.current
    val darkIcons = header.value ?: darkText
    SideEffect {
        setStatusBarDarkTextCompat(view = view, darkText = darkIcons)
    }

    val bars = WindowInsets.statusBars
    val colors = MaterialTheme.colorScheme
    val shade = if (darkIcons == darkText) colors.background else colors.onBackground
    Spacer(
        modifier.matchParentSize().drawWithCache {
            val height = bars.getTop(this)
            if (height == 0) return@drawWithCache onDrawBehind {}
            // Keep the clock legible, then fade past the bar without a visible edge.
            val end = height * 1.4f
            val fade = Brush.verticalGradient(
                0f to shade.copy(alpha = 0.76f),
                0.5f to shade.copy(alpha = 0.64f),
                0.8f to shade.copy(alpha = 0.14f),
                1f to shade.copy(alpha = 0f),
                endY = end,
            )
            onDrawBehind { drawRect(fade, size = Size(size.width, end)) }
        }
    )
}

// Dark status-bar icons and text, for light screens.
fun setStatusBarDarkTextCompat(view: View, darkText: Boolean) {
    val window = (view.context as? Activity)?.window ?: return
    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkText
}
