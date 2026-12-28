package com.nivy.design.utils

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.nivy.design.system.motion.CoveredDimAlpha

/**
 * The dim over a page that a dialog or a menu opens over, as dark as it's [shown], from 0 to 1, read
 * while drawing. The status bar's shade, drawn over the page and over this, dims as much: as it was,
 * it would be a light band along the top. [overStatusBar] is for a dim drawn over that shade too, which
 * dims it already, as a glass dialog's is. A tap goes to [onTap] while what opened is [open], with no
 * ripple, which would wash over the whole screen as it closes.
 */
@Composable
fun PageDim(
    shown: () -> Float,
    open: Boolean,
    modifier: Modifier = Modifier,
    overStatusBar: Boolean = false,
    onTap: () -> Unit,
) {
    val page = LocalPageUnderStatusBar.current
    DisposableEffect(page, shown, overStatusBar) {
        val dim = PageUnderStatusBar.Dim(shown, overShade = overStatusBar)
        page.dims += dim
        onDispose { page.dims -= dim }
    }
    Spacer(
        modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = CoveredDimAlpha * shown()) }
            .clickable(interactionSource = null, indication = null, enabled = open, onClick = onTap)
    )
}
