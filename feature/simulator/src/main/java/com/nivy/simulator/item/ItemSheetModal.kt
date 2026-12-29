package com.nivy.simulator.item

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.SwapInPlace
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.utils.thenIf
import com.nivy.simulator.MonthsPerYear
import com.nivy.simulator.SimulatorEvent
import com.nivy.simulator.ratePercent
import com.nivy.ui.R
import com.nivy.wallet.ui.component.NameAndValue
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.component.pressureName
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalDelete
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.utils.amountAndCode
import java.util.UUID
import kotlin.math.abs

/** The sheet's fields that open a dialog of their own. */
internal enum class Field {
    Amount,
    Month,
    Every,
    Until,
    Price,
    DownPayment,
    Payments,
    Rate,
    Payment,
    StartCosts,
    PaymentCost,
    FinalPayment,
}

/**
 * The sheet that adds an item to the simulation, or changes one: its kind and whether it's money
 * in or out, its name, its kind's fields, each opening a dialog, and what it would do. Amounts are
 * in the simulation's [currency]; what a month would look like with it, in the [baseCurrency].
 */
@Composable
internal fun BoxWithConstraintsScope.ItemSheetModal(
    sheet: ItemSheet?,
    currency: String,
    baseCurrency: String,
    onEvent: (SimulatorEvent) -> Unit,
) {
    val shown = dialogData(sheet)
    val draft = shown?.draft
    // A new sheet, and its fields, each time it opens.
    val sheetId = remember(sheet != null, sheet?.draft?.id) { UUID.randomUUID() }
    var field by remember(sheetId) { mutableStateOf<Field?>(null) }
    var fieldId by remember { mutableStateOf(UUID.randomUUID()) }
    val open = { opened: Field ->
        fieldId = UUID.randomUUID()
        field = opened
    }
    val change = { changed: ItemDraft -> onEvent(SimulatorEvent.ChangeDraft(changed)) }
    val ready = draft?.name() != null && draft.kind() != null

    NivyModal(
        visible = sheet != null,
        dismiss = { onEvent(SimulatorEvent.Dismiss) },
        primaryAction = {
            if (draft?.id == null) {
                ModalAdd(enabled = ready) { onEvent(SimulatorEvent.SaveItem) }
            } else {
                ModalSave(enabled = ready) { onEvent(SimulatorEvent.SaveItem) }
            }
        },
        secondaryActions = if (draft?.id != null) {
            {
                Spacer(Modifier.width(12.dp))
                ModalDelete { onEvent(SimulatorEvent.DeleteItem) }
            }
        } else {
            null
        },
    ) {
        if (shown != null) SheetContent(shown, sheetId, currency, baseCurrency, change, open)
    }

    if (draft != null) {
        FieldDialogs(draft, dialogData(field), visible = field != null, fieldId, shown.first, currency, change) {
            field = null
        }
    }
}

@Composable
private fun ColumnScope.SheetContent(
    sheet: ItemSheet,
    key: UUID,
    currency: String,
    baseCurrency: String,
    change: (ItemDraft) -> Unit,
    open: (Field) -> Unit,
) {
    val draft = sheet.draft
    Spacer(Modifier.height(32.dp))
    ModalTitle(stringResource(if (draft.id == null) R.string.simulator_add else R.string.simulator_edit_title))
    Spacer(Modifier.height(24.dp))
    SegmentedTrack(
        labels = listOf(R.string.simulator_once, R.string.simulator_repeating, R.string.simulator_financing)
            .map { stringResource(it) },
        selected = draft.type.ordinal,
        modifier = Modifier.padding(horizontal = 24.dp),
    ) { change(draft.copy(type = ItemType.entries[it])) }
    AnimatedVisibility(visible = draft.type != ItemType.Financing, enter = openInPlace(), exit = closeInPlace()) {
        SegmentedTrack(
            labels = listOf(R.string.simulator_money_out, R.string.simulator_money_in).map { stringResource(it) },
            selected = if (draft.income) 1 else 0,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp),
        ) { change(draft.copy(income = it == 1)) }
    }
    Spacer(Modifier.height(24.dp))
    NameField(draft.title, key) { change(draft.copy(title = it)) }
    Spacer(Modifier.height(16.dp))
    SwapInPlace(sheet, contentKey = { it.draft.type }) { KindFields(it, currency, baseCurrency, change, open) }
    Spacer(Modifier.height(24.dp))
}

