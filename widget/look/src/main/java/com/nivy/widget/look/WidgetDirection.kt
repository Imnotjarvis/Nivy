package com.nivy.widget.look

import android.content.res.Resources
import android.view.View
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.layout.absolutePadding

/**
 * Whether the launcher lays widgets out from right to left, as it does on a phone set to Arabic or Hebrew:
 * a row then begins at the right, and what's at the start of a box is at its right. The app itself is laid
 * out from left to right on every phone, and can be in English where the phone's own language is another,
 * so this goes by the phone's.
 */
internal fun launcherReadsRightToLeft(): Boolean =
    Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

/**
 * Padding on each side as the launcher takes them: [start] is where it begins a row, the left on most
 * phones. Glance's own padding by start and end goes by the app's language, not by the launcher's.
 */
fun GlanceModifier.paddingBySide(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    end: Dp = 0.dp,
    bottom: Dp = 0.dp,
): GlanceModifier = if (launcherReadsRightToLeft()) {
    absolutePadding(left = end, top = top, right = start, bottom = bottom)
} else {
    absolutePadding(left = start, top = top, right = end, bottom = bottom)
}
