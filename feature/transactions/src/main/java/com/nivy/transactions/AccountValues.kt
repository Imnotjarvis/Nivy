package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.time.localDate
import com.nivy.data.model.AccountValue
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.component.NameAndValue
import com.nivy.wallet.ui.component.ShowAllChip
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.shownOf
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.showsAsZero
import com.nivy.wallet.utils.signedAmount
import com.nivy.wallet.utils.unbroken
import kotlin.math.abs

/**
 * The values entered, [entries], the latest first, each a row that [onOpen]s it: the first four of more than five,
 * over a chip that lists them [whole], as [onShowAll] is told.
 */
internal fun LazyListScope.valueEntries(
    entries: List<ValueEntry>,
    currency: String,
    whole: Boolean,
    onShowAll: () -> Unit,
    onOpen: (AccountValue) -> Unit,
) {
    val shown = shownOf(entries, whole)
    items(shown, key = { it.value.id.value }) { entry ->
        Spacer(Modifier.height(12.dp))
        ValueEntryRow(entry = entry, currency = currency) { onOpen(entry.value) }
    }
    if (shown.size < entries.size) {
        item(key = "all_values") {
            ShowAllChip(entries.size, Modifier.padding(start = 16.dp, top = 12.dp), onClick = onShowAll)
        }
    }
}

/**
 * A value entered: its day, when the one before it was, with what moved in or out of the account since, and its
 * cash, if entered; what the investments were worth, and how much more was gained since the one before. The first has
 * the money invested by then in place of the one before it, and all it had gained. The value and its cash are another
 * day's, so they hide with any amount (AmountKind.Mixed), and while only some hide, what moved and what was gained go
 * too.
 */
@Composable
internal fun ValueEntryRow(
    entry: ValueEntry,
    currency: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // Where a word at the start has no room beside the value, as in large text on a narrow phone, the value goes under.
    NameAndValue(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("account_value_entry"),
        wholeValue = true,
        name = {
            Column {
                Text(
                    text = with(LocalTimeFormatter.current) {
                        entry.value.time.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true))
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                EntryNote(sinceTheOneBefore(entry, currency))
                entry.value.cash?.let {
                    EntryNote(stringResource(R.string.cash_amount, amountAndCode(it.value, currency)))
                }
            }
        },
        value = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountAndCode(entry.value.value.value, currency),
                    maxLines = 1,
                    style = MaterialTheme.typography.numberBodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                GainedSince(entry, currency)
            }
        },
    )
}

@Composable
private fun EntryNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(color = Gray, fontWeight = FontWeight.SemiBold)
    )
}

/**
 * What's said under the day of an [entry]: "Since Oct 4, 300.00 EUR in", or nothing of what moved where it shows as
 * zero; the money invested by the first one. What moved can be an income as well as a transfer, so it hides with any.
 */
@Composable
@ReadOnlyComposable
private fun sinceTheOneBefore(entry: ValueEntry, currency: String): String {
    val since = entry.since
        ?: return stringResource(R.string.invested_amount, keptAmount(entry.invested, currency, AmountKind.Invested))
    val day = dayLabel(since.localDate(LocalTimeConverter.current)).unbroken()
    val still = entry.moved.showsAsZero(NivyCurrency.fromCode(currency))
    return if (still || hidesInvested()) {
        stringResource(R.string.since_time, day)
    } else {
        stringResource(
            if (entry.moved > 0) R.string.value_since_moved_in else R.string.value_since_moved_out,
            day,
            keptAmount(abs(entry.moved), currency),
        )
    }
}

// How much more was gained than at the value before, green with a plus or red with a minus, also in minimal colors, or
// grey when it comes to nothing. A first value that gained nothing says nothing.
@Composable
private fun GainedSince(entry: ValueEntry, currency: String) {
    val change = entry.change
    val none = change.showsAsZero(NivyCurrency.fromCode(currency))
    if (hidesInvested() || none && entry.since == null) return
    val panel = MaterialTheme.colorScheme.surfaceVariant
    Text(
        text = if (none) amountAndCode(0.0, currency) else "${signedAmount(change, currency)} $currency",
        maxLines = 1,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (none) Gray else if (change < 0) expenseRed(panel) else incomeGreen(panel),
            fontWeight = FontWeight.ExtraBold
        )
    )
}
