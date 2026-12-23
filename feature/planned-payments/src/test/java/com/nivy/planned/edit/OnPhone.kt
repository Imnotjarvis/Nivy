package com.nivy.planned.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditPlannedScreen
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import java.time.LocalDateTime

/** November 16, 2026, noon, in UTC: the clock is stopped on it, so dates read the same on every run. */
internal val November16 = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

/** The editor on a phone, in the app's [theme]. */
@Composable
internal fun OnPhone(theme: Theme = Theme.LIGHT, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    PhoneWindow {
        NivyPreview(theme = theme, timeProvider = November16, content = content)
    }
}

/** The editor's page showing [state]: a plan saved already, unless its [screen] opens a new one. */
@Composable
@NonRestartableComposable
internal fun BoxWithConstraintsScope.Editor(
    state: EditPlannedScreenState,
    screen: EditPlannedScreen = SavedPlan.copy(type = state.transactionType),
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditPlannedScreenEvent) -> Unit = {},
) {
    UI(screen = screen, state = state, scrollState = scrollState, onEvent = onEvent)
}
