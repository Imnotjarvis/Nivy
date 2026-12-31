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
import androidx.compose.runtime.retain.retain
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
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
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
    onSave: (Loan, createTransaction: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accounts: List<Account> = emptyList(),
    onCreateAccount: (CreateAccountData) -> Unit = {},
    onPerformCalculations: () -> Unit = {},
    dismiss: () -> Unit,
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    val loan = shown?.loan
    val form = retain(shown?.id) { LoanForm(shown) }

    // Closing sets the page's date back to now: the dialog keeps the one picked.
    val pickedTime = dialogData(dateTime, visible = modal != null)
    val timeConverter = LocalTimeConverter.current
    // A saved loan has its own, the one picked for it, or none.
    val dateTime = if (loan == null) with(timeConverter) { pickedTime.toLocalDateTime() } else loan.dateTime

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

    // The page closes the dialog, once it's saved: refused or not written, it stays open as typed.
    val save = {
        val name = NotBlankTrimmedString.from(form.name.text).getOrNull()
        val amount = PositiveDouble.from(form.amount).getOrNull()
        if (name != null && amount != null) {
            onSave(
                Loan(
                    id = loan?.id ?: LoanId(UUID.randomUUID()),
                    name = name,
                    amount = amount,
                    type = form.type,
                    color = ColorInt(form.color.toArgb()),
                    icon = form.icon?.let(IconAsset::from)?.getOrNull(),
                    account = form.account?.id,
                    note = NotBlankTrimmedString.from(form.note.text).getOrNull(),
                    dateTime = dateTime,
                    // The page puts a new one last.
                    orderNum = loan?.orderNum ?: 0.0,
                ),
                form.createsTransaction,
            )
        }
    }

    NivyModal(
        modifier = modifier,
        visible = modal != null,
        dismiss = dismiss,
        scrollState = scrollState,
        primaryAction = {
            ModalAddSave(
                item = shown?.loan,
                enabled = form.name.text.isNotNullOrBlank() && form.amount > 0 && form.account != null
            ) {
                accountChangeModal = loan != null && form.currency != shown.baseCurrency
                if (!accountChangeModal) save()
            }
        }
    ) {
        LaunchedEffect(form) {
            if (form.startsAtAmount) {
                form.startsAtAmount = false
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
            currency = form.currency,
            amount = form.amount,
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
            color = form.color,
            icon = form.icon,

            autoFocusKeyboard = false,

            nameTextFieldValue = form.name,
            setNameTextFieldValue = { form.name = it },
            showChooseIconModal = {
                chooseIconModalVisible = true
            }
        )

        Spacer(Modifier.height(24.dp))

        LoanTypePicker(
            type = form.type,
            onTypeSelected = { form.type = it }
        )

        Spacer(Modifier.height(24.dp))

        SectionTitle(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(
                if (form.type == LoanType.BORROW) R.string.loan_paid_into else R.string.loan_paid_from
            ),
        )

        Spacer(Modifier.height(16.dp))

        AccountsRow(
            accounts = accounts,
            selectedAccount = form.account,
            onSelectedAccountChanged = {
                form.account = it
                if (it.asset.code == shown?.baseCurrency) form.accountBefore = it
            },
            onAddNewAccount = {
                accountModalData = AccountModalData(
                    account = null,
                    baseCurrency = form.currency,
                    balance = 0.0
                )
            },
            childrenTestTag = "amount_modal_account"
        )

        Spacer(Modifier.height(16.dp))

        NivyCheckboxWithText(
            modifier = Modifier.align(Alignment.Start),
            text = alsoAddText(form.account),
            checked = form.createsTransaction
        ) {
            form.createsTransaction = it
        }

        Spacer(Modifier.height(24.dp))

        DateTimeRows(
            dateTime = dateTime,
            onEditDate = onSetDate,
            onEditTime = onSetTime
        )

        Spacer(Modifier.height(16.dp))

        ColorRow(
            color = form.color,
            icon = form.icon,
            open = colorOpen,
            onOpen = { colorOpen = it },
            onCodeFocused = { codeFocused = it },
            onColorSelected = { form.color = it }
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
            typed = form.note.text,
        )

        ModalNameInput(
            modifier = Modifier.onFocusChanged { noteFocused = it.hasFocus },
            hint = stringResource(R.string.description_text_field_hint),
            autoFocusKeyboard = false,
            textFieldValue = form.note,
            setTextFieldValue = { form.note = it }
        )

        Spacer(modifier = Modifier.height(24.dp))
    }

    val amountModalId = remember(shown, form.amount) {
        UUID.randomUUID()
    }
    AmountModal(
        id = amountModalId,
        visible = amountModalVisible,
        title = stringResource(R.string.loan_amount),
        currency = form.currency,
        initialAmount = form.amount,
        dismiss = { amountModalVisible = false }
    ) {
        form.amount = it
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
        initialIcon = form.icon ?: "loan",
        dismiss = { chooseIconModalVisible = false }
    ) {
        form.icon = it
    }

    LoanAccountQuestion(
        change = form.account?.takeIf { accountChangeModal }?.let { account ->
            LoanAccountChange(
                account = account,
                amount = form.amount,
                currency = shown?.baseCurrency.orEmpty(),
                isAmountHidden = hiddenInForm(form.amount, saved = loan?.amount?.value, form.currency),
                isPayment = false,
                atRate = shown?.paymentCurrencies.orEmpty().any { it != form.currency },
            )
        },
        dismiss = {
            form.account = form.accountBefore
            accountChangeModal = false
        }
    ) {
        onPerformCalculations()
        save()
        accountChangeModal = false
    }
}

/** A loan's dialog as it's filled in, from what it opens with: to `retain`, as the page can be drawn anew. */
private class LoanForm(data: LoanModalData?) {
    var name by mutableStateOf(selectEndTextFieldValue(data?.loan?.name?.value))
    var type by mutableStateOf(data?.loan?.type ?: LoanType.BORROW)
    var amount by mutableDoubleStateOf(data?.loan?.amount?.value ?: 0.0)
    var color by mutableStateOf(data?.loan?.color?.let { Color(it.value) } ?: Palette.Nivy)
    var icon by mutableStateOf(data?.loan?.icon?.id)
    var note by mutableStateOf(selectEndTextFieldValue(data?.loan?.note?.value))
    var createsTransaction by mutableStateOf(data?.createLoanTransaction ?: false)
    var account by mutableStateOf(data?.selectedAccount)

    /** The account's, or with none, the one the dialog opened in. */
    val currency: String get() = account?.asset?.code ?: baseCurrency
    private val baseCurrency = data?.baseCurrency.orEmpty()

    /** The last picked in the loan's own currency: the one it's back on when the question about another is closed. */
    var accountBefore by mutableStateOf(data?.selectedAccount)

    /** Whether the number keys are still to open by themselves, as they do once. */
    var startsAtAmount by mutableStateOf(data?.autoOpenAmountModal ?: false)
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
