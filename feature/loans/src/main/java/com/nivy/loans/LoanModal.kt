package com.nivy.loans

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.asItemColor
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.loans.loandetails.alsoAddText
import com.nivy.loans.model.CreateLoanData
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.NivyColorPicker
import com.nivy.wallet.ui.theme.components.AccountsRow
import com.nivy.wallet.ui.theme.components.NivyCheckboxWithText
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.ui.theme.modal.ChooseIconModal
import com.nivy.wallet.ui.theme.modal.LoanAccountChange
import com.nivy.wallet.ui.theme.modal.LoanAccountQuestion
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalAmountSection
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ScrollToEndAsTyped
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.IconNameRow
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.utils.isNotNullOrBlank
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The loan dialog's data: the [loan] edited, or none for a new one, on [selectedAccount], if it has one, and in
 * [baseCurrency]. Its payments so far are in [paymentCurrencies].
 */
data class LoanModalData(
    val loan: Loan?,
    val baseCurrency: String,
    val selectedAccount: Account? = null,
    val paymentCurrencies: ImmutableSet<String> = persistentSetOf(),
    val autoOpenAmountModal: Boolean = false,
    val createLoanTransaction: Boolean = false,
    val id: UUID = UUID.randomUUID()
)

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
fun BoxWithConstraintsScope.LoanModal(
    modal: LoanModalData?,
    dateTime: Instant,
    onSetDate: () -> Unit,
    onSetTime: () -> Unit,
    onCreateLoan: (CreateLoanData) -> Unit,
    onEditLoan: (Loan, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accounts: List<Account> = emptyList(),
    onCreateAccount: (CreateAccountData) -> Unit = {},
    onPerformCalculations: () -> Unit = {},
    dismiss: () -> Unit,
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    val loan = shown?.loan
    val timeConverter = LocalTimeConverter.current

    var nameTextFieldValue by remember(shown?.id) {
        mutableStateOf(selectEndTextFieldValue(loan?.name?.value))
    }
    // Closing sets the page's date back to now: the dialog keeps the one picked.
    val pickedTime = dialogData(dateTime, visible = modal != null)
    // A new loan's: a saved one has its own, the one picked for it, or none.
    val dateTime = with(timeConverter) { pickedTime.toLocalDateTime() }
    var type by remember(shown?.id) {
        mutableStateOf(shown?.loan?.type ?: LoanType.BORROW)
    }
    var amount by remember(shown?.id) {
        mutableDoubleStateOf(shown?.loan?.amount?.value ?: 0.0)
    }
    var color by remember(shown?.id) {
        mutableStateOf(loan?.color?.let { Color(it.value) } ?: Palette.Nivy)
    }
    var icon by remember(shown?.id) {
        mutableStateOf(loan?.icon?.id)
    }
    var noteTextFieldValue by remember(shown?.id) {
        mutableStateOf(selectEndTextFieldValue(loan?.note?.value))
    }
    var currencyCode by remember(shown?.id) {
        mutableStateOf(shown?.baseCurrency ?: "")
    }

    var selectedAcc by remember(shown?.id) {
        mutableStateOf(shown?.selectedAccount)
    }
    // The last picked in the loan's own currency: the one it's back on when the question about another is closed.
    var accountBefore by remember(shown?.id) {
        mutableStateOf(shown?.selectedAccount)
    }

    var createLoanTrans by remember(shown?.id) {
        mutableStateOf(shown?.createLoanTransaction ?: false)
    }

    // The color picker opens under the color's row; closed at first.
    var colorOpen by remember(shown?.id) { mutableStateOf(false) }

    // The note, or the color's code, is what's typed in: both are at the dialog's end.
    var noteFocused by remember { mutableStateOf(false) }
    var codeFocused by remember { mutableStateOf(false) }
    val scrollState = remember(shown?.id) { ScrollState(0) }

    // What's open over the dialog goes with it: a save can end, and close it, under one.
    var accountChangeModal by remember(modal?.id) { mutableStateOf(false) }
    var amountModalVisible by remember(modal?.id) { mutableStateOf(false) }
    var chooseIconModalVisible by remember(modal?.id) {
        mutableStateOf(false)
    }

    var accountModalData: AccountModalData? by remember(modal?.id) { mutableStateOf(null) }

    NivyModal(
        modifier = modifier,
        visible = modal != null,
        dismiss = dismiss,
        scrollState = scrollState,
        primaryAction = {
            ModalAddSave(
                item = shown?.loan,
                enabled = nameTextFieldValue.text.isNotNullOrBlank() && amount > 0 && selectedAcc != null
            ) {
                accountChangeModal = loan != null && currencyCode != shown.baseCurrency

                if (!accountChangeModal) {
                    save(
                        loan = loan,
                        nameTextFieldValue = nameTextFieldValue,
                        dateTime = dateTime,
                        noteTextFieldValue = noteTextFieldValue,
                        type = type,
                        color = color,
                        icon = icon,
                        amount = amount,
                        selectedAccount = selectedAcc,
                        createLoanTransaction = createLoanTrans,

                        onCreateLoan = onCreateLoan,
                        onEditLoan = onEditLoan,
                    )
                }
            }
        }
    ) {
        LaunchedEffect(Unit) {
            if (shown?.autoOpenAmountModal == true) {
                amountModalVisible = true
            }
        }

        Spacer(Modifier.height(32.dp))

        ModalTitle(
            text = if (shown?.loan != null) stringResource(R.string.edit_loan) else stringResource(R.string.new_loan),
        )

        Spacer(Modifier.height(24.dp))

        // The amount first, as a new loan starts at it.
        ModalAmountSection(
            label = stringResource(R.string.loan_amount),
            currency = currencyCode,
            amount = amount,
            saved = loan?.amount?.value,
            amountPaddingTop = 0.dp,
            amountPaddingBottom = 0.dp,
            divider = false,
        ) {
            amountModalVisible = true
        }

        Spacer(Modifier.height(24.dp))

        IconNameRow(
            hint = stringResource(R.string.loan_name),
            defaultIcon = R.drawable.ic_custom_loan_m,
            color = color,
            icon = icon,

            autoFocusKeyboard = false,

            nameTextFieldValue = nameTextFieldValue,
            setNameTextFieldValue = { nameTextFieldValue = it },
            showChooseIconModal = {
                chooseIconModalVisible = true
            }
        )

        Spacer(Modifier.height(24.dp))

        LoanTypePicker(
            type = type,
            onTypeSelected = { type = it }
        )

        Spacer(Modifier.height(24.dp))

        SectionTitle(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(if (type == LoanType.BORROW) R.string.loan_paid_into else R.string.loan_paid_from),
        )

        Spacer(Modifier.height(16.dp))

        AccountsRow(
            accounts = accounts,
            selectedAccount = selectedAcc,
            onSelectedAccountChanged = {
                selectedAcc = it
                currencyCode = it.asset.code
                if (currencyCode == shown?.baseCurrency) accountBefore = it
            },
            onAddNewAccount = {
                accountModalData = AccountModalData(
                    account = null,
                    baseCurrency = selectedAcc?.asset?.code ?: currencyCode,
                    balance = 0.0
                )
            },
            childrenTestTag = "amount_modal_account"
        )

        Spacer(Modifier.height(16.dp))

        NivyCheckboxWithText(
            modifier = Modifier.align(Alignment.Start),
            text = alsoAddText(selectedAcc),
            checked = createLoanTrans
        ) {
            createLoanTrans = it
        }

        Spacer(Modifier.height(24.dp))

        DateTimeRows(
            dateTime = if (loan != null) loan.dateTime else dateTime,
            onEditDate = onSetDate,
            onEditTime = onSetTime
        )

        Spacer(Modifier.height(16.dp))

        ColorRow(
            color = color,
            icon = icon,
            open = colorOpen,
            onOpen = { colorOpen = it },
            onCodeFocused = { codeFocused = it },
            onColorSelected = { color = it }
        )

        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.note),
        )

        Spacer(modifier = Modifier.height(16.dp))

        ScrollToEndAsTyped(
            scrollState = scrollState,
            typing = noteFocused || colorOpen && codeFocused,
            typed = noteTextFieldValue.text,
        )

        ModalNameInput(
            modifier = Modifier.onFocusChanged { noteFocused = it.hasFocus },
            hint = stringResource(R.string.description_text_field_hint),
            autoFocusKeyboard = false,
            textFieldValue = noteTextFieldValue,
            setTextFieldValue = {
                noteTextFieldValue = it
            }
        )

        Spacer(modifier = Modifier.height(24.dp))
    }

    val amountModalId = remember(shown, amount) {
        UUID.randomUUID()
    }
    AmountModal(
        id = amountModalId,
        visible = amountModalVisible,
        title = stringResource(R.string.loan_amount),
        currency = currencyCode,
        initialAmount = amount,
        dismiss = { amountModalVisible = false }
    ) { newAmount ->
        amount = newAmount
    }

    AccountModal(
        modal = accountModalData,
        onCreateAccount = onCreateAccount,
        onEditAccount = { _, _, _ -> },
        dismiss = {
            accountModalData = null
        }
    )

    ChooseIconModal(
        visible = chooseIconModalVisible,
        initialIcon = icon ?: "loan",
        dismiss = { chooseIconModalVisible = false }
    ) {
        icon = it
    }

    LoanAccountQuestion(
        change = selectedAcc?.takeIf { accountChangeModal }?.let { account ->
            LoanAccountChange(
                account = account,
                amount = amount,
                currency = shown?.baseCurrency.orEmpty(),
                isAmountHidden = hiddenInForm(amount, saved = loan?.amount?.value, currencyCode),
                isPayment = false,
                atRate = shown?.paymentCurrencies.orEmpty().any { it != currencyCode },
            )
        },
        dismiss = {
            selectedAcc = accountBefore
            currencyCode = shown?.baseCurrency.orEmpty()
            accountChangeModal = false
        }
    ) {
        onPerformCalculations()
        save(
            loan = loan,
            nameTextFieldValue = nameTextFieldValue,
            dateTime = dateTime,
            noteTextFieldValue = noteTextFieldValue,
            type = type,
            color = color,
            icon = icon,
            amount = amount,
            selectedAccount = selectedAcc,
            createLoanTransaction = createLoanTrans,

            onCreateLoan = onCreateLoan,
            onEditLoan = onEditLoan,
        )
        accountChangeModal = false
    }
}

