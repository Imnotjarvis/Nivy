package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.utils.amountKind
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * The page a planned payment's and a quick add's editor share, on [savedItem], or on a new one when that's
 * null. A new one asks for what it lacks, one thing after the other ([NewItemSteps]): its type only when it
 * was opened with nothing given, without [typeGiven].
 *
 * What's [underTitle], the last [rows] and the [dialogs] over them are each editor's own. A plan's schedule is
 * asked for with [askSchedule] until it's [scheduled]; a quick add has none to ask for. [emptyAmount] is
 * what an amount that can be left empty reads.
 */
@Composable
fun BoxWithConstraintsScope.ItemFormPage(
    savedItem: UUID?,
    form: ItemFormState,
    onEvent: (ItemFormEvent) -> Unit,
    typeGiven: Boolean,
    scrollState: ScrollState,
    underTitle: @Composable (AmountTyping) -> Unit,
    open: OpenDialogs = remember { OpenDialogs() },
    emptyAmount: String? = null,
    scheduled: Boolean = true,
    askSchedule: () -> Unit = {},
    rows: @Composable (AmountTyping) -> Unit = {},
    dialogs: @Composable BoxWithConstraintsScope.(afterSchedule: () -> Unit) -> Unit = {},
) {
    // Whether a saved one has a title or an amount isn't known until it's read.
    val known = form.loaded || savedItem == null
    var title by retain(form.initialTitle) { typedTitle(form.initialTitle) }
    val titleFocus = remember { FocusRequester() }

    val steps = retain { NewItemSteps() }
    val lacks = { step: NewItemStep -> form.lacks(step, savedItem, typeGiven, scheduled, title.text) }
    val typing = rememberAmountTyping(
        amount = form.amount,
        currency = form.currency,
        startsOpen = steps.next(lacks) == NewItemStep.Amount,
        emptyAmount = emptyAmount.takeIf { known },
        kind = form.type.amountKind,
    ) {
        onEvent(ItemFormEvent.OnAmountChanged(it))
    }
    val ask: (NewItemStep?) -> Unit = { step ->
        when (step) {
            NewItemStep.Type -> open.changeType = true
            NewItemStep.Amount -> typing.open()
            NewItemStep.Category -> open.chooseCategory = true
            NewItemStep.Schedule -> askSchedule()
            NewItemStep.Title -> titleFocus.requestFocus()
            null -> Unit
        }
    }
    val askAfter = { step: NewItemStep -> ask(steps.after(step, lacks)) }
    LaunchedEffect(form.loaded) {
        if (form.loaded) ask(steps.first(lacks))
    }

    EditorPage(
        typing = typing,
        scrollState = scrollState,
        onEnter = { askAfter(NewItemStep.Amount) },
        toolbar = {
            Toolbar(
                type = form.type,
                initialTransactionId = savedItem,
                onDeleteTrnModal = typing.closing { onEvent(ItemFormEvent.OnDelete) },
                onChangeTransactionTypeModal = typing.closing { open.changeType = true },
            )
        },
        text = {
            Title(
                type = form.type,
                titleFocus = titleFocus,
                titleTextFieldValue = title,
                setTitleTextFieldValue = { title = it },
                suggestions = persistentListOf(),
                // Typed before a saved one is read, it would replace its title unseen.
                onTitleChanged = { if (known) onEvent(ItemFormEvent.OnTitleChanged(it)) },
                onDone = { askAfter(NewItemStep.Title) },
            )
            underTitle(typing)
        },
        mainAction = {
            // Add when it's new, Save when it's changed.
            ModalAddSave(item = savedItem, enabled = form.canSave) {
                typing.close()
                onEvent(ItemFormEvent.OnSave)
            }
        },
    ) {
        PayWithRow(
            type = form.type,
            account = form.account,
            creditCard = form.creditCard,
            loaded = form.loaded,
            onClick = typing.closing { open.payWith = true },
        )
        EditorFold(value = Unit.takeIf { form.type == TransactionType.TRANSFER }, loaded = form.loaded) {
            ToAccountRow(account = form.toAccount, onClick = typing.closing { open.toAccount = true })
        }
        CategoryRow(category = form.category, onClick = typing.closing { open.chooseCategory = true })
        rows(typing)
    }

    ItemFormDialogs(open = open, form = form, onEvent = onEvent, afterStep = askAfter)
    dialogs { askAfter(NewItemStep.Schedule) }
}

/**
 * Whether a new item lacks what [step] asks for, with the [title] typed so far; a [savedItem] is asked for
 * nothing. One that has no schedule to set is [scheduled] too.
 */
fun ItemFormState.lacks(
    step: NewItemStep,
    savedItem: UUID?,
    typeGiven: Boolean,
    scheduled: Boolean,
    title: String,
): Boolean =
    savedItem == null && when (step) {
        NewItemStep.Type -> !typeGiven
        NewItemStep.Amount -> amount == 0.0
        NewItemStep.Category -> category == null
        NewItemStep.Schedule -> !scheduled
        NewItemStep.Title -> title.isBlank()
    }

/** The dialogs both have, each shown while [open] says so. [afterStep] runs once one has its answer. */
@Composable
private fun BoxWithConstraintsScope.ItemFormDialogs(
    open: OpenDialogs,
    form: ItemFormState,
    onEvent: (ItemFormEvent) -> Unit,
    afterStep: (NewItemStep) -> Unit,
) {
    AccountSheets(
        open = open,
        type = form.type,
        accounts = form.accountChoices,
        account = form.account,
        creditCard = form.creditCard,
        toAccount = form.toAccount,
        onPayWith = { account, card -> onEvent(ItemFormEvent.OnPayWithChanged(account, card)) },
        onToAccount = { onEvent(ItemFormEvent.OnToAccountChanged(it)) },
        onCreateAccount = { onEvent(ItemFormEvent.OnCreateAccount(it)) },
    )

    CategoryDialogs(
        open = open,
        category = form.category,
        categories = form.categories,
        mostUsed = form.mostUsedCategories,
        onChoose = { onEvent(ItemFormEvent.OnCategoryChanged(it)) },
        onCreate = {
            onEvent(ItemFormEvent.OnCreateCategory(it))
            afterStep(NewItemStep.Category)
        },
        onEdit = { onEvent(ItemFormEvent.OnEditCategory(it)) },
        afterChoice = { afterStep(NewItemStep.Category) },
    )

    ChangeTransactionTypeModal(
        title = stringResource(R.string.set_payment_type),
        visible = open.changeType,
        includeTransferType = true,
        initialType = form.type,
        dismiss = {
            open.changeType = false
            // Closed without a choice too: it keeps the type it opened with.
            afterStep(NewItemStep.Type)
        },
    ) {
        onEvent(ItemFormEvent.OnTypeChanged(it))
    }
}
