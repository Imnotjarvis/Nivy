package com.nivy.reports.trends

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.period
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.signedAmount
import com.nivy.wallet.utils.unbroken

/**
 * The net worth now and, under it, how it changed over the range, beside the same adjusted for inflation
 * where there's one, with the month whose prices it's adjusted to under both.
 */
@Composable
internal fun NetWorthSummary(detail: TrendsDetail, currency: String) {
    val months = detail.months
    // Both changes are from the same net worth: adjusted to the prices it was held at, it's as it was.
    val from = detail.start?.netWorth ?: months.first().netWorth
    val adjusted = detail.adjustedNetWorth
    Column(Modifier.padding(horizontal = 24.dp)) {
        FigureLabel(stringResource(R.string.net_worth))
        Spacer(Modifier.height(4.dp))
        BalanceRow(
            modifier = Modifier.testTag("trends_net_worth"),
            currency = currency,
            balance = months.last().netWorth,
            kind = AmountKind.Balance,
        )
        Spacer(Modifier.height(12.dp))
        SideBySide {
            Change(
                label = changeLabel(detail.range, months.first().period),
                from = from,
                to = months.last().netWorth,
                currency = currency,
            )
            if (adjusted != null) {
                Change(
                    label = stringResource(R.string.trends_adjusted_for_inflation),
                    from = from,
                    to = adjusted.values.last(),
                    currency = currency,
                )
            }
        }
        if (adjusted != null) {
            Spacer(Modifier.height(12.dp))
            val month = monthYear(adjusted.pricesOf.period()).unbroken()
            FigureLabel(stringResource(R.string.trends_adjusted_with_prices_as_in, month))
        }
    }
}

// The range, as its panel's title says it, but with the first month short ("Since Sep 2025"): whole, a
// long one has no room beside the other change on a narrow phone.
@Composable
@ReadOnlyComposable
private fun changeLabel(range: TrendsRange, first: TimePeriod): String = when (range) {
    TrendsRange.All -> stringResource(R.string.since_time, shortMonthYear(first))
    else -> overTitle(range, first)
}

// How much the net worth changed [from] what it was [to] what it is, under what the change is, [label],
// and over its share of what it was, when that's above nothing. TalkBack reads the three as one. Hidden while
// other amounts show, it has neither its color nor its share, which would tell it.
@Composable
private fun Change(label: String, from: Double, to: Double, currency: String) {
    val change = to - from
    val page = MaterialTheme.colorScheme.background
    val color = when {
        AmountPrivacy.hidesSign(AmountKind.Mixed) -> MaterialTheme.colorScheme.onSurface
        change >= 0 -> incomeGreen(page)
        else -> expenseRed(page)
    }
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        FigureLabel(label)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${signedAmount(change, currency)} $currency".unbroken(),
            style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.Bold),
        )
        if (from > 0 && !AmountPrivacy.hidesHint(AmountKind.Mixed)) {
            Text(
                text = signedPercent(change / from),
                style = MaterialTheme.typography.bodyMedium.copy(color = color),
            )
        }
    }
}

// A small grey label over a figure, in regular weight, so the figure leads.
@Composable
private fun FigureLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
}

// One or two [changes] in columns, the second from the middle of the row, or from as much before it as it
// needs to stay whole. Where the two don't fit side by side, as in large text, it goes under the first.
@Composable
private fun SideBySide(changes: @Composable () -> Unit) {
    Layout(content = changes, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = ColumnsGap.roundToPx()
        val width = constraints.maxWidth
        val columns = measurables.map { it.measure(Constraints(maxWidth = width)) }
        val first = columns.first()
        val second = columns.getOrNull(1) ?: return@Layout layout(width, first.height) { first.placeRelative(0, 0) }
        val start = maxOf(first.width + gap, minOf((width + gap) / 2, width - second.width))
        if (start + second.width <= width) {
            layout(width, maxOf(first.height, second.height)) {
                first.placeRelative(0, 0)
                second.placeRelative(start, 0)
            }
        } else {
            val top = first.height + UnderGap.roundToPx()
            layout(width, top + second.height) {
                first.placeRelative(0, 0)
                second.placeRelative(0, top)
            }
        }
    }
}

// Between two changes side by side, and one under the other.
private val ColumnsGap = 16.dp
private val UnderGap = 12.dp
