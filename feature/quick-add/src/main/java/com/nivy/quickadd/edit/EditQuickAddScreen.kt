package com.nivy.quickadd.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.AmountTyping
import com.nivy.wallet.ui.edit.core.CategoryRow
import com.nivy.wallet.ui.edit.core.EditorFold
import com.nivy.wallet.ui.edit.core.EditorPage
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.NewItemSteps
import com.nivy.wallet.ui.edit.core.OpenDialogs
import com.nivy.wallet.ui.edit.core.PayWithRow
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.ToAccountRow
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.wallet.ui.edit.core.rememberAmountTyping
import com.nivy.wallet.ui.edit.core.typedTitle
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.utils.amountKind
import kotlinx.collections.immutable.persistentListOf

@Composable
fun BoxWithConstraintsScope.EditQuickAddScreen(screen: EditQuickAddScreen) {
    val viewModel: EditQuickAddViewModel = screenScopedViewModel()
    val state = viewModel.uiState()
    LaunchedEffect(Unit) {
        viewModel.start(screen)
    }
    UI(screen = screen, state = state, onEvent = viewModel::onEvent)
}

/** The quick add's page. A new one asks for what it lacks, one thing after the other ([NewItemSteps]). */
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditQuickAddScreen,
    state: EditQuickAddState,
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditQuickAddEvent) -> Unit,
) {
    val isNew = screen.quickAddId == null
    val quickAdd = if (state.loaded) state else screen.unread()
    var titleTextFieldValue by retain(quickAdd.initialTitle) { typedTitle(quickAdd.initialTitle) }
    val titleFocus = remember { FocusRequester() }
    val open = remember { OpenDialogs() }

    val steps = retain { NewItemSteps() }
    val lacks = { step: NewItemStep -> quickAdd.lacks(step, opened = screen, title = titleTextFieldValue.text) }
    val typing = rememberAmountTyping(
        amount = quickAdd.amount,
        currency = quickAdd.currency,
        startsOpen = steps.next(lacks) == NewItemStep.Amount,
        // Whether a saved one has an amount isn't known until it's read.
        emptyAmount = stringResource(R.string.any_amount).takeIf { state.loaded || isNew },
        kind = quickAdd.type.amountKind,
    ) {
        onEvent(EditQuickAddEvent.OnAmountChanged(it))
    }
    val ask = { step: NewItemStep? ->
        when (step) {
            NewItemStep.Type -> open.changeType = true
            NewItemStep.Amount -> typing.open()
            NewItemStep.Category -> open.chooseCategory = true
            NewItemStep.Title -> titleFocus.requestFocus()
            NewItemStep.Schedule, null -> Unit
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
                type = quickAdd.type,
                initialTransactionId = screen.quickAddId,
                onDeleteTrnModal = typing.closing { onEvent(EditQuickAddEvent.OnDelete) },
                onChangeTransactionTypeModal = typing.closing { open.changeType = true },
            )
        },
        text = {
            Title(
                type = quickAdd.type,
                titleFocus = titleFocus,
                titleTextFieldValue = titleTextFieldValue,
                setTitleTextFieldValue = { titleTextFieldValue = it },
                suggestions = persistentListOf(),
                onTitleChanged = {
                    // Typed before a saved quick add is read, it would replace that one's title unseen.
                    if (state.loaded || isNew) onEvent(EditQuickAddEvent.OnTitleChanged(it))
                },
            )
            // Its rows stand as far from the title's line as they would from a description.
            Spacer(Modifier.height(16.dp))
        },
        mainAction = {
            // Add when the quick add is new, Save when it's changed.
            ModalAddSave(item = screen.quickAddId, enabled = quickAdd.canSave) {
                typing.close()
                onEvent(EditQuickAddEvent.OnSave)
            }
        },
    ) {
        QuickAddRows(state = quickAdd, typing = typing, open = open)
    }

    EditQuickAddModals(
        open = open,
        state = quickAdd,
        onEvent = onEvent,
        afterStep = { ask(steps.after(it, lacks)) },
    )
}

/**
 * What the quick add has besides its amount and title, each on a row of its own, always in this order. A tap
 * on any of them closes the number keys first ([typing]).
 */
@Composable
private fun QuickAddRows(state: EditQuickAddState, typing: AmountTyping, open: OpenDialogs) {
    PayWithRow(
        type = state.type,
        account = state.account,
        creditCard = state.creditCard,
        loaded = state.loaded,
        onClick = typing.closing { open.payWith = true },
    )

    EditorFold(value = Unit.takeIf { state.type == TransactionType.TRANSFER }, loaded = state.loaded) {
        ToAccountRow(account = state.toAccount, onClick = typing.closing { open.toAccount = true })
    }

    CategoryRow(category = state.category, onClick = typing.closing { open.chooseCategory = true })
}