// What the item's kind asks for, then what the item would do.
@Composable
private fun ColumnScope.KindFields(
    sheet: ItemSheet,
    currency: String,
    baseCurrency: String,
    change: (ItemDraft) -> Unit,
    open: (Field) -> Unit,
) {
    val draft = sheet.draft
    val amounts = SheetAmounts(draft, sheet.saved, currency)
    when (draft.type) {
        ItemType.Once -> Fields {
            FieldRow(stringResource(R.string.simulator_amount), amounts.of(Field.Amount), first = true) {
                open(Field.Amount)
            }
            FieldRow(stringResource(R.string.simulator_when), monthYear(draft.month)) { open(Field.Month) }
        }
        ItemType.Repeating -> Fields {
            FieldRow(stringResource(R.string.simulator_amount), amounts.of(Field.Amount), first = true) {
                open(Field.Amount)
            }
            FieldRow(stringResource(R.string.simulator_every), everyOption(draft.every)) { open(Field.Every) }
            FieldRow(stringResource(R.string.simulator_from), monthYear(draft.month)) { open(Field.Month) }
            FieldRow(
                stringResource(R.string.simulator_until),
                draft.until?.let { monthYear(it) } ?: stringResource(R.string.simulator_never),
            ) { open(Field.Until) }
        }
        ItemType.Financing -> FinancingFields(draft, amounts, change, open)
    }
    // Once there's enough to work it out from.
    var last by remember { mutableStateOf(sheet.preview) }
    if (sheet.preview != null) last = sheet.preview
    AnimatedVisibility(visible = sheet.preview != null, enter = openInPlace(), exit = closeInPlace()) {
        last?.let { preview ->
            Column {
                Spacer(Modifier.height(16.dp))
                Result(draft, preview, amounts, currency, baseCurrency)
            }
        }
    }
}

