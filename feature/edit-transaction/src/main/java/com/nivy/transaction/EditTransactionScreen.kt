package com.nivy.transaction

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.utils.hideKeyboard
import com.nivy.domain.RootScreen
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.component.edit.core.Description
import com.nivy.wallet.ui.component.tags.AddTagButton
import com.nivy.wallet.ui.edit.core.Category
import com.nivy.wallet.ui.edit.core.DueDate
import com.nivy.wallet.ui.edit.core.EditBottomSheet
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.wallet.ui.theme.components.AddPrimaryAttributeButton
import com.nivy.wallet.ui.theme.components.CardChoice
import com.nivy.wallet.ui.theme.components.CustomExchangeRateCard
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalCheck
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import java.time.Instant
import java.time.LocalDateTime
import kotlin.math.roundToInt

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
    // How high the amount panel covers the screen: the card list stays clear of it.
    var bottomSheetHeight by remember { mutableStateOf(0.dp) }

    var titleTextFieldValue by remember(state.initialTitle) {
        mutableStateOf(TextFieldValue(state.initialTitle ?: ""))
    }
    val titleFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    // This is to scroll the column to the customExchangeCard composable when it is shown
    var customExchangeRatePosition by remember { mutableFloatStateOf(0F) }
    val rateCardGap = with(LocalDensity.current) { RateCardGap.toPx() }
    LaunchedEffect(key1 = state.customExchangeRateState.showCard) {
        val scrollInt =
            if (state.customExchangeRateState.showCard) customExchangeRatePosition.roundToInt() else 0
        scrollState.animateScrollTo(scrollInt)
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
            showDuplicateButton = true,
            onDuplicate = { onEvent(EditTransactionViewEvent.Duplicate) }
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

        Spacer(Modifier.height(32.dp))

        Category(category = state.category, onChooseCategory = { open.chooseCategory = true })

        Spacer(Modifier.height(16.dp))

        AddTagButton(transactionAssociatedTags = state.transactionAssociatedTags, onClick = { open.tags = true })

        Spacer(Modifier.height(32.dp))

        Fold(value = state.dueDate, loaded = state.loaded) { dueDate ->
            PlannedDueDate(dueDate = dueDate) { onEvent(EditTransactionViewEvent.OnDueDateChanged(it)) }

            Spacer(Modifier.height(12.dp))
        }

        Description(
            description = state.description,
            onAddDescription = { open.description = true },
            onEditDescription = { open.description = true }
        )

        DateAndLeftOut(state = state, onEvent = onEvent)

        Fold(value = state.creditCards.ifEmpty { null }, loaded = state.loaded) { cards ->
            Spacer(Modifier.height(12.dp))

            CardChoice(
                cards = cards,
                selected = state.creditCard,
                onSelect = { onEvent(EditTransactionViewEvent.OnCreditCardChanged(it)) },
                coveredBottom = { bottomSheetHeight },
            )
        }

        Fold(value = state.chargeDate, loaded = state.loaded) { chargeDate ->
            Spacer(Modifier.height(8.dp))

            ChargeDate(
                chargeDate = chargeDate,
                canMoveEarlier = state.canMoveChargeEarlier,
                onMove = { onEvent(EditTransactionViewEvent.OnMoveCharge(it)) },
            )
        }

        Fold(
            visible = state.showsRateCard,
            loaded = state.loaded,
            // How far down the card is, under the gap above it.
            modifier = Modifier.onGloballyPositioned { coordinates ->
                customExchangeRatePosition = (coordinates.positionInParent().y + rateCardGap) * 0.3f
            },
        ) {
            Spacer(Modifier.height(RateCardGap))

            TransferRateCard(state = state, onEvent = onEvent, onEditRate = { open.exchangeRate = true })
        }

        Fold(visible = state.canBecomePlanned, loaded = state.loaded) {
            Spacer(Modifier.height(12.dp))

            PlanItButton(state = state, title = { titleTextFieldValue.text })
        }

        Fold(visible = state.repeatable, loaded = state.loaded) {
            Spacer(Modifier.height(12.dp))

            RepeatButton(screen = screen, state = state, title = { titleTextFieldValue.text })

            Spacer(Modifier.height(12.dp))

            QuickAddButton(state = state, title = { titleTextFieldValue.text })
        }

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

// When it was made, unless it's a payment to come, and whether it's left out of the statistics.
@Composable
private fun DateAndLeftOut(state: EditTransactionViewState, onEvent: (EditTransactionViewEvent) -> Unit) {
    TransactionDateTime(
        dateTime = state.dateTime,
        dueDateTime = state.dueDate,
        onEditDate = { onEvent(EditTransactionViewEvent.OnChangeDate) },
        onEditTime = { onEvent(EditTransactionViewEvent.OnChangeTime) },
    )
    LeftOutRow(state.leftOut, onLeftOutChange = { onEvent(EditTransactionViewEvent.OnLeftOutChanged(it)) })
}

/** A planned payment's due date; a tap picks another day, at noon. */
@Composable
private fun PlannedDueDate(dueDate: Instant, onChange: (LocalDateTime) -> Unit) {
    // looked up on tap, so previews without the activity still draw
    val context = LocalContext.current
    val timeConverter = LocalTimeConverter.current
    DueDate(dueDate = dueDate) {
        (context as RootScreen).pickDate(
            initialDate = with(timeConverter) {
                dueDate.toLocalDate()
            }
        ) {
            onChange(it.atTime(12, 0))
        }
    }
}

/** A transfer's rate between its accounts' currencies. */
@Composable
private fun TransferRateCard(
    state: EditTransactionViewState,
    onEvent: (EditTransactionViewEvent) -> Unit,
    onEditRate: () -> Unit,
) {
    CustomExchangeRateCard(
        fromCurrencyCode = state.currency,
        toCurrencyCode = state.customExchangeRateState.toCurrencyCode ?: state.currency,
        exchangeRate = state.customExchangeRateState.exchangeRate,
        onRefresh = {
            // Set exchangeRate to null to reset
            onEvent(EditTransactionViewEvent.UpdateExchangeRate(null))
        },
        onClick = onEditRate,
    )
}

// The space above a transfer's rate card.
private val RateCardGap = 12.dp

// A block that comes and goes with what the transaction is, with the space that goes with it: once
// the editor is [loaded] it opens and closes in place, what's under it following; before, as the
// transaction is read, it's drawn at once, a new block each time it comes or goes.
@Composable
private fun Fold(
    visible: Boolean,
    loaded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    key(if (loaded) null else visible) {
        AnimatedVisibility(visible = visible, modifier = modifier, enter = openInPlace(), exit = closeInPlace()) {
            Column(content = content)
        }
    }
}

// A block for a [value] that can be absent: while it closes, it's drawn with the last value it had.
@Composable
private fun <T : Any> Fold(value: T?, loaded: Boolean, content: @Composable ColumnScope.(T) -> Unit) {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    Fold(visible = value != null, loaded = loaded) {
        last.value?.let { content(it) }
    }
}

/** Turns the new transaction into a planned payment, with what's entered so far. */
@Composable
private fun PlanItButton(state: EditTransactionViewState, title: () -> String) {
    val nav = navigation()
    AddPrimaryAttributeButton(
        icon = R.drawable.ic_planned_payments,
        text = stringResource(R.string.add_planned_date_payment),
        onClick = {
            nav.back()
            nav.navigateTo(state.planned(title()))
        }
    )
}

/**
 * Plans the saved transaction to repeat: the planned payment editor opens filled with it, from its
 * date, and once saved counts it as the plan's first payment.
 */
@Composable
private fun RepeatButton(screen: EditTransactionScreen, state: EditTransactionViewState, title: () -> String) {
    val nav = navigation()
    AddPrimaryAttributeButton(
        modifier = Modifier.testTag("repeat_as_planned_payment"),
        icon = R.drawable.ic_planned_payments,
        text = stringResource(R.string.repeat_as_planned_payment),
        onClick = {
            nav.back()
            nav.navigateTo(
                state.planned(title()).copy(
                    creditCardId = state.creditCard?.id?.value,
                    startDate = state.dateTime,
                    repeatedTransactionId = screen.initialTransactionId,
                )
            )
        }
    )
}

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

/** Opens a new quick add filled in with the transaction, to add it again from the add menu in one tap. */
@Composable
private fun QuickAddButton(state: EditTransactionViewState, title: () -> String) {
    val nav = navigation()
    AddPrimaryAttributeButton(
        modifier = Modifier.testTag("save_as_quick_add"),
        icon = R.drawable.ic_plus,
        text = stringResource(R.string.save_as_quick_add),
        onClick = {
            nav.back()
            nav.navigateTo(
                EditQuickAddScreen(
                    quickAddId = null,
                    type = state.transactionType,
                    amount = state.amount,
                    accountId = state.account?.id?.value,
                    toAccountId = state.toAccount?.id?.value,
                    categoryId = state.category?.id?.value,
                    title = title(),
                    creditCardId = state.creditCard?.id?.value,
                )
            )
        }
    )
}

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

/** A transfer between two currencies shows the rate it's made at. */
private val EditTransactionViewState.showsRateCard: Boolean
    get() = transactionType == TransactionType.TRANSFER && customExchangeRateState.showCard

/** A transaction without a date yet, and not planned, can be planned instead. */
private val EditTransactionViewState.canBecomePlanned: Boolean
    get() = dueDate == null && dateTime == null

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
