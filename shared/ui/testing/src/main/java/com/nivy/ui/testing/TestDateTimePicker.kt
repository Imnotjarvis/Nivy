package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import com.nivy.ui.time.impl.DateTimePicker
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.Temporal

/**
 * The app's date and time pickers, for a test to pick with: as soon as one opens, it picks [time], or what
 * [date] makes of the day it opened on, or the nearest day it allows. Provide it as `LocalDateTimePicker`.
 */
class TestDateTimePicker(
    private val time: LocalTime = LocalTime.NOON,
    private val date: (LocalDate?) -> LocalDate,
) : DateTimePicker {
    /** The days and the times they opened on, in turn. */
    val openedOn = mutableListOf<Temporal?>()

    @Composable
    override fun Content() = Unit

    override fun pickDate(
        initialDate: LocalDate?,
        minDate: LocalDate?,
        maxDate: LocalDate?,
        onDatePick: (LocalDate) -> Unit,
    ) {
        openedOn += initialDate
        onDatePick(date(initialDate).coerceIn(minDate, maxDate))
    }

    override fun pickTime(initialTime: LocalTime?, onTimePick: (LocalTime) -> Unit) {
        openedOn += initialTime
        onTimePick(time)
    }
}
