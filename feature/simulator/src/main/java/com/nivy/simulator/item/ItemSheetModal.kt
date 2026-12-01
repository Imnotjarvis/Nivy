package com.nivy.simulator.item

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.utils.thenIf
import com.nivy.simulator.SimulatorEvent
import com.nivy.simulator.amount
import com.nivy.simulator.monthName
import com.nivy.simulator.monthYear
import com.nivy.simulator.pressureName
import com.nivy.simulator.ratePercent
import com.nivy.simulator.sharePercent
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.SegmentedButton
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalDelete
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalSet
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import java.time.YearMonth
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/** The sheet's fields that open a dialog of their own. */
private enum class Field {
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
        id = sheetId,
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
    Track(
        labels = listOf(R.string.simulator_once, R.string.simulator_repeating, R.string.simulator_financing),
        selected = draft.type.ordinal,
    ) { change(draft.copy(type = ItemType.entries[it])) }
    if (draft.type != ItemType.Financing) {
        Spacer(Modifier.height(12.dp))
        Track(
            labels = listOf(R.string.simulator_money_out, R.string.simulator_money_in),
            selected = if (draft.income) 1 else 0,
        ) { change(draft.copy(income = it == 1)) }
    }
    Spacer(Modifier.height(24.dp))
    NameField(draft.title, key) { change(draft.copy(title = it)) }
    Spacer(Modifier.height(16.dp))
    when (draft.type) {
        ItemType.Once -> Fields {
            FieldRow(stringResource(R.string.simulator_amount), money(draft.amount, currency), first = true) {
                open(Field.Amount)
            }
            FieldRow(stringResource(R.string.simulator_when), monthYear(draft.month)) { open(Field.Month) }
        }
        ItemType.Repeating -> Fields {
            FieldRow(stringResource(R.string.simulator_amount), money(draft.amount, currency), first = true) {
                open(Field.Amount)
            }
            FieldRow(stringResource(R.string.simulator_every), everyOption(draft.every)) { open(Field.Every) }
            FieldRow(stringResource(R.string.simulator_from), monthYear(draft.month)) { open(Field.Month) }
            FieldRow(
                stringResource(R.string.simulator_until),
                draft.until?.let { monthYear(it) } ?: stringResource(R.string.simulator_never),
            ) { open(Field.Until) }
        }
        ItemType.Financing -> FinancingFields(draft, currency, change, open)
    }
    sheet.preview?.let { preview ->
        Spacer(Modifier.height(16.dp))
        Result(draft, preview, currency, baseCurrency)
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun FinancingFields(draft: ItemDraft, currency: String, change: (ItemDraft) -> Unit, open: (Field) -> Unit) {
    Fields {
        FieldRow(stringResource(R.string.simulator_price), money(draft.price, currency), first = true) {
            open(Field.Price)
        }
        FieldRow(stringResource(R.string.simulator_when), monthYear(draft.month)) { open(Field.Month) }
        FieldRow(stringResource(R.string.simulator_down_payment), money(draft.downPayment, currency)) {
            open(Field.DownPayment)
        }
        FieldRow(
            label = stringResource(R.string.simulator_borrowed),
            value = money(draft.borrowed.coerceAtLeast(0.0), currency),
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
                value = money(payment, currency),
                note = stringResource(R.string.simulator_monthly_payment_note),
            ) { open(Field.Payment) }
            FieldRow(
                label = stringResource(R.string.simulator_interest_rate),
                value = draft.workedRate?.let { stringResource(R.string.simulator_tan, ratePercent(it)) }
                    ?: stringResource(R.string.simulator_pays_nothing_back),
                worked = true,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable { change(if (payment == null) draft.typingPayment() else draft.typingRate()) }
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("simulator_rate_or_payment"),
            text = stringResource(
                if (payment == null) R.string.simulator_type_payment else R.string.simulator_type_rate
            ),
            style = MaterialTheme.typography.labelSmall.copy(color = Nivy, fontWeight = FontWeight.Bold),
        )
    }
    Spacer(Modifier.height(12.dp))
    Fields {
        FieldRow(
            label = stringResource(R.string.simulator_costs_at_start),
            value = money(draft.startCosts, currency),
            note = stringResource(R.string.simulator_costs_at_start_note),
            first = true,
        ) { open(Field.StartCosts) }
        FieldRow(stringResource(R.string.simulator_cost_each_payment), money(draft.paymentCost, currency)) {
            open(Field.PaymentCost)
        }
        FieldRow(
            label = stringResource(R.string.simulator_final_payment),
            value = if (draft.finalPayment > 0) {
                money(draft.finalPayment, currency)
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

// What the item would do: a one-off's month, a repeating amount's month by month and its busiest
// month, a financing's payment and what it costs.
@Composable
private fun Result(draft: ItemDraft, preview: ItemPreview, currency: String, baseCurrency: String) {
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
                Headline(stringResource(R.string.simulator_a_month, amount(financing.monthly, currency), currency))
                Line(
                    if (financing.finalPayment > 0) {
                        stringResource(
                            R.string.simulator_payments_then,
                            financing.payments,
                            amount(financing.finalPayment, currency),
                            currency,
                            monthYear(draft.month.plusMonths(financing.payments + 1L)),
                        )
                    } else {
                        stringResource(
                            R.string.simulator_payments_from_to,
                            financing.payments,
                            monthYear(draft.month.plusMonths(1)),
                            monthYear(draft.month.plusMonths(financing.payments.toLong())),
                        )
                    }
                )
                ResultRow(
                    stringResource(R.string.simulator_effective_rate),
                    stringResource(R.string.simulator_taeg_note),
                    financing.effectiveRate?.let { ratePercent(it) } ?: "-",
                )
                ResultRow(stringResource(R.string.simulator_interest), null, money(financing.interest, currency))
                ResultRow(stringResource(R.string.simulator_costs), null, money(financing.costs, currency))
                ResultRow(
                    stringResource(R.string.simulator_in_all),
                    stringResource(R.string.simulator_for_borrowed, amount(financing.borrowed, currency), currency),
                    money(financing.total, currency),
                )
            }
            draft.type == ItemType.Once && month != null -> {
                Headline(
                    stringResource(R.string.simulator_level_in, pressureName(month.pressure), monthYear(month.month))
                )
                preview.shareBefore?.let {
                    Line(
                        stringResource(R.string.simulator_share_that_month, sharePercent(month.share), sharePercent(it))
                    )
                }
                val left = month.change
                ResultRow(
                    stringResource(if (left >= 0) R.string.simulator_left else R.string.simulator_from_your_savings),
                    stringResource(
                        if (left >= 0) R.string.simulator_that_month else R.string.simulator_that_month_only
                    ),
                    money(abs(left), baseCurrency),
                )
            }
            draft.type == ItemType.Once -> Headline(
                stringResource(
                    R.string.simulator_amount_in,
                    amount(draft.amount, currency),
                    currency,
                    monthYear(draft.month),
                )
            )
            else -> {
                Headline(
                    stringResource(R.string.simulator_a_month, amount(draft.amount / draft.every, currency), currency)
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
                        stringResource(R.string.simulator_of_income, sharePercent(month.share)),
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
    Spacer(Modifier.height(2.dp))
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

// Options in a track, the chosen one filled.
@Composable
private fun Track(labels: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        labels.forEachIndexed { index, label ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            SegmentedButton(label = stringResource(label), selected = index == selected) { onSelect(index) }
        }
        Spacer(Modifier.width(8.dp))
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

// A field: its label over a note, and its value, which a tap changes; one [worked] out is grey.
@Composable
private fun FieldRow(
    label: String,
    value: String,
    note: String? = null,
    worked: Boolean = false,
    first: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    if (!first) Spacer(Modifier.height(2.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .thenIf(onClick != null) { clickable { onClick?.invoke() } }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            if (note != null) Text(text = note, style = MaterialTheme.typography.labelSmall.copy(color = Gray))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (worked) Gray else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
    }
}

// The dialog a field opens: the amount pad, the months, or how often.
@Suppress("LongParameterList")
@Composable
private fun BoxWithConstraintsScope.FieldDialogs(
    draft: ItemDraft,
    field: Field?,
    visible: Boolean,
    id: UUID,
    first: YearMonth,
    currency: String,
    change: (ItemDraft) -> Unit,
    close: () -> Unit,
) {
    val amountField = field?.takeIf { it in AmountFields }
    AmountModal(
        id = id,
        visible = visible && amountField != null,
        currency = if (amountField in PlainNumbers) "" else currency,
        initialAmount = amountField?.let { draft.valueOf(it) },
        dismiss = close,
        decimalCountMax = if (amountField == Field.Payments) 0 else 2,
        emptyAmount = if (amountField in Optional) amount(0.0, currency) else null,
        header = {
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier.padding(start = 32.dp),
                text = amountField?.let { fieldLabel(it) }.orEmpty(),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        },
        onAmountChanged = { value -> amountField?.let { change(draft.with(it, value)) } },
    )

    val monthField = field?.takeIf { it == Field.Month || it == Field.Until }
    MonthModal(
        id = id,
        visible = visible && monthField != null,
        title = monthField?.let { fieldLabel(it) }.orEmpty(),
        selected = if (monthField == Field.Until) draft.until else draft.month,
        first = if (monthField == Field.Until) draft.month else first,
        last = first.plusMonths(MonthsAhead - 1L),
        never = monthField == Field.Until,
        dismiss = close,
    ) { month ->
        when (monthField) {
            Field.Until -> change(draft.copy(until = month))
            // A repeating amount's end can't be before its start: it's left open when it would be.
            else -> month?.let { start ->
                change(draft.copy(month = start, until = draft.until?.takeIf { end -> !end.isBefore(start) }))
            }
        }
    }

    EveryModal(
        id = id,
        visible = visible && field == Field.Every,
        selected = draft.every,
        dismiss = close,
    ) { change(draft.copy(every = it)) }
}

@Composable
@ReadOnlyComposable
private fun fieldLabel(field: Field): String = stringResource(
    when (field) {
        Field.Amount -> R.string.simulator_amount
        Field.Month -> R.string.simulator_when
        Field.Every -> R.string.simulator_every
        Field.Until -> R.string.simulator_until
        Field.Price -> R.string.simulator_price
        Field.DownPayment -> R.string.simulator_down_payment
        Field.Payments -> R.string.simulator_monthly_payments
        Field.Rate -> R.string.simulator_interest_rate
        Field.Payment -> R.string.simulator_monthly_payment
        Field.StartCosts -> R.string.simulator_costs_at_start
        Field.PaymentCost -> R.string.simulator_cost_each_payment
        Field.FinalPayment -> R.string.simulator_final_payment
    }
)

// A field's value as the amount pad shows it: a rate in percent.
private fun ItemDraft.valueOf(field: Field): Double = when (field) {
    Field.Amount -> amount
    Field.Price -> price
    Field.DownPayment -> downPayment
    Field.Payments -> payments.toDouble()
    Field.Rate -> rate * Hundred
    Field.Payment -> payment ?: 0.0
    Field.StartCosts -> startCosts
    Field.PaymentCost -> paymentCost
    Field.FinalPayment -> finalPayment
    Field.Month, Field.Every, Field.Until -> 0.0
}

private fun ItemDraft.with(field: Field, value: Double): ItemDraft = when (field) {
    Field.Amount -> copy(amount = value)
    Field.Price -> copy(price = value)
    Field.DownPayment -> copy(downPayment = value)
    Field.Payments -> copy(payments = value.roundToInt())
    Field.Rate -> copy(rate = value / Hundred)
    Field.Payment -> copy(payment = value)
    Field.StartCosts -> copy(startCosts = value)
    Field.PaymentCost -> copy(paymentCost = value)
    Field.FinalPayment -> copy(finalPayment = value)
    Field.Month, Field.Every, Field.Until -> this
}

/**
 * The months to pick from, a year at a time: those from [first] to [last] can be picked, and with
 * [never], none, for a repeating amount that doesn't end.
 */
@Suppress("LongParameterList")
@Composable
internal fun BoxWithConstraintsScope.MonthModal(
    id: UUID,
    visible: Boolean,
    title: String,
    selected: YearMonth?,
    first: YearMonth,
    last: YearMonth,
    never: Boolean,
    dismiss: () -> Unit,
    onSet: (YearMonth?) -> Unit,
) {
    var chosen by remember(id) { mutableStateOf(selected) }
    var year by remember(id) { mutableIntStateOf((selected ?: first).year) }
    NivyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalSet {
                onSet(chosen)
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(title)
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YearArrow(back = true, enabled = year > first.year) { year-- }
            Text(
                modifier = Modifier.weight(1f),
                text = year.toString(),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                ),
            )
            YearArrow(back = false, enabled = year < last.year) { year++ }
        }
        Spacer(Modifier.height(16.dp))
        (1..MonthsPerYear).chunked(MonthsInRow).forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 24.dp).selectableGroup()) {
                row.forEachIndexed { column, value ->
                    if (column > 0) Spacer(Modifier.width(8.dp))
                    val month = YearMonth.of(year, value)
                    Pill(
                        label = monthName(month).take(ShortName),
                        selected = month == chosen,
                        enabled = !month.isBefore(first) && !month.isAfter(last),
                    ) { chosen = month }
                }
            }
        }
        if (never) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 24.dp)) {
                Pill(label = stringResource(R.string.simulator_never), selected = chosen == null) { chosen = null }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun YearArrow(back: Boolean, enabled: Boolean, onClick: () -> Unit) {
    NivyIcon(
        modifier = Modifier
            .clip(PillShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp)
            .thenIf(back) { rotate(HalfTurn) },
        icon = R.drawable.ic_arrow_right,
        tint = if (enabled) MaterialTheme.colorScheme.onSurface else Gray.copy(alpha = DisabledAlpha),
    )
}

/** How often a repeating amount falls: every month, every few months, or every year. */
@Composable
internal fun BoxWithConstraintsScope.EveryModal(
    id: UUID,
    visible: Boolean,
    selected: Int,
    dismiss: () -> Unit,
    onSet: (Int) -> Unit,
) {
    var chosen by remember(id) { mutableIntStateOf(selected) }
    NivyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalSet {
                onSet(chosen)
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.simulator_every))
        Spacer(Modifier.height(24.dp))
        EveryOptions.chunked(OptionsInRow).forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 24.dp).selectableGroup()) {
                row.forEachIndexed { column, months ->
                    if (column > 0) Spacer(Modifier.width(8.dp))
                    Pill(label = everyOption(months), selected = months == chosen) { chosen = months }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
@ReadOnlyComposable
private fun everyOption(months: Int): String = when (months) {
    1 -> stringResource(R.string.simulator_option_month)
    MonthsPerYear -> stringResource(R.string.simulator_option_year)
    else -> stringResource(R.string.simulator_option_months, months)
}

// An option in a pill, filled with the brand color when chosen; one that can't be chosen is faint.
@Composable
private fun RowScope.Pill(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val fill = if (selected) Nivy else MaterialTheme.colorScheme.surfaceVariant
    Text(
        modifier = Modifier
            .weight(1f)
            .clip(PillShape)
            .background(fill, PillShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 12.dp),
        text = label,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = when {
                selected -> readableTint(Nivy, White)
                enabled -> MaterialTheme.colorScheme.onSurface
                else -> Gray.copy(alpha = DisabledAlpha)
            },
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        ),
    )
}

// An amount with its currency after it: "420.00 EUR".
private fun money(value: Double, currency: String): String = "${amount(value, currency)} $currency"

private val AmountFields = setOf(
    Field.Amount, Field.Price, Field.DownPayment, Field.Payments, Field.Rate,
    Field.Payment, Field.StartCosts, Field.PaymentCost, Field.FinalPayment,
)

// A count and a rate, not amounts of money.
private val PlainNumbers = setOf(Field.Payments, Field.Rate)

// The ones left empty for none.
private val Optional = setOf(Field.DownPayment, Field.StartCosts, Field.PaymentCost, Field.FinalPayment)

private val EveryOptions = listOf(1, 2, 3, 4, 6, 12)

private const val MonthsPerYear = 12
private const val MonthsAhead = 60
private const val MonthsInRow = 4
private const val OptionsInRow = 3
private const val ShortName = 3
private const val Hundred = 100.0
private const val HalfTurn = 180f
private const val DisabledAlpha = 0.4f
