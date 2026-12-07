package com.nivy.budgets.buckets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.budgets.BudgetScreenEvent
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.MonthButton
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.monthButtonText
import com.nivy.wallet.utils.amountAndCode
import java.time.YearMonth
import java.util.UUID

/**
 * The sheet that sets the buckets, open while [id] isn't null, a new one each time it opens: the
 * salary and what's set aside are set on a draft that starts from what's saved, the fixed [salary]
 * or, [fromIncome], each month's income, [split]'s; the bills and investments are [split]'s, and the
 * spending money left follows the draft. Then the month what a month doesn't spend carries over
 * from, [carrySince], or none. Nothing is saved until Save, which sends [onSave] the draft; closing
 * otherwise drops it.
 */
@Composable
internal fun BoxWithConstraintsScope.BucketsSheet(
    id: UUID?,
    split: MonthSplit?,
    setAsideShare: Double?,
    salary: Double,
    fromIncome: Boolean,
    carrySince: YearMonth?,
    firstMonth: YearMonth?,
    currency: String,
    dismiss: () -> Unit,
    onSave: (BudgetScreenEvent.OnSaveBuckets) -> Unit,
) {
    // Closing clears the id: the sheet keeps its draft while it fades out.
    val shown = dialogData(id)
    var draft by remember(shown) {
        mutableStateOf(
            BucketsDraft(
                salary = salary,
                amount = split?.setAside ?: 0.0,
                share = setAsideShare,
                fromIncome = fromIncome,
                income = split?.income ?: 0.0,
                carrySince = carrySince,
            )
        )
    }
    // The months to carry over from as they are when the sheet opens, the row showing the one
    // picked, or Off, the latest months beside it, while it's off.
    val running = runningMonth(LocalPeriodState.current.startDayOfMonth, LocalTimeProvider.current)
    val months = remember(shown) { carryMonths(running, carrySince, firstMonth) }
    val carryRow = remember(shown) {
        LazyListState(firstVisibleItemIndex = carrySince?.let { months.indexOf(it) + 1 } ?: 0)
    }
    var pad by remember(shown) { mutableStateOf<PadField?>(null) }
    // The pad keeps what's typed in it by its id: a new one each time it opens, or the form changes.
    var padId by remember(shown) { mutableStateOf(UUID.randomUUID()) }
    val bills = split?.bills?.total ?: 0.0
    val investments = split?.investments?.total ?: 0.0
    val free = draft.free(bills, investments)

    NivyModal(
        id = shown,
        visible = id != null,
        dismiss = dismiss,
        primaryAction = {
            ModalSave(modifier = Modifier.testTag("buckets_save")) {
                onSave(draft.save())
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.buckets_title))
        Spacer(Modifier.height(4.dp))
        LegendText(stringResource(R.string.buckets_caption), Modifier.padding(horizontal = 24.dp))

        Spacer(Modifier.height(24.dp))
        // The month's income is what it is: only a fixed salary is typed.
        EditRow(
            name = stringResource(R.string.buckets_salary),
            counts = stringResource(
                if (draft.fromIncome) R.string.buckets_salary_income_note else R.string.buckets_salary_note
            ),
            value = amountAndCode(draft.monthSalary, currency),
            under = null,
            dot = null,
            onClick = if (draft.fromIncome) {
                null
            } else {
                {
                    pad = PadField.Salary
                    padId = UUID.randomUUID()
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        SegmentedTrack(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .testTag("buckets_salary_kind"),
            labels = listOf(
                stringResource(R.string.buckets_salary_from_income),
                stringResource(R.string.buckets_salary_fixed),
            ),
            selected = if (draft.fromIncome) 0 else 1,
        ) { draft = draft.copy(fromIncome = it == 0) }
        Spacer(Modifier.height(24.dp))
        EditRow(
            name = bucketName(Bucket.Bills),
            counts = stringResource(R.string.buckets_bills_note),
            value = amountAndCode(bills, currency),
            under = draft.shareOf(bills)?.let(::percent),
            dot = bucketColor(Bucket.Bills),
        )
        Spacer(Modifier.height(16.dp))
        EditRow(
            name = bucketName(Bucket.Investments),
            counts = stringResource(R.string.buckets_investments_note),
            value = amountAndCode(investments, currency),
            under = draft.shareOf(investments)?.let(::percent),
            dot = bucketColor(Bucket.Investments),
        )
        Spacer(Modifier.height(16.dp))
        val share = draft.share
        EditRow(
            name = bucketName(Bucket.SetAside),
            counts = stringResource(R.string.buckets_set_aside_note, currency),
            value = share?.let(::percent) ?: amountAndCode(draft.amount, currency),
            under = if (share != null) {
                amountAndCode(draft.setAside, currency)
            } else {
                draft.shareOf(draft.amount)?.let(::percent)
            },
            dot = bucketColor(Bucket.SetAside),
        ) {
            pad = PadField.SetAside
            padId = UUID.randomUUID()
        }
        Spacer(Modifier.height(16.dp))
        EditRow(
            name = bucketName(Bucket.SpendingMoney),
            counts = stringResource(R.string.buckets_spending_money_note),
            value = amountAndCode(free, currency),
            under = draft.shareOf(free)?.let(::percent),
            dot = bucketColor(Bucket.SpendingMoney),
        )
        Spacer(Modifier.height(24.dp))
        CarryOverRow(months, draft.carrySince, carryRow) { draft = draft.copy(carrySince = it) }
        Spacer(Modifier.height(24.dp))
    }

    // Over the sheet, and closed by Back before it: it comes after it, with a new id each time it opens.
    val field = dialogData(pad)
    val asShare = field == PadField.SetAside && draft.share != null
    AmountModal(
        id = padId,
        visible = pad != null,
        currency = if (asShare) "" else currency,
        initialAmount = if (field == PadField.SetAside) draft.padValue else draft.salary,
        dismiss = { pad = null },
        decimalCountMax = if (asShare) 0 else 2,
        header = {
            PadHeader(field, currency, asShare) { percent ->
                if (percent != asShare) {
                    draft = draft.switched()
                    padId = UUID.randomUUID()
                }
            }
        },
    ) { value ->
        draft = if (field == PadField.SetAside) draft.withPadValue(value) else draft.copy(salary = value)
    }
}

/** What the amount pad sets: the salary, or what's set aside. */
private enum class PadField { Salary, SetAside }

// The pad's title, and for what's set aside the form it's set in: the currency, or a share in percent.
@Composable
private fun PadHeader(field: PadField?, currency: String, asShare: Boolean, onShare: (Boolean) -> Unit) {
    Spacer(Modifier.height(24.dp))
    Text(
        modifier = Modifier.padding(start = 32.dp),
        text = when (field) {
            PadField.Salary -> stringResource(R.string.buckets_salary)
            PadField.SetAside -> bucketName(Bucket.SetAside)
            null -> ""
        },
        style = MaterialTheme.typography.titleLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
    if (field == PadField.SetAside) {
        Spacer(Modifier.height(16.dp))
        SegmentedTrack(
            modifier = Modifier.padding(horizontal = 24.dp),
            labels = listOf(currency, Percent),
            selected = if (asShare) 1 else 0,
        ) { onShare(it == 1) }
    }
}

// What a month doesn't spend carrying over to the next, from the month picked: its name over what it
// does, then a row of pills to pick it with, the period dialog's, Off and then the [months].
@Composable
private fun CarryOverRow(
    months: List<YearMonth>,
    picked: YearMonth?,
    state: LazyListState,
    onPick: (YearMonth?) -> Unit,
) {
    NameOverNote(
        name = stringResource(R.string.buckets_carry_over),
        note = stringResource(R.string.buckets_carry_over_note),
        modifier = Modifier.padding(horizontal = 24.dp),
    )
    Spacer(Modifier.height(16.dp))
    val thisYear = LocalTimeProvider.current.localDateNow().year
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = CarryOff) {
            MonthButton(selected = picked == null, text = stringResource(R.string.buckets_carry_off)) { onPick(null) }
        }
        items(months, key = { it.toString() }) { month ->
            MonthButton(
                selected = month == picked,
                text = monthButtonText(Month.fromMonthValue(month.monthValue), month.year, thisYear),
            ) { onPick(month) }
        }
    }
}

// A line of the sheet: a bucket's color and name over what it counts, and its amount over its other
// form, its share or the amount a share comes to. With [onClick] the amount is a field to tap and
// change; without, it's worked out.
@Composable
private fun EditRow(
    name: String,
    counts: String,
    value: String,
    under: String?,
    dot: Color?,
    onClick: (() -> Unit)? = null,
) {
    Row(modifier = Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) {
            Box(
                Modifier
                    .size(12.dp)
                    .background(dot, CircleShape)
            )
            Spacer(Modifier.width(12.dp))
        }
        NameOverNote(name = name, note = counts, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            val field = if (onClick != null) {
                Modifier
                    .clip(PillShape)
                    .border(2.dp, MaterialTheme.colorScheme.surfaceVariant, PillShape)
                    .clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            }
            Text(
                modifier = field.padding(horizontal = 14.dp, vertical = 8.dp),
                text = value,
                maxLines = 1,
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            if (under != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    modifier = Modifier.padding(end = 14.dp),
                    text = under,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                )
            }
        }
    }
}

// A line's name over what it says of it, in the sheet's words.
@Composable
private fun NameOverNote(name: String, note: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = name,
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(2.dp))
        // On a narrow phone it takes a second line rather than losing its end.
        Text(text = note, maxLines = 2, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
    }
}

private const val Percent = "%"

// The key of the pill that turns carrying over off, beside the months' "2026-06".
private const val CarryOff = "off"
