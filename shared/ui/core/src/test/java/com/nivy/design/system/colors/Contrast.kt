package com.nivy.design.system.colors

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The contrast ratio of two colors as WCAG measures it: the tests' own measure, not the app's. */
internal fun contrast(a: Color, b: Color): Double {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
}

/** The contrast ratio text needs. */
internal const val TextContrast = 4.5
