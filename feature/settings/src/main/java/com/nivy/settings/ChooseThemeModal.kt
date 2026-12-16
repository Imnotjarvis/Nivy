package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.Theme
import com.nivy.ui.R
import java.util.UUID

/** The theme as Settings names it: "Light", "Dark", "Black" or "Like my phone". */
@Composable
@ReadOnlyComposable
internal fun Theme.label(): String = stringResource(
    when (this) {
        Theme.LIGHT -> R.string.theme_light
        Theme.DARK -> R.string.theme_dark
        Theme.AMOLED_DARK -> R.string.theme_black
        Theme.AUTO -> R.string.like_my_phone
    }
)

/** Picks the app's theme: a tap applies it and closes the dialog. */
@Composable
internal fun BoxWithConstraintsScope.ChooseThemeModal(
    visible: Boolean,
    selected: Theme,
    dismiss: () -> Unit,
    onSelect: (Theme) -> Unit,
) = ChooseOptionModal(
    id = ModalId,
    visible = visible,
    title = stringResource(R.string.theme),
    options = ThemeChoices,
    selected = selected,
    label = { it.label() },
    style = MaterialTheme.typography.bodyLarge,
    tag = { "theme_${it.name}" },
    dismiss = dismiss,
    onSelect = onSelect,
)

// The themes as the dialog lists them: the phone's last, as it's one of the others in turn.
private val ThemeChoices = listOf(Theme.LIGHT, Theme.DARK, Theme.AMOLED_DARK, Theme.AUTO)
private val ModalId = UUID.randomUUID()
