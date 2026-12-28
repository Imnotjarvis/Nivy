package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.ui.component.weekdayName
import com.nivy.wallet.utils.amountAndCode
import java.time.format.TextStyle

/**
 * What's scheduled over the next days, as a list: what's overdue first, each saying whether it
 * counts, then a block for each day something's scheduled on, its close at the right, bold, in red
 * on a day below zero, which a red bar runs along, if that shows ([showsBelowZero]).
 */
@Composable
internal fun ScheduledDays(nextDays: NextDays, modifier: Modifier = Modifier) {
    val currency = nextDays.currency
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(BlocksApart)) {
        if (nextDays.overdue.isNotEmpty()) {
            DayBlock(label = stringResource(R.string.overdue), close = null, currency = currency) {
                nextDays.overdue.forEach { entry ->
                    // What goes out counts today; what comes in doesn't.
                    val note = if (entry.amount < 0) {
                        R.string.account_next_days_counted_today
                    } else {
                        R.string.account_next_days_not_counted
                    }
                    EntryRow(entry = entry, currency = currency, note = stringResource(note))
                }
            }
        }
        nextDays.scheduled.groupBy { it.day }.forEach { (day, entries) ->
            DayBlock(
                label = stringResource(
                    R.string.account_next_days_day,
                    weekdayName(day.dayOfWeek, TextStyle.FULL),
                    dayLabel(day),
                ),
                close = nextDays.closes[nextDays.days.indexOf(day)],
                currency = currency,
            ) {
                entries.forEach { entry -> EntryRow(entry = entry, currency = currency, note = kindNote(entry.kind)) }
            }
        }
    }
}

/** What a payment goes by: its [title], else what kind of transaction it is, its [type]. */
@Composable
@ReadOnlyComposable
internal fun paymentTitle(title: String?, type: TransactionType): String = title ?: stringResource(type.label())

// A day's label and its close at the right, then what moves it that day; a day below zero has a
// red bar along the block's left edge.
@Composable
private fun DayBlock(label: String, close: Double?, currency: String, rows: @Composable () -> Unit) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val below = close != null && showsBelowZero(close)
    Box(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(color = Gray),
                )
                if (close != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = amountAndCode(close, currency),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (below) red else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(RowsApart)) { rows() }
        }
        if (below) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(BarWidth)
                    .background(red, PillShape)
            )
        }
    }
}

// An entry as on the Balance tab's "Coming up": its title over a short note, its signed amount at
// the right, income's in green.
@Composable
private fun EntryRow(entry: NextDayEntry, currency: String, note: String) {
    val green = incomeGreen(MaterialTheme.colorScheme.surfaceVariant)
    val amount = amountAndCode(entry.amount, currency, entry.amountKind)
    InfoRow(
        title = paymentTitle(entry.title, entry.type),
        value = if (entry.amount > 0) "+$amount" else amount,
        note = note,
        wholeNote = true,
        valueColor = if (entry.type == TransactionType.INCOME) green else MaterialTheme.colorScheme.onSurface,
        wrapsTitle = true,
    )
}

// What an entry is, in a few words.
@Composable
@ReadOnlyComposable
private fun kindNote(kind: NextDayKind): String = when (kind) {
    NextDayKind.Planned -> stringResource(R.string.month_planned)
    is NextDayKind.Transfer -> stringResource(
        if (kind.out) R.string.account_next_days_transfer_to else R.string.account_next_days_transfer_from,
        kind.account,
    )
    is NextDayKind.Card -> pluralStringResource(R.plurals.month_purchases_count, kind.purchases, kind.purchases)
    NextDayKind.Entered -> stringResource(R.string.account_next_days_entered)
}

private val BlocksApart = 12.dp
private val RowsApart = 8.dp
private val BarWidth = 4.dp
