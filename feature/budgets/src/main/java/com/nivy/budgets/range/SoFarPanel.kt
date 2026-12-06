package com.nivy.budgets.range

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.PairRow
import com.nivy.budgets.buckets.bucketColor
import com.nivy.budgets.buckets.bucketName
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.utils.amountAndCode

/**
 * The buckets built up over the range, part after part up to the running one: a bar a part of what
 * was invested, set aside and not spent from the range's start, stacked, and what went over in red
 * under them; then each bucket's total, what isn't spent as what the parts over carried and what the
 * running one has left.
 */
@Composable
internal fun SoFarPanel(soFar: SoFar, range: BudgetRange, currency: String, labels: PartLabels) {
    val years = range.step == ChartStep.Year
    ChartPanel(
        title = stringResource(R.string.buckets_so_far),
        legend = { LegendText(amountAndCode(soFar.total, currency)) },
    ) {
        SoFarBars(range.parts, soFar.bars)
        RangeAxisLabels(labels)
        Spacer(Modifier.height(20.dp))
        PairRow(
            dot = bucketColor(Bucket.Investments),
            title = bucketName(Bucket.Investments),
            value = amountAndCode(soFar.invested, currency),
            note = soFar.investedAMonth?.let { stringResource(R.string.buckets_a_month, amountAndCode(it, currency)) },
        )
        Spacer(Modifier.height(12.dp))
        PairRow(
            dot = bucketColor(Bucket.SetAside),
            title = bucketName(Bucket.SetAside),
            value = amountAndCode(soFar.setAside, currency),
            note = stringResource(R.string.buckets_kept_locked),
        )
        Spacer(Modifier.height(12.dp))
        NotSpentRow(soFar, years, currency)
        Spacer(Modifier.height(16.dp))
        PanelNote(stringResource(R.string.buckets_carries_over))
        if (range.parts.any { !it.whole }) {
            Spacer(Modifier.height(4.dp))
            LegendText(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = stringResource(if (years) R.string.buckets_lighter_years else R.string.buckets_lighter_months),
            )
        }
    }
}

// The spending money not spent: what the parts over carried, in red below zero, where it comes out of
// what's set aside; and on a line of its own what the running part has left, or how far it's over.
@Composable
private fun NotSpentRow(soFar: SoFar, years: Boolean, currency: String) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val over = soFar.carried < 0
    val now = soFar.leftNow?.let { left ->
        if (left >= 0) {
            stringResource(
                if (years) R.string.buckets_left_this_year else R.string.buckets_left_this_month,
                "+${amountAndCode(left, currency)}",
            )
        } else {
            stringResource(
                if (years) R.string.buckets_over_this_year else R.string.buckets_over_this_month,
                amountAndCode(-left, currency),
            )
        }
    }
    val carried = stringResource(if (over) R.string.buckets_over_from_set_aside else R.string.buckets_not_spent_carried)
    PairRow(
        dot = bucketColor(Bucket.SpendingMoney),
        title = bucketName(Bucket.SpendingMoney),
        value = if (over) "-${amountAndCode(-soFar.carried, currency)}" else amountAndCode(soFar.carried, currency),
        note = listOfNotNull(carried, now).joinToString("\n"),
        valueColor = if (over) red else MaterialTheme.colorScheme.onSurface,
        noteLines = 2,
    )
}
