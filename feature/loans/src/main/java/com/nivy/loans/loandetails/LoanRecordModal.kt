package com.nivy.loans.loandetails

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.loans.DateTimeRows
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.theme.components.AccountsRow
import com.nivy.wallet.ui.theme.components.NivyCheckboxWithText
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.ui.theme.modal.LoanAccountChange
import com.nivy.wallet.ui.theme.modal.LoanAccountQuestion
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalAmountSection
import com.nivy.wallet.ui.theme.modal.ModalDelete
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ScrollToEndAsTyped
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import java.time.Instant
import java.util.UUID

/**
 * The payment dialog's data: the [loanRecord] edited, or none for a new one, on a loan of
 * [loanType], whose payments it names by it.
 */
data class LoanRecordModalData(
    val loanRecord: LoanRecord?,
    val loanType: LoanType,
    val baseCurrency: String,
    val loanAccountCurrencyCode: String? = null,
    val selectedAccount: Account? = null,
    val createLoanRecordTransaction: Boolean = false,
    val isLoanInterest: Boolean = false,
    val id: UUID = UUID.randomUUID(),
)

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
fun BoxWithConstraintsScope.LoanRecordModal(
    modal: LoanRecordModalData?,
    dateTime: Instant,
    onSetDate: () -> Unit,
    onSetTime: () -> Unit,
    onSave: (LoanRecord, createTransaction: Boolean, recalculate: Boolean) -> Unit,
    onDelete: (LoanRecord) -> Unit,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    accounts: List<Account> = emptyList(),
    onCreateAccount: (CreateAccountData) -> Unit = {},
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    val initialRecord = shown?.loanRecord
    val form = retain(shown?.id) { PaymentForm(shown) }

    // Closing sets the page's date back to now: the dialog keeps the one picked.
    val pickedTime = dialogData(dateTime, visible = modal != null)
    val dateTime = shown?.loanRecord?.dateTime ?: pickedTime
    // What's open over the dialog goes with it: a save can end, and close it, under one.
    var amountModalVisible by remember(modal?.id) { mutableStateOf(false) }
    var accountModalData: AccountModalData? by remember(modal?.id) { mutableStateOf(null) }
    var accountChangeConformationModal by remember(modal?.id) { mutableStateOf(false) }
    var noteFocused by remember { mutableStateOf(false) }
    val scrollState = remember(shown?.id) { ScrollState(0) }

    // The page closes the dialog, once it's saved: refused or not written, it stays open as typed.
    val save = {
        val amount = PositiveDouble.from(form.amount).getOrNull()
        if (amount != null) {
            onSave(
                LoanRecord(
                    id = initialRecord?.id ?: LoanRecordId(UUID.randomUUID()),
                    // The page gives a new one its loan, and works out what it counts for there.
                    loan = initialRecord?.loan ?: LoanId(UUID(0, 0)),
                    amount = amount,
                    note = NotBlankTrimmedString.from(form.note.text).getOrNull(),
                    dateTime = dateTime,
                    interest = form.interest,
                    account = form.account?.id,
                    convertedAmount = initialRecord?.convertedAmount,
                    type = form.type,
                ),
                form.createsTransaction,
                form.recalculates,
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
                item = initialRecord,
                enabled = form.amount > 0 && form.account != null
            ) {
                accountChangeConformationModal = initialRecord != null && form.currency != shown.baseCurrency
                if (!accountChangeConformationModal) save()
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

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModalTitle(
                text = stringResource(
                    if (initialRecord != null) R.string.loan_edit_payment else R.string.loan_new_payment
                )
            )

            if (initialRecord != null) {
                Spacer(Modifier.weight(1f))

                ModalDelete {
                    onDelete(initialRecord)
                    dismiss()
                }

                Spacer(Modifier.width(24.dp))
            }
        }

        Spacer(Modifier.height(24.dp))

        val loanType = shown?.loanType ?: LoanType.BORROW

        // The amount first, as a new payment starts at it.
        ModalAmountSection(
            label = stringResource(R.string.loan_amount),
            currency = form.currency,
            amount = form.amount,
            saved = initialRecord?.amount?.value,
            amountPaddingTop = 0.dp,
            amountPaddingBottom = 0.dp,
            divider = false,
            kind = paymentKind(loanType, form.type),
        ) {
            amountModalVisible = true
        }

        Spacer(Modifier.height(24.dp))

        PaymentTypeTrack(
            loanType = loanType,
            recordType = form.type,
        ) {
            if (it == LoanRecordType.INCREASE) form.interest = false
            form.type = it
        }

        // Only what's paid back can be interest.
        AnimatedVisibility(visible = form.type == LoanRecordType.DECREASE) {
            Column {
                Spacer(Modifier.height(8.dp))

                NivyCheckboxWithText(
                    text = stringResource(R.string.loan_this_is_interest),
                    checked = form.interest
                ) {
                    form.interest = it
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        SectionTitle(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(
                if (moneyLeaves(loanType, form.type)) R.string.loan_paid_from else R.string.loan_paid_into
            ),
        )

        Spacer(Modifier.height(16.dp))

        AccountsRow(
            accounts = accounts,
            selectedAccount = form.account,
            onSelectedAccountChanged = {
                if (form.currency == shown?.baseCurrency) {
                    form.before = BeforeAnotherCurrency(form.account, form.asksToRecalculate, form.recalculates)
                }

                form.asksToRecalculate = initialRecord?.convertedAmount != null && form.account != null &&
                    it.asset.code == shown.baseCurrency
                // Unchecks the Recalculate Option if Recalculate Checkbox is not visible
                form.recalculates = !form.asksToRecalculate

                form.account = it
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

        if (form.asksToRecalculate) {
            NivyCheckboxWithText(
                modifier = Modifier.align(Alignment.Start),
                text = stringResource(R.string.recalculate_amount_with_today_exchange_rates),
                checked = form.recalculates
            ) {
                form.recalculates = it
            }
        }

        Spacer(Modifier.height(24.dp))

        val timeConverter = LocalTimeConverter.current
        DateTimeRows(
            dateTime = with(timeConverter) { dateTime.toLocalDateTime() },
            onEditDate = onSetDate,
            onEditTime = onSetTime,
        )

        Spacer(Modifier.height(24.dp))

        ScrollToEndAsTyped(scrollState, typing = noteFocused, typed = form.note.text)

        ModalNameInput(
            modifier = Modifier.onFocusChanged { noteFocused = it.hasFocus },
            hint = stringResource(R.string.note),
            autoFocusKeyboard = false,
            textFieldValue = form.note,
            setTextFieldValue = { form.note = it }
        )

        Spacer(Modifier.height(24.dp))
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

    LoanAccountQuestion(
        change = form.account?.takeIf { accountChangeConformationModal }?.let { account ->
            val kind = paymentKind(shown?.loanType ?: LoanType.BORROW, form.type)
            LoanAccountChange(
                account = account,
                amount = form.amount,
                currency = shown?.baseCurrency.orEmpty(),
                isAmountHidden = hiddenInForm(form.amount, saved = initialRecord?.amount?.value, form.currency, kind),
                isPayment = true,
                atRate = form.currency != shown?.loanAccountCurrencyCode,
            )
        },
        dismiss = {
            form.before?.let {
                form.account = it.account
                form.asksToRecalculate = it.asksToRecalculate
                form.recalculates = it.recalculates
            }
            accountChangeConformationModal = false
        }
    ) {
        save()
        accountChangeConformationModal = false
    }
}

/** A payment's dialog as it's filled in, from what it opens with: to `retain`, as the page can be drawn anew. */
private class PaymentForm(data: LoanRecordModalData?) {
    var amount by mutableDoubleStateOf(data?.loanRecord?.amount?.value ?: 0.0)
    var type by mutableStateOf(data?.loanRecord?.type ?: LoanRecordType.DECREASE)
    var interest by mutableStateOf(data?.isLoanInterest ?: false)
    var note by mutableStateOf(selectEndTextFieldValue(data?.loanRecord?.note?.value))
    var createsTransaction by mutableStateOf(data?.createLoanRecordTransaction ?: false)
    var account by mutableStateOf(data?.selectedAccount)

    /** The account's, or with none, the one the dialog opened in. */
    val currency: String get() = account?.asset?.code ?: baseCurrency
    private val baseCurrency = data?.baseCurrency.orEmpty()

    /** Whether the checkbox to count it at today's rate is there, and whether it's ticked. */
    var asksToRecalculate by mutableStateOf(
        data?.loanAccountCurrencyCode != null && data.loanAccountCurrencyCode != data.baseCurrency
    )
    var recalculates by mutableStateOf(false)
    var before by mutableStateOf<BeforeAnotherCurrency?>(null)

    /** Whether the number keys are still to open by themselves, as they do once for a new payment. */
    var startsAtAmount by mutableStateOf(data?.loanRecord == null)
}

/**
 * What an account in another currency changes in a payment's dialog as it's picked, as it was then: it's put back
 * when the question about it is closed.
 */
private data class BeforeAnotherCurrency(
    val account: Account?,
    val asksToRecalculate: Boolean,
    val recalculates: Boolean,
)

/**
 * What a payment does, as a switch of two: on a loan borrowed "Paid back" or "Borrowed more", on one
 * lent "Got back" or "Lent more".
 */
@Composable
@Suppress("ParameterNaming")
private fun PaymentTypeTrack(
    loanType: LoanType,
    recordType: LoanRecordType,
    modifier: Modifier = Modifier,
    onTypeChanged: (LoanRecordType) -> Unit
) {
    val types = listOf(LoanRecordType.DECREASE, LoanRecordType.INCREASE)
    SegmentedTrack(
        labels = types.map { stringResource(recordTitle(loanType, it, interest = false)) },
        selected = types.indexOf(recordType),
        modifier = modifier.padding(horizontal = 24.dp),
    ) {
        onTypeChanged(types[it])
    }
}

/**
 * The checkbox's words for also adding a loan's or a payment's money to the [account]'s
 * transactions: "Also add it to Bank's transactions", or, before one is picked, to the account's.
 */
@Composable
@ReadOnlyComposable
internal fun alsoAddText(account: Account?): String =
    account?.let { stringResource(R.string.loan_also_add_to_account, it.name.value) }
        ?: stringResource(R.string.loan_also_add_to_the_account)
