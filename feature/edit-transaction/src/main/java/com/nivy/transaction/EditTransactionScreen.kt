package com.nivy.transaction

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.design.utils.hideKeyboard
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.Screen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.AmountTyping
import com.nivy.wallet.ui.edit.core.DescriptionLine
import com.nivy.wallet.ui.edit.core.EditorPage
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.wallet.ui.edit.core.rememberAmountTyping
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalCheck
import com.nivy.wallet.ui.theme.modal.ModalSave
import java.util.UUID

@Composable
fun BoxWithConstraintsScope.EditTransactionScreen(screen: EditTransactionScreen) {
    val viewModel: EditTransactionViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()

    LaunchedEffect(Unit) {
        viewModel.start(screen)
    }

    val view = LocalView.current

    UI(screen = screen, state = uiState) { event ->
        if (event is EditTransactionViewEvent.Save) view.hideKeyboard()
        viewModel.onEvent(event)
    }
}

@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    scrollState: ScrollState = rememberScrollState(),
    onEvent: (EditTransactionViewEvent) -> Unit,
) {
    val open = remember { OpenModals() }
    val typing = rememberTransactionTyping(screen, state, onEvent)

    var titleTextFieldValue by remember(state.initialTitle) {
        mutableStateOf(TextFieldValue(state.initialTitle ?: ""))
    }
    val titleFocus = remember { FocusRequester() }

    EditorPage(
        typing = typing,
        scrollState = scrollState,
        onEnter = {
            when (afterAmount(titleTextFieldValue.text, state.transactionType, state.category)) {
                Next.Title -> titleFocus.requestFocus()
                Next.Category -> open.chooseCategory = true
                Next.None -> Unit
            }
        },
        toolbar = {
            Toolbar(
                type = state.transactionType,
                // A loan record's type is the loan's: the toolbar names it without offering a change.
                typeEditable = !state.displayLoanHelper.isLoanRecord,
                initialTransactionId = screen.initialTransactionId,
                onDeleteTrnModal = typing.closing { onEvent(EditTransactionViewEvent.Delete) },
                onChangeTransactionTypeModal = typing.closing { open.changeType = true },
                menu = toolbarMenu(screen, state, typing, title = { titleTextFieldValue.text }, onEvent),
            )
        },
        underAmount = { state.receivedLabel(typing.typedAmount, typing.isHidden) },
        text = {
            Title(
                type = state.transactionType,
                titleFocus = titleFocus,
                titleTextFieldValue = titleTextFieldValue,
                setTitleTextFieldValue = { titleTextFieldValue = it },
                suggestions = state.titleSuggestions,
                scrollState = scrollState,
                onTitleChanged = { onEvent(EditTransactionViewEvent.OnTitleChanged(it)) },
                onDone = { titleDone(state.category, suggested = it, onEvent) { open.chooseCategory = true } },
            )
            DescriptionLine(description = state.description, onClick = typing.closing { open.description = true })
        },
        mainAction = {
            // The keys cover it, but a hardware keyboard still gets to it.
            ActionButton(screen = screen, state = state) {
                typing.close()
                onEvent(it)
            }
        },
    ) {
        TransactionRows(state = state, typing = typing, open = open, onEvent = onEvent)
    }

    EditTransactionModals(open = open, screen = screen, state = state, onEvent = onEvent) {
        if (shouldFocusTitle(titleTextFieldValue, state.transactionType)) {
            titleFocus.requestFocus()
        } else if (shouldFocusAmount(amount = state.amount)) {
            typing.open()
        }
    }
}

/**
 * The typing of the transaction's amount. A new one asks for its amount first, unless a quick add filled
 * it in, and starts from the screen's own: the state still has the last transaction's until it's loaded.
 */
@Composable
private fun rememberTransactionTyping(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    onEvent: (EditTransactionViewEvent) -> Unit,
): AmountTyping {
    val isNew = screen.initialTransactionId == null
    return rememberAmountTyping(
        amount = if (isNew && !state.loaded) screen.amount ?: 0.0 else state.amount,
        currency = state.currency,
        startsOpen = isNew && screen.amount == null,
    ) {
        onEvent(EditTransactionViewEvent.OnAmountChanged(it))
    }
}