@Suppress("ParameterNaming")
@Composable
private fun ColumnScope.LoanTypePicker(
    type: LoanType,
    onTypeSelected: (LoanType) -> Unit
) {
    SectionTitle(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(R.string.loan_type),
    )

    Spacer(Modifier.height(16.dp))

    SegmentedTrack(
        labels = listOf(stringResource(R.string.borrow_money), stringResource(R.string.lend_money)),
        selected = if (type == LoanType.BORROW) 0 else 1,
        modifier = Modifier.padding(horizontal = 24.dp),
    ) {
        onTypeSelected(if (it == 0) LoanType.BORROW else LoanType.LEND)
    }
}

/**
 * The loan's color as one row: "Color" at the start and the color, as the loan shows it, at the end.
 * A tap anywhere on the row opens the color picker in place under it, and another closes it.
 */
@Suppress("ParameterNaming")
@Composable
private fun ColumnScope.ColorRow(
    color: Color,
    icon: String?,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onCodeFocused: (Boolean) -> Unit,
    onColorSelected: (Color) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { onOpen(!open) }
            .padding(horizontal = 24.dp)
            .testTag("loan_color_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionTitle(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.loan_color),
        )

        Spacer(Modifier.width(16.dp))

        // In minimal colors, the grey the loan shows as.
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(PillShape)
                .background(color.asItemColor())
        )
    }

    AnimatedVisibility(visible = open, enter = openInPlace(), exit = closeInPlace()) {
        Column(Modifier.onFocusChanged { onCodeFocused(it.hasFocus) }) {
            Spacer(Modifier.height(16.dp))

            NivyColorPicker(
                selectedColor = color,
                icon = icon,
                defaultIcon = R.drawable.ic_custom_loan_m,
                titled = false,
                onColorSelected = onColorSelected
            )
        }
    }
}