@Composable
private fun FinancingFields(
    draft: ItemDraft,
    amounts: SheetAmounts,
    change: (ItemDraft) -> Unit,
    open: (Field) -> Unit,
) {
    Fields {
        FieldRow(stringResource(R.string.simulator_price), amounts.of(Field.Price), first = true) {
            open(Field.Price)
        }
        FieldRow(stringResource(R.string.simulator_when), monthYear(draft.month)) { open(Field.Month) }
        FieldRow(stringResource(R.string.simulator_down_payment), amounts.of(Field.DownPayment)) {
            open(Field.DownPayment)
        }
        FieldRow(
            label = stringResource(R.string.simulator_borrowed),
            value = amounts.worked(draft.borrowed.coerceAtLeast(0.0), BorrowedFrom),
            worked = true,
        )
    }
    Spacer(Modifier.height(12.dp))
    Fields {
        FieldRow(
            label = stringResource(R.string.simulator_monthly_payments),
            value = draft.payments.toString(),
            note = stringResource(R.string.simulator_note_from, monthYear(draft.month.plusMonths(1))),
            first = true,
        ) { open(Field.Payments) }
        val payment = draft.payment
        if (payment == null) {
            FieldRow(
                label = stringResource(R.string.simulator_interest_rate),
                value = stringResource(R.string.simulator_tan, ratePercent(draft.rate)),
                note = stringResource(R.string.simulator_interest_rate_note),
            ) { open(Field.Rate) }
        } else {
            FieldRow(
                label = stringResource(R.string.simulator_monthly_payment),
                value = amounts.of(Field.Payment),
                note = stringResource(R.string.simulator_monthly_payment_note),
            ) { open(Field.Payment) }
            FieldRow(
                label = stringResource(R.string.simulator_interest_rate),
                value = draft.rateOf(payment).fold(
                    ifLeft = { stringResource(it.words) },
                    ifRight = { stringResource(R.string.simulator_tan, ratePercent(it)) },
                ),
                worked = true,
            )
        }
        // A link, underlined so it reads as one in every theme, minimal colors too, and 48 dp tall
        // to tap.
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) {
                    change(if (payment == null) amounts.typingPayment() else draft.typingRate())
                }
                .padding(horizontal = 8.dp)
                .testTag("simulator_rate_or_payment"),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(
                    if (payment == null) R.string.simulator_type_payment else R.string.simulator_type_rate
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                ),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Fields {
        FieldRow(
            label = stringResource(R.string.simulator_costs_at_start),
            value = amounts.of(Field.StartCosts),
            note = stringResource(R.string.simulator_costs_at_start_note),
            first = true,
        ) { open(Field.StartCosts) }
        FieldRow(stringResource(R.string.simulator_cost_each_payment), amounts.of(Field.PaymentCost)) {
            open(Field.PaymentCost)
        }
        FieldRow(
            label = stringResource(R.string.simulator_final_payment),
            value = if (draft.finalPayment > 0) {
                amounts.of(Field.FinalPayment)
            } else {
                stringResource(R.string.simulator_none_value)
            },
            note = if (draft.finalPayment > 0) {
                stringResource(R.string.simulator_note_in, monthYear(draft.month.plusMonths(draft.payments + 1L)))
            } else {
                stringResource(R.string.simulator_final_payment_note_none)
            },
        ) { open(Field.FinalPayment) }
    }
}

@get:StringRes
private val NoRate.words: Int
    get() = when (this) {
        NoRate.NoPrice -> R.string.simulator_no_price
        NoRate.NothingToBorrow -> R.string.simulator_nothing_to_borrow
        NoRate.NoPayment -> R.string.simulator_no_payment
        NoRate.PaymentTooLow -> R.string.simulator_payment_too_low
        NoRate.PaymentTooHigh -> R.string.simulator_payment_too_high
    }

