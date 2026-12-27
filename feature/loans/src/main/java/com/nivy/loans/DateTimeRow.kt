package com.nivy.loans

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import java.time.LocalDateTime

/** A loan's date and its time, a button each; one with no date has "No date" alone, to pick a day. */
@Composable
internal fun DateTimeRow(
    dateTime: LocalDateTime?,
    onEditDate: () -> Unit,
    onEditTime: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFormatter = LocalTimeFormatter.current

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        NivyOutlinedButton(
            text = with(timeFormatter) {
                dateTime?.format(TimeFormatter.Style.DateOnly(includeWeekDay = true))
            } ?: stringResource(R.string.loan_no_date),
            iconStart = R.drawable.ic_calendar,
            onClick = onEditDate
        )

        if (dateTime != null) {
            Spacer(Modifier.weight(1f))

            NivyOutlinedButton(
                text = with(timeFormatter) {
                    dateTime.toLocalTime().format()
                },
                iconStart = R.drawable.ic_calendar,
                onClick = onEditTime
            )

            Spacer(Modifier.width(24.dp))
        }
    }
}
