package com.nivy.planned.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.wallet.ui.edit.core.DescriptionLine
import com.nivy.wallet.ui.edit.core.EditorPage
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.NewItemSteps
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.wallet.ui.edit.core.rememberAmountTyping
import com.nivy.wallet.ui.edit.core.typedTitle
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.utils.amountKind
import kotlinx.collections.immutable.persistentListOf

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

/** The planned payment's page. A new one asks for what it lacks, one thing after the other ([NewItemSteps]). */
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditPlannedScreen,
    state: EditPlannedScreenState,
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditPlannedScreenEvent) -> Unit,
) {
    val isNew = screen.plannedPaymentRuleId == null
    val plan = if (state.loaded) state else screen.unread()
    var titleTextFieldValue by retain(plan.initialTitle) { typedTitle(plan.initialTitle) }
    val titleFocus = remember { FocusRequester() }
    val open = remember { OpenModals() }

    val steps = retain { NewItemSteps() }
    val lacks = { step: NewItemStep -> plan.lacks(step, opened = screen, title = titleTextFieldValue.text) }
    val typing = rememberAmountTyping(
        amount = plan.amount,
        currency = plan.currency,
        startsOpen = steps.next(lacks) == NewItemStep.Amount,
        kind = plan.transactionType.amountKind,
    ) {
        onEvent(EditPlannedScreenEvent.OnAmountChanged(it))
    }
    val ask = { step: NewItemStep? ->
        when (step) {
            NewItemStep.Type -> open.changeType = true
            NewItemStep.Amount -> typing.open()
            NewItemStep.Category -> open.chooseCategory = true
            NewItemStep.Schedule -> open.schedule = plan.scheduleModalData()
            NewItemStep.Title -> titleFocus.requestFocus()
            null -> Unit
        }
    }
    LaunchedEffect(state.loaded) {
        if (state.loaded) ask(steps.first(lacks))
    }

    EditorPage(
        typing = typing,
        scrollState = scrollState,
        onEnter = { ask(steps.after(NewItemStep.Amount, lacks)) },
        toolbar = {
            Toolbar(
                type = plan.transactionType,
                initialTransactionId = screen.plannedPaymentRuleId,
                onDeleteTrnModal = typing.closing { onEvent(EditPlannedScreenEvent.OnDelete) },
                onChangeTransactionTypeModal = typing.closing { open.changeType = true },
            )
        },
        text = {
            Title(
                type = plan.transactionType,
                titleFocus = titleFocus,
                titleTextFieldValue = titleTextFieldValue,
                setTitleTextFieldValue = { titleTextFieldValue = it },
                suggestions = persistentListOf(), // DO NOT display title suggestions for "Planned Payments"
                onTitleChanged = {
                    // Typed before a saved plan is read, it would replace that plan's title unseen.
                    if (state.loaded || isNew) onEvent(EditPlannedScreenEvent.OnTitleChanged(it))
                },
            )
            DescriptionLine(description = plan.description, onClick = typing.closing { open.description = true })
        },
        mainAction = {
            // Add when the plan is new, Save when it's changed.
            ModalAddSave(item = screen.plannedPaymentRuleId, enabled = plan.canSave) {
                typing.close()
                onEvent(EditPlannedScreenEvent.OnSave)
            }
        },
    ) {
        PlanRows(state = plan, typing = typing, open = open, onEvent = onEvent)
    }

    EditPlannedModals(
        open = open,
        state = plan,
        onEvent = onEvent,
        afterStep = { ask(steps.after(it, lacks)) },
    )
}
