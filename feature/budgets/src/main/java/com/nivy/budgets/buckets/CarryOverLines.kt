package com.nivy.budgets.buckets

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.amountAndCode
import java.time.YearMonth

/**
 * Under the running month's figures in "Spending money left", while what months don't spend carries
 * over: what the months before it didn't spend, in the panel's secondary text, and with it what
 * there is to spend in all, in its text color a step bolder, red once it's below zero.
 */
@Composable
internal fun CarryOverLines(lines: CarryLines, currency: String) {
    val color = if (lines.inAll < 0) {
        expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Spacer(Modifier.height(8.dp))
    LegendText(carriedText(lines, currency), Modifier.padding(horizontal = 8.dp))
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = inAllText(lines, currency),
        style = MaterialTheme.typography.labelMedium.copy(color = color, fontWeight = FontWeight.Black),
    )
}

/** What the months before didn't spend, "+430.00 EUR not spent in Jun - Oct", or how far they went over. */
@Composable
@ReadOnlyComposable
internal fun carriedText(lines: CarryLines, currency: String): String {
    val months = monthsSpan(lines.first, lines.last)
    return if (lines.carried >= 0) {
        stringResource(R.string.buckets_not_spent_in, "+${amountAndCode(lines.carried, currency)}", months)
    } else {
        stringResource(R.string.buckets_over_in, amountAndCode(-lines.carried, currency), months)
    }
}

/** What there is to spend in all, this month's left and what the months before didn't spend, or how far it's over. */
@Composable
@ReadOnlyComposable
internal fun inAllText(lines: CarryLines, currency: String): String = if (lines.inAll >= 0) {
    stringResource(R.string.buckets_to_spend_in_all, amountAndCode(lines.inAll, currency))
} else {
    stringResource(R.string.buckets_over_in_all, amountAndCode(-lines.inAll, currency))
}

/**
 * The months from [first] to [last] by their short names, "Jun - Oct", as a chart names them; one
 * alone, its name; with the years at both ends when they're two. Kept on one line: on a narrow
 * phone the line breaks before them, not between them.
 */
@Composable
@ReadOnlyComposable
internal fun monthsSpan(first: YearMonth, last: YearMonth): String {
    val years = first.year != last.year
    val from = pointLabel(first.atDay(1), ChartStep.Month, spansYears = years).replace(' ', NoBreak)
    val to = pointLabel(last.atDay(1), ChartStep.Month, spansYears = years).replace(' ', NoBreak)
    return if (first == last) from else stringResource(R.string.buckets_months_span, from, to)
}

private const val NoBreak = '\u00A0'
