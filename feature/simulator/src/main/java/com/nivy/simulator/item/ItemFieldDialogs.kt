package com.nivy.simulator.item

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.simulator.MonthsPerYear
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChoiceGrid
import com.nivy.wallet.ui.theme.components.ChoicePill
import com.nivy.wallet.ui.theme.components.MonthPicker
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
        MonthPicker(
            year = year,
            years = first.year..last.year,
            picked = chosen,
            onYear = { year = it },
            onPick = { chosen = it },
            canPick = { !it.isBefore(first) && !it.isAfter(last) },
        )
        if (never) {
            Spacer(Modifier.height(16.dp))
            ChoicePill(
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth(),
                text = stringResource(R.string.simulator_never),
                selected = chosen == null,
                onClick = { chosen = null },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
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
        ChoiceGrid(
            labels = EveryOptions.map { everyOption(it) },
            selected = EveryOptions.indexOf(chosen),
            inRow = OptionsInRow,
        ) { chosen = EveryOptions[it] }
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
private const val OptionsInRow = 3
private const val Hundred = 100.0
