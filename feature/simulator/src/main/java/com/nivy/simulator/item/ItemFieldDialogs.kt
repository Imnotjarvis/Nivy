package com.nivy.simulator.item

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.utils.thenIf
import com.nivy.simulator.MonthsPerYear
import com.nivy.ui.R
import com.nivy.wallet.ui.component.monthName
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.formatAmount
import java.time.YearMonth
import java.util.UUID
import kotlin.math.roundToInt

// The dialog a field opens: the amount pad, the months, or how often.
@Suppress("LongParameterList")
@Composable
internal fun BoxWithConstraintsScope.FieldDialogs(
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
        emptyAmount = if (amountField in Optional) formatAmount(0.0, currency) else null,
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
            ModalDone {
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
            ModalDone {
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
internal fun everyOption(months: Int): String = when (months) {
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

private val AmountFields = setOf(
    Field.Amount, Field.Price, Field.DownPayment, Field.Payments, Field.Rate,
    Field.Payment, Field.StartCosts, Field.PaymentCost, Field.FinalPayment,
)

// A count and a rate, not amounts of money.
private val PlainNumbers = setOf(Field.Payments, Field.Rate)

// The ones left empty for none.
private val Optional = setOf(Field.DownPayment, Field.StartCosts, Field.PaymentCost, Field.FinalPayment)

private val EveryOptions = listOf(1, 2, 3, 4, 6, 12)

private const val MonthsAhead = 60
private const val MonthsInRow = 4
private const val OptionsInRow = 3
private const val ShortName = 3
private const val Hundred = 100.0
private const val HalfTurn = 180f
private const val DisabledAlpha = 0.4f
