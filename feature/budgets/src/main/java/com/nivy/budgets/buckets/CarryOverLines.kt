package com.nivy.budgets.buckets

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.expenseRed
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.amountAndCode
import java.time.YearMonth

/**
 * The lines under the spending money left, one fact each. While what months don't spend carries
 * over, [carry]: what there is to spend in all, in the text's color, red once it's below zero, over
 * what the months before didn't spend, grey. Otherwise, grey, the month's spending money and, before
 * the month starts, what's left a day, as no tile says it yet. A day held, [reading], says which day
 * the amount is of in place of the line under it, so that the panel stays as tall. What a month
 * that hasn't started already has charged in it is a note of its own.
 */
@Composable
internal fun LeftLines(split: MonthSplit, carry: CarryLines?, reading: LeftReading?, currency: String) {
    val held = reading?.let { stringResource(R.string.buckets_left_on, dayLabel(it.day)) }
    when {
        carry != null && held != null -> {
            ContextNote(held)
            Spacer(Modifier.height(4.dp))
            InAllLine(carry, currency)
        }
        carry != null -> {
            InAllLine(carry, currency)
            Spacer(Modifier.height(4.dp))
            ContextNote(carriedText(carry, currency))
        }
        else -> {
            ContextNote(held ?: stringResource(R.string.buckets_of_this_month, amountAndCode(split.free, currency)))
            leftADayUnderLeft(split)?.takeIf { held == null }?.let {
                Spacer(Modifier.height(4.dp))
                ContextNote(stringResource(R.string.buckets_a_day, amountAndCode(it, currency)))
            }
        }
    }
    chargedBeforeItStarts(split)?.let {
        Spacer(Modifier.height(12.dp))
        ContextNote(stringResource(R.string.buckets_charged_later, amountAndCode(it, currency)))
    }
}

// What there is to spend in all, at the body's size: in the text's color, red once it's below zero.
@Composable
private fun InAllLine(lines: CarryLines, currency: String) {
    PanelNote(
        text = inAllText(lines, currency),
        color = if (lines.inAll < 0) {
            expenseRed(MaterialTheme.colorScheme.surfaceVariant)
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        fontWeight = FontWeight.Normal,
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
