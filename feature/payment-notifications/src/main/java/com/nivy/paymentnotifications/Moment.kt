package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.dayName
import com.nivy.wallet.utils.unbroken
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

/** When a payment was: "Today at 9:41 PM", "Dec 22 at 6:20 PM". */
@Composable
@ReadOnlyComposable
internal fun momentText(moment: Instant): String {
    val local = local(moment)
    return stringResource(R.string.payments_time, dayName(local.toLocalDate()).unbroken(), clock(local.toLocalTime()))
}

/** When one of the chosen apps last posted a notification, in a sentence; null: none has yet. */
@Composable
@ReadOnlyComposable
internal fun heardText(moment: Instant?): String {
    if (moment == null) return stringResource(R.string.payments_heard_nothing)
    val local = local(moment)
    val day = local.toLocalDate()
    val time = clock(local.toLocalTime())
    val today = LocalTimeProvider.current.localDateNow()
    return when (day) {
        today -> stringResource(R.string.payments_heard_today, time)
        today.minusDays(1) -> stringResource(R.string.payments_heard_yesterday, time)
        else -> stringResource(R.string.payments_heard_on, dayLabel(day).unbroken(), time)
    }
}

@Composable
@ReadOnlyComposable
private fun local(moment: Instant): LocalDateTime = with(LocalTimeConverter.current) { moment.toLocalDateTime() }

@Composable
@ReadOnlyComposable
private fun clock(time: LocalTime): String = with(LocalTimeFormatter.current) { time.format() }.unbroken()