/** The toolbar's menu of what takes the transaction out of the editor; none while it has nothing. */
@Composable
private fun toolbarMenu(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    typing: AmountTyping,
    title: () -> String,
    onEvent: (EditTransactionViewEvent) -> Unit,
): (@Composable () -> Unit)? {
    val actions = editorActions(
        saved = screen.initialTransactionId != null,
        repeatable = state.repeatable,
        canBecomePlanned = state.canBecomePlanned,
    )
    if (actions.isEmpty()) return null
    val nav = navigation()
    return {
        EditorMenu(actions = actions, onOpen = typing::close) { action ->
            when (action) {
                EditorAction.Duplicate -> onEvent(EditTransactionViewEvent.Duplicate)
                EditorAction.Repeat -> leave(nav, state.repeated(title(), transactionId = screen.initialTransactionId))
                EditorAction.QuickAdd -> leave(nav, state.quickAdd(title()))
                EditorAction.PlanIt -> leave(nav, state.planned(title()))
            }
        }
    }
}

// Closes the editor for [screen], the transaction's own in another editor.
internal fun leave(nav: Navigation, screen: Screen) {
    nav.backOrMain()
    nav.navigateTo(screen)
}

/**
 * A planned payment that repeats the saved transaction from its date: its editor opens filled with
 * it, and once saved counts it as the plan's first payment.
 */
private fun EditTransactionViewState.repeated(title: String, transactionId: UUID?) = planned(title).copy(
    creditCardId = creditCard?.id?.value,
    startDate = dateTime,
    repeatedTransactionId = transactionId,
)

/** A new quick add filled in with the transaction, to add it again from the add menu in one tap. */
private fun EditTransactionViewState.quickAdd(title: String) = EditQuickAddScreen(
    quickAddId = null,
    type = transactionType,
    amount = amount,
    accountId = account?.id?.value,
    toAccountId = toAccount?.id?.value,
    categoryId = category?.id?.value,
    title = title,
    creditCardId = creditCard?.id?.value,
)

// A new planned payment, in its editor, with the transaction's type, amount, accounts, category
// and text.
private fun EditTransactionViewState.planned(title: String) = EditPlannedScreen(
    plannedPaymentRuleId = null,
    type = transactionType,
    amount = amount,
    accountId = account?.id?.value,
    categoryId = category?.id?.value,
    title = title,
    description = description,
    toAccountId = toAccount?.id?.value,
)

/** Add for a new transaction; Save for an edited one, or Pay (Get) for a planned one without changes. */
@Composable
private fun ActionButton(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    onEvent: (EditTransactionViewEvent) -> Unit,
) {
    when {
        // create new mode
        screen.initialTransactionId == null -> ModalAdd(enabled = state.canSave) {
            onEvent(EditTransactionViewEvent.Save(closeScreen = true))
        }
        // normal transaction
        state.dueDate == null -> ModalSave(enabled = state.canSave) {
            onEvent(EditTransactionViewEvent.Save(closeScreen = true))
        }
        // a planned one with changes
        state.hasChanges -> ModalSave(enabled = state.canSave) {
            onEvent(EditTransactionViewEvent.Save(closeScreen = false))
        }
        // no changes, pay
        else -> ModalCheck(
            label = stringResource(
                when (state.transactionType) {
                    TransactionType.INCOME -> R.string.get
                    TransactionType.EXPENSE -> R.string.pay
                    TransactionType.TRANSFER -> R.string.transfer
                }
            )
        ) {
            onEvent(EditTransactionViewEvent.OnPayPlannedPayment)
        }
    }
}

/** Once the title is done: the category its suggestion brings, unless one is chosen; with none, the list. */
private fun titleDone(
    chosen: Category?,
    suggested: Category?,
    onEvent: (EditTransactionViewEvent) -> Unit,
    chooseCategory: () -> Unit,
) {
    when (val next = afterTitle(chosen = chosen, suggested = suggested)) {
        is AfterTitle.Choose -> onEvent(EditTransactionViewEvent.OnCategoryChanged(next.category))
        AfterTitle.Ask -> chooseCategory()
        AfterTitle.Keep -> Unit
    }
}

private fun shouldFocusTitle(
    titleTextFieldValue: TextFieldValue,
    type: TransactionType
): Boolean = titleTextFieldValue.text.isBlank() && type != TransactionType.TRANSFER

private fun shouldFocusAmount(amount: Double) = amount == 0.0
