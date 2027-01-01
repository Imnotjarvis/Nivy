package com.nivy.quickadd.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import com.nivy.base.model.Theme
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormState

/** The editor on a phone, in the app's [theme]. */
@Composable
internal fun OnPhone(theme: Theme = Theme.LIGHT, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    PhoneWindow {
        NivyPreview(theme = theme, content = content)
    }
}

/** The editor's page showing [state]: a quick add saved already, unless its [screen] opens a new one. */
@Composable
@NonRestartableComposable
internal fun BoxWithConstraintsScope.Editor(
    state: ItemFormState,
    screen: EditQuickAddScreen = SavedQuickAdd.copy(type = state.type),
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (ItemFormEvent) -> Unit = {},
) {
    UI(screen = screen, state = state, scrollState = scrollState, onEvent = onEvent)
}
