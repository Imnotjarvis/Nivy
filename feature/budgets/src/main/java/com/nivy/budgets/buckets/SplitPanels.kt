package com.nivy.budgets.buckets

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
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
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LeftOutLine
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.keptAmount
import kotlinx.collections.immutable.ImmutableList

// The month page's "Salary split": the month's own; before its income comes in, as planned from an
// earlier month's salary, or a note while there's none to plan from; and, for a finished month that
// had no income, what went out of it. What the salary leaves out of the statistics is a row each
// under the buckets, and each ends in the way to change the buckets. While only some amounts are hidden, its
// bar and its shares, which would tell one from another, are left out ([BucketKinds.hidesHints]).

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

// The month's own split, its salary beside the title: the bar of it, then a row a bucket.
@Composable
private fun SplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(
        title = stringResource(R.string.buckets_how_split),
        legend = { LegendText(amountAndCode(split.salary, currency, AmountKind.Income)) },
    ) {
        SplitOverview(split)
        Steps(split, currency)
        LeftOutRows(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

// Before the month's income comes in, its split as planned from an earlier month's salary, which a
// note over it names in the salary's place; its bar light-filled, as what isn't final yet is.
@Composable
private fun PlannedSplitPanel(plan: SplitShown.Planned, currency: String, onChange: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = {}) {
        ContextNote(plannedFromText(plan.from, currency))
        Spacer(Modifier.height(16.dp))
        SplitOverview(plan.split, planned = true)
        Steps(plan.split, currency)
        LeftOutRows(salaryLeftOut(plan.split.leftOut, plan.split.fromIncome), currency)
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
        LeftOutRows(salaryLeftOut(split.leftOut, split.fromIncome), currency)
        Spacer(Modifier.height(20.dp))
        ChangeButton(onChange)
    }
}

// A finished month that had no income, as the spending money's panel says: what went out of it,
// bucket by bucket, with no salary for it to come out of, so with no bar or shares.
@Composable
private fun NoIncomeSplitPanel(split: MonthSplit, currency: String, onChange: () -> Unit) {
    ChartPanel(title = stringResource(R.string.buckets_how_split), legend = {}) {
        wentOut(split).forEachIndexed { index, (bucket, amount) ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            PairRow(
                dot = bucketColor(bucket),
                title = bucketName(bucket),
                value = amountAndCode(amount, currency, BucketKinds.OnTab.wentTo(bucket)),
                note = if (bucket == Bucket.SpendingMoney) {
                    stringResource(R.string.buckets_spent)
                } else {
                    stepNote(bucket, split, currency)
                },
            )
        }
        LeftOutRows(salaryLeftOut(split.leftOut, split.fromIncome), currency)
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
    keptAmount(from.amount, currency, AmountKind.Income),
)

// The split in one bar over its rows, as the buckets' sheet draws it, 16 dp over the first row:
// each bucket as wide as its share of the salary, in the rows' order, light-filled while [planned].
@Composable
private fun SplitOverview(split: MonthSplit, planned: Boolean = false) {
    if (BucketKinds.OnTab.hidesHints) return
    BucketsBar(
        bar = splitBarParts(split),
        background = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .testTag("buckets_split_bar"),
        planned = planned,
    )
    Spacer(Modifier.height(16.dp))
}

// The split's four steps, a row each, 16 dp apart: what's left of the spending money in the text's
// color, what's over it in red, where that shows.
@Composable
private fun Steps(split: MonthSplit, currency: String) {
    splitSteps(split).forEachIndexed { index, step ->
        if (index > 0) Spacer(Modifier.height(16.dp))
        val noteColor = when {
            step.bucket != Bucket.SpendingMoney -> Gray
            BucketKinds.OnTab.showsOver(split.left) -> expenseRed(MaterialTheme.colorScheme.surfaceVariant)
            else -> MaterialTheme.colorScheme.onSurface
        }
        Step(step, stepNote(step.bucket, split, currency), noteColor, currency)
    }
}

// What the salary's split leaves out of the statistics, a row each, under the rows over them: its
// name grey, as it's context, which wraps rather than being cut, and its amount at the end. The range
// page's Where the salary went says it the same way.
@Composable
internal fun LeftOutRows(
    lines: ImmutableList<LeftOutLine>,
    currency: String,
    kinds: BucketKinds = BucketKinds.OnTab,
) {
    if (lines.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    InfoRows(lines) { line ->
        InfoRow(
            title = stringResource(leftOutRowName(line)),
            value = amountAndCode(line.amount, currency, kinds.of(line)),
            titleColor = Gray,
            wrapsTitle = true,
        )
    }
}

/**
 * What a row of the salary's split calls what it leaves out, [line]: "Income left out", "Bills left
 * out", "Investments left out" and "Withdrawals left out", or "Left out": short enough to keep to
 * one line beside the amount on a 360 dp phone.
 */
@StringRes
internal fun leftOutRowName(line: LeftOutLine): Int = when (line.text) {
    R.string.left_out_income_amount -> R.string.buckets_income_left_out
    R.string.left_out_bills_amount -> R.string.buckets_bills_left_out
    R.string.left_out_invested_amount -> R.string.buckets_invested_left_out
    R.string.left_out_withdrawn_amount -> R.string.buckets_withdrawn_left_out
    else -> R.string.left_out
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
private fun stepNote(bucket: Bucket, split: MonthSplit, currency: String): String? = when (bucket) {
    Bucket.Bills -> when (val note = billsNote(split)) {
        is BillsNote.StillDue ->
            stringResource(R.string.buckets_still_due, amountAndCode(note.amount, currency, AmountKind.Spending))
        BillsNote.AllPaid -> stringResource(R.string.buckets_all_paid)
        BillsNote.NoPlanned -> stringResource(R.string.no_planned_payments)
    }
    Bucket.Investments -> when (val note = investmentsNote(split)) {
        is InvestmentsNote.StillToMove ->
            stringResource(R.string.buckets_still_to_move, amountAndCode(note.amount, currency, AmountKind.Spending))
        is InvestmentsNote.MovedTo -> stringResource(R.string.buckets_moved_to, note.account)
        is InvestmentsNote.MovedToMany ->
            pluralStringResource(R.plurals.buckets_moved_to_accounts, note.accounts, note.accounts)
        InvestmentsNote.NothingMoved -> stringResource(R.string.buckets_nothing_moved)
    }
    Bucket.SetAside -> stringResource(R.string.buckets_kept_locked)
    Bucket.SpendingMoney -> when {
        // Neither left nor over: with what it is hidden, either could be wrong.
        BucketKinds.OnTab.hidesHints -> null
        split.left < 0 -> stringResource(R.string.buckets_over, amountAndCode(-split.left, currency, AmountKind.Flow))
        else -> stringResource(R.string.buckets_left, amountAndCode(split.left, currency, AmountKind.Flow))
    }
}

// A step of the split: the bucket's dot and name over its note, in [noteColor], and at the end its
// amount over its share of the salary. The amount is plain, as the panel's title says the buckets
// split the salary.
@Composable
private fun Step(step: SplitStep, note: String?, noteColor: Color, currency: String) {
    PairRow(
        dot = bucketColor(step.bucket),
        title = bucketName(step.bucket),
        value = amountAndCode(step.amount, currency, BucketKinds.OnTab.of(step.bucket)),
        note = note,
        trailing = step.tenths?.takeUnless { BucketKinds.OnTab.hidesHints }?.let(::percentTenths),
        noteColor = noteColor,
    )
}
