package com.nivy.quickadd.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormPage
import com.nivy.wallet.ui.edit.core.ItemFormState

@Composable
fun BoxWithConstraintsScope.EditQuickAddScreen(screen: EditQuickAddScreen) {
    val viewModel: EditQuickAddViewModel = screenScopedViewModel()
    val state = viewModel.uiState()
    LaunchedEffect(Unit) {
        viewModel.start(screen)
    }
    UI(screen = screen, state = state, onEvent = viewModel::onEvent)
}

/** The quick add's page: what it shares with a planned payment's, and nothing else. */
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditQuickAddScreen,
    state: ItemFormState,
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (ItemFormEvent) -> Unit,
) {
    ItemFormPage(
        savedItem = screen.quickAddId,
        form = if (state.loaded) state else screen.unread(),
        onEvent = onEvent,
        typeGiven = screen.accountId != null,
        scrollState = scrollState,
        emptyAmount = stringResource(R.string.any_amount),
        // Its rows stand as far from the title's line as they would from a description.
        underTitle = { Spacer(Modifier.height(16.dp)) },
    )
}

/** What the editor shows until its quick add is read: what it was opened with, and nothing of the last one. */
private fun EditQuickAddScreen.unread() = ItemFormState(type = type, amount = amount ?: 0.0, initialTitle = title)
