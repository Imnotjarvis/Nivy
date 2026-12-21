package com.nivy.ui.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density

/**
 * A Pixel 6 Pro's screen, 411 by 891 dp, at 2 pixels a dp rather than its own 3.5, for a picture that
 * keeps its frame's pixels, as a page taller than the screen does: it reads at full size, in a smaller
 * file. [width] and [height] are in pixels, for a narrower phone and for a frame as tall as what it shows.
 */
fun phoneAt2x(width: Int = Pixel6ProWidth, height: Int = Pixel6ProHeight): DeviceConfig =
    DeviceConfig.PIXEL_6_PRO.copy(
        screenWidth = width,
        screenHeight = height,
        xdpi = 320,
        ydpi = 320,
        density = Density.XHIGH,
    )

/** [panels] under each other as an answer of Insights has them, 16 dp apart and from the frame's top. */
@Composable
fun PanelsFrame(panels: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        panels.forEach { panel -> panel() }
    }
}

// At 2 pixels a dp.
private const val Pixel6ProWidth = 822
private const val Pixel6ProHeight = 1_782
