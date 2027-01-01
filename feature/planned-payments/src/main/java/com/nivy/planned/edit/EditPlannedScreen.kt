package com.nivy.planned.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.wallet.ui.edit.core.DescriptionLine
import com.nivy.wallet.ui.edit.core.ItemFormPage

@Composable
fun BoxWithConstraintsScope.EditPlannedScreen(screen: EditPlannedScreen) {
    val viewModel: EditPlannedViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()
    LaunchedEffect(Unit) {
        viewModel.start(screen)
    }

    UI(
        screen = screen,
        state = uiState,
        onEvent = viewModel::onEvent
    )
}

/** The planned payment's page: what it shares with a quick add's, and its description, schedule and automatic. */
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditPlannedScreen,
    state: EditPlannedScreenState,
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditPlannedScreenEvent) -> Unit,
) {
    val plan = if (state.form.loaded) state else screen.unread()
    val open = remember { OpenModals() }

    ItemFormPage(
        savedItem = screen.plannedPaymentRuleId,
        form = plan.form,
        onEvent = { onEvent(EditPlannedScreenEvent.OnForm(it)) },
        typeGiven = screen.accountId != null,
        scrollState = scrollState,
        open = open,
        scheduled = plan.schedule != ScheduleShown.None,
        askSchedule = { open.schedule = plan.scheduleModalData() },
        underTitle = { typing ->
            DescriptionLine(description = plan.description, onClick = typing.closing { open.description = true })
        },
        rows = { typing -> PlanRows(state = plan, typing = typing, open = open, onEvent = onEvent) },
        dialogs = { afterSchedule ->
            EditPlannedModals(open = open, state = plan, onEvent = onEvent, afterSchedule = afterSchedule)
        },
    )
}
