package com.nivy.budgets.buckets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.range.EarlierSalary
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.lightFilled
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.roundBar
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.amountAndCode

// The month page's "Salary split": the month's own; before its income comes in, as planned from an
// earlier month's salary, or a note while there's none to plan from; and, for a month over that had
// no income, what went out of it. Each ends in the way to change the buckets.

/** The salary's split of the month [split] splits, as [shown] says. [onChange] opens the buckets' sheet. */
@Composable
internal fun SalarySplitPanel(shown: SplitShown, split: MonthSplit, currency: String, onChange: () -> Unit) {
    when (shown) {
        SplitShown.Own -> SplitPanel(split, currency, onChange)
        is SplitShown.Planned -> PlannedSplitPanel(shown, currency, onChange)
        SplitShown.Folded -> FoldedSplitPanel(split, currency, onChange)
        SplitShown.NoIncome -> NoIncomeSplitPanel(split, currency, onChange)
    }
}

// The month's own split, its salary beside the title.
@Composable
private fun SplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(
        title = stringResource(R.string.buckets_how_split),
        legend = { LegendText(amountAndCode(split.salary, currency)) },
    ) {
        Steps(split, currency)
        PanelLeftOut(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

// Before the month's income comes in, its split as planned from an earlier month's salary, which a
// note over it names in the salary's place; its parts light-filled, as what isn't final yet is.
@Composable
private fun PlannedSplitPanel(plan: SplitShown.Planned, currency: String, onChange: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = {}) {
        ContextNote(plannedFromText(plan.from, currency))
        Spacer(Modifier.height(16.dp))
        Steps(plan.split, currency, planned = true)
        PanelLeftOut(salaryLeftOut(plan.split.leftOut, plan.split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

// Before the month's income comes in, with no earlier salary to plan from: a note in the split's
// place, and what the salary leaves out, as that may be why nothing has come in.
@Composable
private fun FoldedSplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = {}) {
        ContextNote(stringResource(R.string.buckets_split_once_salary))
        PanelLeftOut(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

// A month over that had no income, as the spending money's panel says: what went out of it, bucket
// by bucket, with no salary for it to come out of, so with no minus signs, shares or tracks.
@Composable
private fun NoIncomeSplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = {}) {
        wentOut(split).forEachIndexed { index, (bucket, amount) ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            PairRow(
                dot = bucketColor(bucket),
                title = bucketName(bucket),
                value = amountAndCode(amount, currency),
                note = if (bucket == Bucket.SpendingMoney) {
                    stringResource(R.string.buckets_spent)
                } else {
                    stepNote(bucket, split, currency)
                },
            )
        }
        PanelLeftOut(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

/** What the split is planned from, "Planned from October's 2,000.00 EUR": the month by its full name. */
@Composable
@ReadOnlyComposable
internal fun plannedFromText(from: EarlierSalary, currency: String): String = stringResource(
    R.string.buckets_planned_from,
    Month.fromMonthValue(from.month.monthValue).displayName(),
    keptAmount(from.amount, currency),
)

// The split's four steps, 16 dp apart, their parts of the tracks light-filled while [planned]:
// what's left of the spending money in the text's color, what's over it in red.
@Composable
private fun Steps(split: MonthSplit, currency: String, planned: Boolean = false) {
    splitSteps(split).forEachIndexed { index, step ->
        if (index > 0) Spacer(Modifier.height(16.dp))
        val noteColor = when {
            step.bucket != Bucket.SpendingMoney -> Gray
            split.left >= 0 -> MaterialTheme.colorScheme.onSurface
            else -> expenseRed(MaterialTheme.colorScheme.surfaceVariant)
        }
        Step(step, stepNote(step.bucket, split, currency), noteColor, currency, planned)
    }
}

// The way to the buckets' sheet, at the split's foot.
@Composable
private fun ChangeButton(onChange: () -> Unit) {
    NivyOutlinedButton(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("buckets_change"),
        text = stringResource(R.string.buckets_change),
        iconStart = R.drawable.ic_edit,
        solidBackground = true,
        onClick = onChange,
    )
}

@Composable
@ReadOnlyComposable
private fun stepNote(bucket: Bucket, split: MonthSplit, currency: String): String = when (bucket) {
    Bucket.Bills -> when (val note = billsNote(split)) {
        is BillsNote.StillDue -> stringResource(R.string.buckets_still_due, amountAndCode(note.amount, currency))
        BillsNote.AllPaid -> stringResource(R.string.buckets_all_paid)
        BillsNote.NoPlanned -> stringResource(R.string.no_planned_payments)
    }
    Bucket.Investments -> when (val note = investmentsNote(split)) {
        is InvestmentsNote.StillToMove ->
            stringResource(R.string.buckets_still_to_move, amountAndCode(note.amount, currency))
        is InvestmentsNote.MovedTo -> stringResource(R.string.buckets_moved_to, note.account)
        is InvestmentsNote.MovedToMany ->
            pluralStringResource(R.plurals.buckets_moved_to_accounts, note.accounts, note.accounts)
        InvestmentsNote.NothingMoved -> stringResource(R.string.buckets_nothing_moved)
    }
    Bucket.SetAside -> stringResource(R.string.buckets_kept_locked)
    Bucket.SpendingMoney -> if (split.left >= 0) {
        stringResource(R.string.buckets_left, amountAndCode(split.left, currency))
    } else {
        stringResource(R.string.buckets_over, amountAndCode(-split.left, currency))
    }
}

// A step of the split: the bucket's name beside its amount, its note, in [noteColor], beside its
// share of the salary, and under them its part of the salary on a track, starting where the
// buckets before it end, filled, or light-filled while it's [planned].
@Composable
private fun Step(step: SplitStep, note: String, noteColor: Color, currency: String, planned: Boolean) {
    val color = bucketColor(step.bucket)
    PairRow(
        dot = color,
        title = bucketName(step.bucket),
        value = (if (step.comesOut) "-" else "") + amountAndCode(step.amount, currency),
        note = note,
        trailing = step.tenths?.let(::percentTenths),
        noteColor = noteColor,
    )
    Spacer(Modifier.height(8.dp))
    val track = MaterialTheme.colorScheme.surface
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(12.dp)
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = radius)
        if (step.width > 0) {
            val topLeft = Offset(step.start * size.width, 0f)
            val part = Size(step.width * size.width, size.height)
            if (planned) {
                lightFilled(roundBar(topLeft, part, size.height / 2), color)
            } else {
                drawRoundRect(color = color, topLeft = topLeft, size = part, cornerRadius = radius)
            }
        }
    }
}
