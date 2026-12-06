package com.nivy.planned.edit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.base.model.IntervalType
import com.nivy.design.system.glass.glassPage
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.edit.core.Category
import com.nivy.wallet.ui.component.edit.core.Description
import com.nivy.wallet.ui.edit.core.EditBottomSheet
import com.nivy.wallet.ui.edit.core.Title
import com.nivy.wallet.ui.edit.core.Toolbar
import com.nivy.design.system.colors.Orange
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.components.CardChoice
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.ModalSet
import com.nivy.wallet.ui.theme.modal.RecurringRuleModal
import com.nivy.wallet.ui.theme.modal.RecurringRuleModalData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.CategoryModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDateTime

@ExperimentalFoundationApi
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

/**
 * Flow Empty: Type -> Amount -> Category -> Recurring Rule -> Title
 * Flow Amount + Category: Recurring Rule -> Title
 */
@Suppress("LongMethod")
@ExperimentalFoundationApi
@Composable
internal fun BoxWithConstraintsScope.UI(
    screen: EditPlannedScreen,
    state: EditPlannedScreenState,
    onEvent: (EditPlannedScreenEvent) -> Unit,
) {
    var titleTextFieldValue by remember(state.initialTitle) {
        mutableStateOf(
            TextFieldValue(
                state.initialTitle.orEmpty()
            )
        )
    }
    val titleFocus = remember { FocusRequester() }
    val open = remember { OpenModals() }
    // How high the amount panel covers the screen: the card list stays clear of it.
    var bottomSheetHeight by remember { mutableStateOf(0.dp) }

    // What scrolls here is what the sheet at the bottom shows through its glass.
    Column(
        modifier = Modifier
            .glassPage()
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(16.dp))

        Toolbar(
            type = state.transactionType,
            initialTransactionId = screen.plannedPaymentRuleId,
            onDeleteTrnModal = { open.delete = true },
            onChangeTransactionTypeModal = { open.changeType = true },
            showDuplicateButton = false,
            onDuplicate = {}
        )

        Spacer(Modifier.height(32.dp))

        Title(
            type = state.transactionType,
            titleFocus = titleFocus,

            titleTextFieldValue = titleTextFieldValue,
            setTitleTextFieldValue = {
                titleTextFieldValue = it
            },
            suggestions = persistentListOf(), // DO NOT display title suggestions for "Planned Payments"
            onTitleChanged = { onEvent(EditPlannedScreenEvent.OnTitleChanged(it)) },
        )

        Spacer(Modifier.height(32.dp))

        Category(
            category = state.category,
            onChooseCategory = { open.chooseCategory = true }
        )

        Spacer(Modifier.height(32.dp))

        RecurringRule(
            startDate = state.startDate,
            intervalN = state.intervalN,
            intervalType = state.intervalType,
            oneTime = state.oneTime,
            endDate = state.endDate,
            onShowRecurringRuleModal = { open.schedule = state.scheduleModalData() }
        )

        if (state.creditCards.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))

            CardChoice(
                cards = state.creditCards,
                selected = state.creditCard,
                onSelect = { onEvent(EditPlannedScreenEvent.OnCreditCardChanged(it)) },
                coveredBottom = { bottomSheetHeight },
            )
        }

        Spacer(Modifier.height(12.dp))

        AutomaticRow(
            automatic = state.automatic,
            onAutomaticChange = { onEvent(EditPlannedScreenEvent.OnAutomaticChanged(it)) },
        )

        Spacer(Modifier.height(12.dp))

        Description(
            description = state.description,
            onAddDescription = { open.description = true },
            onEditDescription = { open.description = true }
        )

        Spacer(Modifier.height(600.dp)) // scroll hack
    }

    val timeConverter = LocalTimeConverter.current
    LaunchedEffect(Unit) {
        if (screen.plannedPaymentRuleId == null) {
            // Create mode
            if (screen.mandatoryFilled()) {
                // Flow Convert (Amount, Account, Category). A new rule has no schedule yet; the
                // state may still hold the previous rule's, as start() hasn't run. One repeating
                // a saved transaction starts on its date.
                open.schedule = RecurringRuleModalData(
                    initialStartDate = screen.startDate?.let { with(timeConverter) { it.toLocalDateTime() } },
                    initialIntervalN = null,
                    initialIntervalType = null,
                )
            } else {
                // Flow Empty
                open.changeType = true
            }
        }
    }

    EditBottomSheet(
        onHeightChanged = { bottomSheetHeight = it },
        initialTransactionId = screen.plannedPaymentRuleId,
        type = state.transactionType,
        accounts = state.accounts,
        selectedAccount = state.account,
        toAccount = state.toAccount,
        amount = state.amount,
        currency = state.currency,

        actionButton = {
            ModalSet(
                modifier = Modifier.testTag("editPlannedScreen_set"),
                enabled = state.canSave,
            ) {
                onEvent(EditPlannedScreenEvent.OnSave)
            }
        },

        amountModalShown = open.amount,
        setAmountModalShown = { open.amount = it },

        onAmountChanged = {
            onEvent(EditPlannedScreenEvent.OnAmountChanged(it))
            when {
                shouldFocusCategory(state.category) -> {
                    open.chooseCategory = true
                }

                shouldFocusRecurring(
                    state.startDate,
                    state.intervalN,
                    state.intervalType,
                    state.oneTime
                ) -> {
                    open.schedule = state.scheduleModalData()
                }

                shouldFocusTitle(titleTextFieldValue) -> {
                    titleFocus.requestFocus()
                }
            }
        },
        onSelectedAccountChanged = { onEvent(EditPlannedScreenEvent.OnAccountChanged(it)) },
        onToAccountChanged = { onEvent(EditPlannedScreenEvent.OnToAccountChanged(it)) },
        onAddNewAccount = {
            open.newAccount = AccountModalData(account = null, baseCurrency = state.currency, balance = 0.0)
        }
    )

    // Modals
    ChooseCategoryModal(
        visible = open.chooseCategory,
        initialCategory = state.category,
        categories = state.categories,
        mostUsed = state.mostUsedCategories,
        showCategoryModal = { open.editCategory = CategoryModalData(it) },
        onCategoryChanged = {
            onEvent(EditPlannedScreenEvent.OnCategoryChanged(it))
            open.schedule = state.scheduleModalData()
        },
        dismiss = { open.chooseCategory = false }
    )

    CategoryModal(
        modal = open.editCategory,
        onCreateCategory = { onEvent(EditPlannedScreenEvent.OnCreateCategory(it)) },
        onEditCategory = {
            onEvent(EditPlannedScreenEvent.OnEditCategory(it))
        },
        dismiss = { open.editCategory = null }
    )

    AccountModal(
        modal = open.newAccount,
        onCreateAccount = { onEvent(EditPlannedScreenEvent.OnCreateAccount(it)) },
        onEditAccount = { _, _, _ -> },
        dismiss = { open.newAccount = null }
    )

    DescriptionModal(
        visible = open.description,
        description = state.description,
        onDescriptionChanged = { onEvent(EditPlannedScreenEvent.OnDescriptionChanged(it)) },
        dismiss = { open.description = false }
    )

    DeleteModal(
        visible = open.delete,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(R.string.planned_payment_confirm_deletion_description),
        dismiss = { open.delete = false }
    ) {
        open.delete = false
        onEvent(EditPlannedScreenEvent.OnDelete)
    }

    ChangeTransactionTypeModal(
        title = stringResource(R.string.set_payment_type),
        visible = open.changeType,
        includeTransferType = true,
        initialType = state.transactionType,
        dismiss = { open.changeType = false }
    ) {
        onEvent(EditPlannedScreenEvent.OnSetTransactionType(it))
        if (shouldFocusAmount(state.amount)) open.amount = true
    }

    RecurringRuleModal(
        modal = open.schedule,
        onRuleChanged = { schedule ->
            onEvent(EditPlannedScreenEvent.OnRuleChanged(schedule))

            when {
                shouldFocusCategory(state.category) -> {
                    open.chooseCategory = true
                }

                shouldFocusTitle(titleTextFieldValue) -> {
                    titleFocus.requestFocus()
                }
            }
        },
        dismiss = { open.schedule = null }
    )
}

