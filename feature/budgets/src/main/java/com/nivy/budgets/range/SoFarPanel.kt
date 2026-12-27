package com.nivy.budgets.range

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.BucketKinds
import com.nivy.budgets.buckets.PairRow
import com.nivy.budgets.buckets.bucketColor
import com.nivy.budgets.buckets.bucketName
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.keptAmount
import kotlin.math.abs

/**
 * The buckets built up over the parts of [times], one after the other up to the running one: a bar a
 * part of what was invested, set aside and not spent from the first's start, stacked, and what went
 * over in red under them; then each bucket's total, the three adding up to the panel's, what isn't
 * spent the running month's too. The [foot] is under them: on the page, how what isn't spent carries
 * over ([CarriesOverNotes]); in an answer, its finding. A row's note is cut on the page once it's too
 * long for its line, and in an answer it goes on onto more ([wholeNotes]), as in [SalaryWentPanel]. The
 * amounts hide by their [kinds]. While only some do, nothing says that any of it is over, and the bars are
 * of what was invested alone, or left out where that hides or is nothing.
 */
@Composable
internal fun SoFarPanel(
    soFar: SoFar,
    times: RangeTimes,
    currency: String,
    wholeNotes: Boolean = false,
    kinds: BucketKinds = BucketKinds.OnTab,
    foot: @Composable ColumnScope.() -> Unit,
) {
    ChartPanel(
        title = stringResource(R.string.buckets_so_far),
        legend = { LegendText(amountAndCode(soFar.total, currency, kinds.flow)) },
    ) {
        // Of what was invested alone, there's nothing to draw where nothing was.
        val showsChart = if (kinds.drawsSpendingAlone) soFar.invested > 0 else !kinds.hidesCharts
        if (showsChart) {
            val bars = if (kinds.drawsSpendingAlone) soFar.bars.map { it?.investedOnly() } else soFar.bars
            SoFarBars(times, bars)
            RangeAxisLabels(partLabels(times))
            PartLooksLegend(times) { bars[it]?.drawn == true }
            Spacer(Modifier.height(20.dp))
        }
        PairRow(
            dot = bucketColor(Bucket.Investments),
            title = bucketName(Bucket.Investments),
            value = amountAndCode(soFar.invested, currency, kinds.spending),
            note = soFar.investedAMonth?.let {
                stringResource(R.string.buckets_a_month, keptAmount(it, currency, kinds.spending))
            },
            noteLines = noteLines(wholeNotes),
        )
        Spacer(Modifier.height(12.dp))
        PairRow(
            dot = bucketColor(Bucket.SetAside),
            title = bucketName(Bucket.SetAside),
            value = amountAndCode(soFar.setAside, currency, kinds.flow),
            note = stringResource(R.string.buckets_kept_locked),
            noteLines = noteLines(wholeNotes),
        )
        Spacer(Modifier.height(12.dp))
        NotSpentRow(soFar, currency, noteLines(wholeNotes, onPage = 2), kinds)
        foot()
    }
}

/** How what isn't spent carries over, under the buckets so far, a grey line each. */
@Composable
internal fun CarriesOverNotes() {
    Spacer(Modifier.height(16.dp))
    ContextNote(stringResource(R.string.buckets_carries_over))
    Spacer(Modifier.height(4.dp))
    ContextNote(stringResource(R.string.buckets_over_takes_from_it))
}

// The spending money not spent so far, the running month's too, in red below zero, where it comes
// out of what's set aside; and on a line of its own the running month's part in it, as Where the
// salary went says it, or, when it isn't part of it, what the running month has left or how far
// it's over, in a range of years too; or that nothing has come in yet, while it waits for its income.
// Its note takes up to [noteLines]. Where that it's over hides, only that nothing has come in yet is said.
@Composable
private fun NotSpentRow(soFar: SoFar, currency: String, noteLines: Int, kinds: BucketKinds) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val notSpent = soFar.notSpent
    val over = kinds.showsOver(notSpent)
    val left = soFar.leftNow ?: 0.0
    val amount = keptAmount(abs(left), currency, kinds.flow)
    val now = when {
        soFar.awaitsIncome -> stringResource(R.string.buckets_no_income_yet)
        kinds.hidesHints -> null
        left > 0 && left <= notSpent -> stringResource(R.string.buckets_of_it_this_month, amount)
        left > 0 -> stringResource(R.string.buckets_left_this_month, amount)
        left < 0 -> stringResource(R.string.buckets_over_this_month, amount)
        else -> null
    }
    val carried = stringResource(if (over) R.string.buckets_over_from_set_aside else R.string.buckets_not_spent_carried)
    PairRow(
        dot = bucketColor(Bucket.SpendingMoney),
        title = bucketName(Bucket.SpendingMoney),
        value = if (over) {
            "-${amountAndCode(-notSpent, currency, kinds.flow)}"
        } else {
            amountAndCode(notSpent, currency, kinds.flow)
        },
        note = listOfNotNull(carried.takeUnless { kinds.hidesHints }, now).joinToString("\n").ifEmpty { null },
        valueColor = if (over) red else MaterialTheme.colorScheme.onSurface,
        noteLines = noteLines,
    )
}
