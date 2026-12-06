package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength

/** Which of the look settings' dialogs are open: each opens from its row in the settings. */
@Stable
internal class LookDialogs {
    var cornerRadius by mutableStateOf(false)
    var colors by mutableStateOf(false)
    var colorStrength by mutableStateOf(false)
    var bottomBar by mutableStateOf(false)
    var glass by mutableStateOf(false)
}

/** The dialogs of the settings for how the app looks, each shown while [open] says so. */
@Composable
internal fun BoxWithConstraintsScope.LookSettingsDialogs(
    open: LookDialogs,
    onSetCornerRadius: (Int?) -> Unit,
    onSetMinimalColors: (Boolean) -> Unit,
    onSetColorPalette: (ColorPalette) -> Unit,
    onSetColorStrength: (ColorStrength) -> Unit,
    onSetBottomBarStyle: (BottomBarStyle) -> Unit,
    onSetGlass: (Int) -> Unit,
) {
    ChooseCornerRadiusModal(
        visible = open.cornerRadius,
        dismiss = { open.cornerRadius = false },
        onSet = onSetCornerRadius,
    )

    ChooseColorsModal(
        visible = open.colors,
        dismiss = { open.colors = false },
        onChoosePalette = onSetColorPalette,
        onChooseMinimal = { onSetMinimalColors(true) },
    )

    ChooseColorStrengthModal(
        visible = open.colorStrength,
        dismiss = { open.colorStrength = false },
        onSet = onSetColorStrength,
    )

    ChooseBottomBarStyleModal(
        visible = open.bottomBar,
        dismiss = { open.bottomBar = false },
        onChoose = onSetBottomBarStyle,
    )

    ChooseGlassModal(
        visible = open.glass,
        dismiss = { open.glass = false },
        onSet = onSetGlass,
    )
}
