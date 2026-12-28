package com.nivy.widget.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nivy.base.DefaultCornerRadiusDp
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.data.preferences.AppPreferences
import com.nivy.design.system.colors.colors
import com.nivy.domain.WidgetCornerRadius
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/**
 * What the settings choose of how a widget looks: the app's [theme], the [palette] its accent comes from,
 * [minimal] colors, and the app's [cornerRadius], which is 16 dp on every phone before Android 12 (see
 * [WidgetCorners]).
 */
@Immutable
data class WidgetLook(
    val theme: Theme,
    val palette: ColorPalette,
    val minimal: Boolean,
    val cornerRadius: Dp,
) {
    /** The colors this look gives a widget, the wallpaper's accent among them where it's the one chosen. */
    @Composable
    @ReadOnlyComposable
    fun colors(): WidgetColors {
        val colors = widgetColors(theme, palette.colors(), minimal)
        return palette.wallpaperAccent(theme, minimal)?.let(colors::onWallpaper) ?: colors
    }

    /** The corners this look gives a widget [size] large. */
    fun corners(size: DpSize): WidgetCorners = WidgetCorners(cornerRadius, size)
}

/**
 * The [look] the settings choose, as it changes: read from what's stored, not from what the app's screens
 * hold, so it's the same in a process started for a widget alone. A widget reads the first look before it's
 * composed, so that it's never drawn in another, and collects the rest in its composition: while Glance keeps
 * a widget composed, it draws it again without calling provideGlance, so what only that read would stay.
 */
class WidgetLookSettings @Inject constructor(
    appPreferences: AppPreferences,
    cornerRadius: WidgetCornerRadius,
) {
    val look: Flow<WidgetLook> = combine(
        // It says nothing until a theme is stored: until then the app follows the phone's light or dark.
        appPreferences.theme.onStart { emit(appPreferences.settings()?.theme ?: Theme.AUTO) },
        appPreferences.colorPalette,
        appPreferences.minimalColors,
        appPreferences.cornerRadius.map { (cornerRadius.dp() ?: DefaultCornerRadiusDp).dp },
        ::WidgetLook,
    ).distinctUntilChanged()
}
