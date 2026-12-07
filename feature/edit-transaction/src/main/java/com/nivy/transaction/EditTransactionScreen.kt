package com.nivy.transaction

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.design.system.colors.Gray
import com.nivy.design.utils.hideKeyboard
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.Screen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.EditBottomSheet
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalCheck
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.utils.isNotNullOrBlank
import java.util.UUID

@ExperimentalFoundationApi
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

@ExperimentalFoundationApi
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
    onEvent: (EditTransactionViewEvent) -> Unit,
) {
    val open = remember { OpenModals() }
    // How high the amount panel covers the screen: the rate, as it comes, stays clear of it.
    var bottomSheetHeight by remember { mutableStateOf(0.dp) }

    var titleTextFieldValue by remember(state.initialTitle) {
        mutableStateOf(TextFieldValue(state.initialTitle ?: ""))
    }
    val titleFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    // Once the rate goes, back to the top; as it comes, it moves into view itself.
    LaunchedEffect(state.showsRateCard) {
        if (!state.showsRateCard) scrollState.animateScrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
    ) {
        Spacer(Modifier.height(16.dp))

        Toolbar(
            // Setting the transaction type to TransactionType.TRANSFER for transactions associated
            // with loan record to hide the ChangeTransactionType Button
            type = if (state.displayLoanHelper.isLoanRecord) TransactionType.TRANSFER else state.transactionType,
            initialTransactionId = screen.initialTransactionId,
            onDeleteTrnModal = { open.delete = true },
            onChangeTransactionTypeModal = { open.changeType = true },
            menu = toolbarMenu(screen, state, title = { titleTextFieldValue.text }, onEvent),
        )

        Spacer(Modifier.height(32.dp))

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

        state.displayLoanHelper.loanCaption?.let { LoanCaption(it) }

        DescriptionLine(description = state.description) { open.description = true }

        Spacer(Modifier.height(16.dp))

        EditorChips(state = state, open = open, onEvent = onEvent, coveredBottom = { bottomSheetHeight })

        Spacer(Modifier.height(600.dp)) // scroll hack
    }

    LaunchedEffect(Unit) {
        // A new transaction asks for its amount first, unless a quick add filled it in.
        if (screen.initialTransactionId == null && screen.amount == null) {
            open.amount = true
        }
    }

    EditBottomSheet(
        onHeightChanged = { bottomSheetHeight = it },
        initialTransactionId = screen.initialTransactionId,
        type = state.transactionType,
        accounts = state.accounts,
        selectedAccount = state.account,
        toAccount = state.toAccount,
        amount = state.amount,
        currency = state.currency,
        convertedAmount = state.customExchangeRateState.convertedAmount,
        convertedAmountCurrencyCode = state.customExchangeRateState.toCurrencyCode,
        actionButton = { ActionButton(screen = screen, state = state, onEvent = onEvent) },
        amountModalShown = open.amount,
        setAmountModalShown = { open.amount = it },
        onAmountChanged = {
            onEvent(EditTransactionViewEvent.OnAmountChanged(it))
            when (afterAmount(titleTextFieldValue.text, state.transactionType, state.category)) {
                Next.Title -> titleFocus.requestFocus()
                Next.Category -> open.chooseCategory = true
                Next.None -> Unit
            }
        },
        onSelectedAccountChanged = {
            if (state.displayLoanHelper.isLoan && state.account?.asset != it.asset) {
                open.loanAccount = it
            } else {
                onEvent(EditTransactionViewEvent.OnAccountChanged(it))
            }
        },
        onToAccountChanged = { onEvent(EditTransactionViewEvent.OnToAccountChanged(it)) },
        onAddNewAccount = {
            open.newAccount = AccountModalData(account = null, baseCurrency = state.currency, balance = 0.0)
        }
    )

    EditTransactionModals(open = open, screen = screen, state = state, onEvent = onEvent) {
        if (shouldFocusTitle(titleTextFieldValue, state.transactionType)) {
            titleFocus.requestFocus()
        } else if (shouldFocusAmount(amount = state.amount)) {
            open.amount = true
        }
    }
}

@Composable
private fun LoanCaption(caption: String) {
    Spacer(modifier = Modifier.height(8.dp))

    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = caption,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.inverseSurface,
            fontWeight = FontWeight.Normal
        )
    )
}

/** Under the title, in line with its text: the description, or an offer to add one; a tap edits it. */
@Composable
private fun DescriptionLine(description: String?, onClick: () -> Unit) {
    val set = description.isNotNullOrBlank()
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = if (set) Modifier.testTag("trn_description") else Modifier,
            text = if (set) description.orEmpty() else stringResource(R.string.add_description),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (set) MaterialTheme.colorScheme.onSurface else Gray,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The toolbar's menu of what takes the transaction out of the editor; none while it has nothing. */
@Composable
private fun toolbarMenu(
    screen: EditTransactionScreen,
    state: EditTransactionViewState,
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
        EditorMenu(actions = actions) { action ->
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
private fun leave(nav: Navigation, screen: Screen) {
    nav.back()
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
