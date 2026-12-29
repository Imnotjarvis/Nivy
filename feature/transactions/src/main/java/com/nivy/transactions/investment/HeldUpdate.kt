package com.nivy.transactions.investment

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.nivy.base.time.localDate
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.transactions.hidesInvested
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.utils.formatGainPercent
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.unbroken

/**
 * What's read of an [update] a finger holds, in [currency]: "Nov 14 · 1,250.00 EUR · +4.2%", its gain on the money
 * invested by then in green, or in red for a loss. The date and the amount are each kept on one line. While only some
 * amounts are hidden, the percentage would tell them: it's left out.
 */
@Composable
@ReadOnlyComposable
internal fun updateReading(update: GraphUpdate, currency: String): AnnotatedString {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val day = dayLabel(update.time.localDate(LocalTimeConverter.current)).unbroken()
    val whole = stringResource(R.string.chart_reading, day, keptAmount(update.total, currency))
    val percent = formatGainPercent(update.gain, update.invested).takeUnless { hidesInvested() }
    if (percent == null) return AnnotatedString(whole)
    return buildAnnotatedString {
        append(stringResource(R.string.chart_reading, whole, ""))
        withStyle(SpanStyle(if (update.gain < 0) expenseRed(panel) else incomeGreen(panel))) { append(percent) }
    }
}

/** What takes the most room of all that's read of these [updates]: each part a line can end at, at its longest. */
@Composable
@ReadOnlyComposable
internal fun longestReading(updates: List<GraphUpdate>, currency: String): AnnotatedString {
    val parts = updates.map { updateReading(it, currency).text.split(' ') }
    val longest = List(parts.maxOf { it.size }) { part -> parts.mapNotNull { it.getOrNull(part) }.maxBy { it.length } }
    return AnnotatedString(longest.joinToString(" "))
}

/** A held update's [reading], in the legend's place. */
@Composable
internal fun HeldUpdate(reading: AnnotatedString) {
    Text(
        text = reading,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}
