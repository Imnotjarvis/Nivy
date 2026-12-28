package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.component.nearDayName
import com.nivy.wallet.utils.formatLocal
import com.nivy.wallet.utils.unbroken
import java.time.LocalDateTime

/**
 * A date to pick in a dialog: the weekday short, then the date in the user's format, "Tue, Dec 1";
 * today, tomorrow or yesterday as that word, with the date under it in grey.
 */
@Composable
fun DateRow(dateTime: LocalDateTime, modifier: Modifier = Modifier, onPick: () -> Unit) {
    val date = dateTime.toLocalDate()
    val nearDay = nearDayName(date)
    // The short weekday name, then the date in the format the user chose, which stays on
    // one line when the two don't fit on one.
    val weekdayAndDate = date.formatLocal("EEE") + ", " + with(LocalTimeFormatter.current) {
        dateTime.format(TimeFormatter.Style.DateOnly(includeWeekDay = false)).unbroken()
    }
    PickRow(
        text = nearDay ?: weekdayAndDate,
        icon = R.drawable.ic_calendar,
        modifier = modifier,
        note = weekdayAndDate.takeIf { nearDay != null },
        onPick = onPick,
    )
}

/**
 * A date or a time to pick, across a dialog: its [text], with a [note] under it in grey if it has
 * one, and at the row's end the button, with its [icon], that opens the picker, as a tap on the
 * text does.
 */
@Composable
fun PickRow(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    note: String? = null,
    onPick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The text takes the room the button leaves: on a phone too narrow for one line, a date wraps
        // after the weekday, never cut.
        Column(
            modifier = Modifier
                .weight(1f)
                .clickableNoIndication(rememberInteractionSource(), onPick)
                .heightIn(min = 48.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Normal
                )
            )

            if (note != null) {
                Spacer(Modifier.height(4.dp))

                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = Gray,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        Spacer(Modifier.width(24.dp))

        // The neutral round button, as the editor's close button is. TalkBack has the text for it.
        CircleButton(
            modifier = Modifier
                .size(48.dp)
                .clearAndSetSemantics {},
            icon = icon,
            onClick = onPick,
        )
    }
}