// What the item would do: a one-off's month, a repeating amount's month by month and its busiest
// month, a financing's payment, its final payment if any, and what it costs. While amounts are hidden,
// what comes from the item's own [amounts] shows as they do, what the month leaves never does, nor the
// share of its income going out beside an amount that shows.
@Composable
private fun Result(
    draft: ItemDraft,
    preview: ItemPreview,
    amounts: SheetAmounts,
    currency: String,
    baseCurrency: String,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        val financing = preview.financing
        val month = preview.month
        when {
            financing != null -> {
                Headline(
                    stringResource(
                        R.string.simulator_a_month,
                        amounts.workedNumber(financing.monthly, amounts.monthlyFrom),
                        currency,
                    )
                )
                if (financing.finalPayment > 0) {
                    // The final payment a row of its own, its amount at the end in the text's color.
                    Line(pluralStringResource(R.plurals.month_payments, financing.payments, financing.payments))
                    ResultRow(
                        stringResource(R.string.simulator_final_payment),
                        stringResource(
                            R.string.simulator_note_in,
                            monthYear(draft.month.plusMonths(financing.payments + 1L)),
                        ),
                        amounts.of(Field.FinalPayment),
                    )
                } else {
                    Line(
                        stringResource(
                            R.string.simulator_payments_from_to,
                            financing.payments,
                            monthYear(draft.month.plusMonths(1)),
                            monthYear(draft.month.plusMonths(financing.payments.toLong())),
                        )
                    )
                }
                ResultRow(
                    stringResource(R.string.simulator_effective_rate),
                    stringResource(R.string.simulator_taeg_note),
                    financing.effectiveRate?.let { ratePercent(it) } ?: "-",
                )
                ResultRow(
                    stringResource(R.string.simulator_interest),
                    null,
                    amounts.worked(financing.interest, InterestFrom),
                )
                ResultRow(stringResource(R.string.simulator_costs), null, amounts.worked(financing.costs, CostsFrom))
                ResultRow(
                    stringResource(R.string.simulator_in_all),
                    stringResource(
                        R.string.simulator_for_borrowed,
                        amounts.workedNumber(financing.borrowed, BorrowedFrom),
                        currency,
                    ),
                    amounts.worked(financing.total, TotalFrom),
                )
            }
            draft.type == ItemType.Once && month != null -> {
                Headline(
                    stringResource(R.string.simulator_level_in, pressureName(month.pressure), monthYear(month.month))
                )
                preview.shareBefore?.let {
                    Line(
                        stringResource(
                            R.string.simulator_share_that_month,
                            amounts.share(month.share),
                            amounts.share(it),
                        )
                    )
                }
                val left = month.change
                ResultRow(
                    stringResource(if (left >= 0) R.string.simulator_left else R.string.simulator_from_your_savings),
                    stringResource(
                        if (left >= 0) R.string.simulator_that_month else R.string.simulator_that_month_only
                    ),
                    amountAndCode(abs(left), baseCurrency),
                )
            }
            draft.type == ItemType.Once -> Headline(
                stringResource(
                    R.string.simulator_amount_in,
                    amounts.number(Field.Amount),
                    currency,
                    monthYear(draft.month),
                )
            )
            else -> {
                Headline(
                    stringResource(
                        R.string.simulator_a_month,
                        amounts.workedNumber(draft.amount / draft.every, setOf(Field.Amount)),
                        currency,
                    )
                )
                val until = draft.until
                Line(
                    when {
                        draft.every == 1 && until != null ->
                            stringResource(R.string.simulator_month_to, monthYear(draft.month), monthYear(until))
                        draft.every == 1 -> stringResource(R.string.simulator_note_from, monthYear(draft.month))
                        draft.every == MonthsPerYear ->
                            stringResource(R.string.simulator_average_yearly, monthName(draft.month))
                        else -> stringResource(R.string.simulator_average_months, draft.every)
                    }
                )
                if (month != null && !draft.income) {
                    ResultRow(
                        stringResource(R.string.simulator_busiest_month),
                        monthYear(month.month),
                        stringResource(R.string.simulator_of_income, amounts.share(month.share)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Headline(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

@Composable
private fun Line(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(text = text, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
}

@Composable
private fun ResultRow(title: String, note: String?, value: String) {
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            if (note != null) Text(text = note, style = MaterialTheme.typography.labelSmall.copy(color = Gray))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
}

// The item's name, typed in place; [key] starts it afresh each time the sheet opens.
@Composable
private fun NameField(title: String, key: UUID, onChange: (String) -> Unit) {
    var value by remember(key) { mutableStateOf(TextFieldValue(title, TextRange(title.length))) }
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(R.string.simulator_name),
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
    ModalNameInput(
        hint = stringResource(R.string.simulator_item_name_hint),
        autoFocusKeyboard = false,
        textFieldValue = value,
        setTextFieldValue = {
            value = it
            onChange(it.text)
        },
    )
}

@Composable
private fun Fields(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.large)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        content = content,
    )
}

// A field: its label, its value at the end, which a tap changes, or under it where the label has no room beside
// it, and a note under both; one [worked] out is grey.
@Composable
private fun FieldRow(
    label: String,
    value: String,
    note: String? = null,
    worked: Boolean = false,
    first: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    if (!first) Spacer(Modifier.height(4.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .thenIf(onClick != null) { clickable { onClick?.invoke() } }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        NameAndValue(
            name = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                )
            },
            value = {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (worked) Gray else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
            },
            wholeValue = true,
        )
        if (note != null) Text(text = note, style = MaterialTheme.typography.labelSmall.copy(color = Gray))
    }
}
