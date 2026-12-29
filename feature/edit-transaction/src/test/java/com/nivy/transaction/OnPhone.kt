package com.nivy.transaction

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import java.time.LocalDateTime
import java.util.UUID

/** November 7, 2026, noon, in UTC: the clock is stopped on it, so dates read the same on every run. */
internal val November7 = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

/** The editor on a phone, in the app's [theme], with the phone's own [keyboard] while that's open. */
@Composable
internal fun OnPhone(
    theme: Theme = Theme.LIGHT,
    keyboard: Dp = 0.dp,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    PhoneWindow(keyboard = keyboard) {
        NivyPreview(theme = theme, timeProvider = November7, content = content)
    }
}

/** The editor's page showing [state]: a transaction saved already, unless its [screen] opens another. */
@Composable
@NonRestartableComposable
internal fun BoxWithConstraintsScope.Editor(
    state: EditTransactionViewState,
    screen: EditTransactionScreen = state.saved(),
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditTransactionViewEvent) -> Unit = {},
) {
    UI(screen = screen, state = state, scrollState = scrollState, onEvent = onEvent)
}

/** One of the editor's sheets over its page showing [state], the one [open] opens. */
@Composable
internal fun BoxWithConstraintsScope.EditorSheet(state: EditTransactionViewState, open: OpenModals.() -> Unit) {
    Editor(state)
    EditTransactionModals(
        open = remember { OpenModals().apply(open) },
        screen = state.saved(),
        state = state,
        isAmountHidden = false,
        onEvent = {},
        afterCategoryChoice = {},
    )
}

private fun EditTransactionViewState.saved() =
    EditTransactionScreen(initialTransactionId = UUID(0, 1), type = transactionType)
