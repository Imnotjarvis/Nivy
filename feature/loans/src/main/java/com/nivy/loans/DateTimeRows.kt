package com.nivy.loans

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.ui.time.LocalDateTimePicker
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.theme.components.DateRow
import com.nivy.wallet.ui.theme.components.PickRow
import java.time.LocalDateTime

/**
 * A loan's date and its time, a row each, which picks another and keeps the other part. One with no date has
 * "No date" alone, to pick a day, at the time it is now.
 */
@Composable
internal fun DateTimeRows(
    dateTime: LocalDateTime?,
    onPick: (LocalDateTime) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateTimePicker = LocalDateTimePicker.current
    val timeProvider = LocalTimeProvider.current
    val pickDate = {
        val from = dateTime ?: timeProvider.localNow()
        dateTimePicker.pickDate(initialDate = from.toLocalDate()) { onPick(from.with(it)) }
    }

    if (dateTime == null) {
        PickRow(
            text = stringResource(R.string.loan_no_date),
            icon = R.drawable.ic_calendar,
            modifier = modifier,
            onPick = pickDate,
        )
        return
    }

    Column(modifier) {
        DateRow(dateTime = dateTime, onPick = pickDate)

        Spacer(Modifier.height(8.dp))

        PickRow(
            text = with(LocalTimeFormatter.current) { dateTime.toLocalTime().format() },
            icon = R.drawable.ic_clock,
            onPick = {
                dateTimePicker.pickTime(initialTime = dateTime.toLocalTime()) { onPick(dateTime.with(it)) }
            },
        )
    }
}