// The page closes the dialog, once it's saved: refused or not written, it stays open as typed.
private fun save(
    loan: Loan?,
    nameTextFieldValue: TextFieldValue,
    dateTime: LocalDateTime,
    noteTextFieldValue: TextFieldValue,
    type: LoanType,
    color: Color,
    icon: String?,
    amount: Double,
    selectedAccount: Account? = null,
    createLoanTransaction: Boolean = false,

    onCreateLoan: (CreateLoanData) -> Unit,
    onEditLoan: (Loan, Boolean) -> Unit,
) {
    if (loan != null) {
        val name = NotBlankTrimmedString.from(nameTextFieldValue.text).getOrNull()
        val positiveAmount = PositiveDouble.from(amount).getOrNull()
        if (name != null && positiveAmount != null) {
            onEditLoan(
                loan.copy(
                    name = name,
                    note = NotBlankTrimmedString.from(noteTextFieldValue.text).getOrNull(),
                    type = type,
                    amount = positiveAmount,
                    color = ColorInt(color.toArgb()),
                    icon = icon?.let(IconAsset::from)?.getOrNull(),
                    account = selectedAccount?.id
                ),
                createLoanTransaction
            )
        }
    } else {
        onCreateLoan(
            CreateLoanData(
                name = nameTextFieldValue.text.trim(),
                type = type,
                amount = amount,
                color = color,
                icon = icon,
                account = selectedAccount,
                createLoanTransaction = createLoanTransaction,
                dateTime = dateTime,
                note = NotBlankTrimmedString.from(noteTextFieldValue.text).getOrNull()?.value
            )
        )
    }
}
