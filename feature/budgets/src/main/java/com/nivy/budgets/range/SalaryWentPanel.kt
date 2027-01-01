package com.nivy.budgets.range

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.BucketKinds
import com.nivy.budgets.buckets.LeftOutRows
import com.nivy.budgets.buckets.PairRow
import com.nivy.budgets.buckets.bucketColor
import com.nivy.budgets.buckets.bucketName
import com.nivy.budgets.buckets.salaryLeftOut
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.keptAmount
import kotlin.math.abs

/**
 * Where the salary went over the parts of [times]: a bar a part, the buckets stacked in the order
 * they come out of the salary, under the salary's line, dashed across; then a row a bucket, and what
 * no bucket took and wasn't spent, with what of it the parts not finished yet have, or that nothing
 * has come in yet, while the running month waits for its income; or, in red, how far the spending
 * went over the salary. Under them, a row each as the month's Salary split has them
 * ([LeftOutRows]), what was left out of the statistics: the income while the salary is taken from it,
 * the bills, and what was moved to investments and taken out of them. An answer's finding goes at its
 * [foot]; on the page there's none. A row's note too long for its line is cut there; in an answer,
 * where text is never cut, it goes on onto more ([wholeNotes]). The amounts hide by their [kinds]. While
 * only some do, no share shows, nor the row of what wasn't spent or went over, and the bars are of what
 * went out alone, or left out where that hides.
 */
@Composable
internal fun SalaryWentPanel(
    went: SalaryWent,
    times: RangeTimes,
    currency: String,
    wholeNotes: Boolean = false,
    kinds: BucketKinds = BucketKinds.OnTab,
    foot: @Composable ColumnScope.() -> Unit = {},
) {
    val notSpent = went.notSpent
    val over = kinds.showsOver(notSpent.amount)
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    ChartPanel(
        title = stringResource(R.string.buckets_salary_went),
        legend = { LegendText(amountAndCode(went.salary, currency, kinds.salary)) },
    ) {
        if (!kinds.hidesCharts) {
            val bars = if (kinds.drawsSpendingAlone) went.bars.map { it.outOnly() } else went.bars
            SalaryBars(times, bars, showsSalary = !kinds.drawsSpendingAlone)
            RangeAxisLabels(partLabels(times))
            PartLooksLegend(times) { part -> bars[part].stack.any { it > 0 } }
            Spacer(Modifier.height(20.dp))
        }
        InfoRows(went.buckets) { row ->
            val kind = kinds.wentTo(row.bucket)
            PairRow(
                dot = bucketColor(row.bucket),
                title = bucketName(row.bucket),
                value = amountAndCode(row.amount, currency, kind),
                note = row.aMonth?.let { stringResource(R.string.buckets_a_month, keptAmount(it, currency, kind)) },
                trailing = row.tenths?.takeUnless { kinds.hidesHints }?.let { percentTenths(it) },
                noteLines = noteLines(wholeNotes),
            )
        }
        // Not while some amounts hide: neither "Not spent" nor "Over" is said, as either could be wrong.
        if (!kinds.hidesHints) {
            Spacer(Modifier.height(12.dp))
            // Not spent is the room left under the salary's line, which nothing is drawn in: no mark.
            PairRow(
                dot = if (over) red else Color.Transparent,
                title = stringResource(if (over) R.string.buckets_over_legend else R.string.buckets_not_spent),
                // How far it went over, as "X over" says it.
                value = amountAndCode(abs(notSpent.amount), currency, kinds.flow),
                note = notSpent.notOver?.let { notOverText(it, times.years, currency) }
                    ?: stringResource(R.string.buckets_no_income_yet).takeIf { notSpent.awaitsIncome },
                trailing = notSpent.tenths?.let { percentTenths(it) },
                valueColor = if (over) red else MaterialTheme.colorScheme.onSurface,
                // The longer note, with an amount in the thousands, takes two lines rather than being cut.
                noteLines = noteLines(wholeNotes, onPage = 2),
            )
        }
        // Its income is there only while the salary is taken from it.
        LeftOutRows(salaryLeftOut(went.leftOut, fromIncome = true), currency, kinds)
        foot()
    }
}

/** How many lines a row's note may take: those it has [onPage], or as many as it needs, [whole]. */
internal fun noteLines(whole: Boolean, onPage: Int = 1): Int = if (whole) Int.MAX_VALUE else onPage

// What of the not spent the parts not finished yet have: the running one's, or with parts still to
// come.
@Composable
@ReadOnlyComposable
private fun notOverText(notOver: NotOver, years: Boolean, currency: String): String = stringResource(
    when {
        notOver.toCome && years -> R.string.buckets_of_it_years_not_finished
        notOver.toCome -> R.string.buckets_of_it_months_not_finished
        years -> R.string.buckets_of_it_this_year
        else -> R.string.buckets_of_it_this_month
    },
    keptAmount(notOver.amount, currency, AmountKind.Flow),
)