// The schedule dialog, opened on the plan's schedule as it is.
private fun EditPlannedScreenState.scheduleModalData() = RecurringRuleModalData(
    initialStartDate = startDate,
    initialIntervalN = intervalN,
    initialIntervalType = intervalType,
    initialOneTime = oneTime,
    initialEndDate = endDate,
)

private fun shouldFocusCategory(category: Category?): Boolean = category == null

private fun shouldFocusTitle(titleTextFieldValue: TextFieldValue): Boolean = titleTextFieldValue.text.isBlank()

private fun shouldFocusRecurring(
    startDate: LocalDateTime?,
    intervalN: Int?,
    intervalType: IntervalType?,
    oneTime: Boolean,
): Boolean {
    return !hasRecurringRule(
        startDate = startDate,
        intervalN = intervalN,
        intervalType = intervalType,
        oneTime = oneTime
    )
}

private fun shouldFocusAmount(amount: Double) = amount == 0.0

@ExperimentalFoundationApi
@Preview
@Composable
private fun Preview() {
    NivyPreview {
        UI(
            screen = EditPlannedScreen(null, TransactionType.EXPENSE),
            EditPlannedScreenState(
                oneTime = false,
                endDate = null,
                startDate = null,
                intervalN = null,
                intervalType = null,
                initialTitle = "",
                currency = "BGN",
                description = null,
                category = null,
                account = previewAccount("phyre", color = Orange, currency = "BGN"),
                toAccount = null,
                creditCards = persistentListOf(),
                creditCard = null,
                amount = 0.0,
                transactionType = TransactionType.INCOME,
                categories = persistentListOf(),
                mostUsedCategories = persistentListOf(),
                accounts = persistentListOf(),
            )
        ) {}
    }
}

// The editor's open dialogs, kept as the transaction editor keeps its own.
private class OpenModals {
    var chooseCategory by mutableStateOf(false)
    var editCategory by mutableStateOf<CategoryModalData?>(null)
    var newAccount by mutableStateOf<AccountModalData?>(null)
    var description by mutableStateOf(false)
    var delete by mutableStateOf(false)
    var changeType by mutableStateOf(false)
    var schedule by mutableStateOf<RecurringRuleModalData?>(null)

    /** The amount panel, in the bottom sheet. */
    var amount by mutableStateOf(false)
}
