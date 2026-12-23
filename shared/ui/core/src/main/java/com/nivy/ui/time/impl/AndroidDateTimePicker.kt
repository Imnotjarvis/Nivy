package com.nivy.ui.time.impl

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.ui.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import com.nivy.design.system.shapes.PillShape

@Stable
@Singleton
class AndroidDateTimePicker @Inject constructor(
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) : DateTimePicker {
    private var datePickerViewState by mutableStateOf<DatePickerViewState?>(null)
    private var timePickerViewState by mutableStateOf<TimePickerViewState?>(null)

    @Composable
    override fun Content() {
        // The app is in English: the pickers' month and day names too. Only they get the
        // English locale, so the rest of the app keeps the phone's region for numbers.
        val configuration = LocalConfiguration.current
        val english = remember(configuration) {
            Configuration(configuration).apply { setLocale(Locale.ENGLISH) }
        }
        CompositionLocalProvider(LocalConfiguration provides english) {
            datePickerViewState?.let { DatePicker(it) }
            timePickerViewState?.let { TimePicker(it) }
        }
    }

    @Composable
    fun DatePicker(
        viewState: DatePickerViewState,
        modifier: Modifier = Modifier
    ) {
        val selectableDates = remember(viewState) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    viewState.allows(utcTimeMillis.toUtcDate())

                override fun isSelectableYear(year: Int): Boolean =
                    (viewState.minDate == null || year >= viewState.minDate.year) &&
                        (viewState.maxDate == null || year <= viewState.maxDate.year)
            }
        }
        // With no date to start from, today or the nearest allowed day is preselected, so
        // "Select" picks it rather than closing with nothing chosen.
        val initialDate = viewState.initialDate ?: timeProvider.localDateNow().let { today ->
            when {
                viewState.allows(today) -> today
                viewState.minDate != null && today < viewState.minDate -> viewState.minDate
                else -> viewState.maxDate ?: today
            }
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.toUtcMillis(),
            selectableDates = selectableDates,
        )
        DatePickerDialog(
            modifier = modifier,
            onDismissRequest = { datePickerViewState = null },
            confirmButton = {
                ConfirmButton(onClick = {
                    datePickerViewState = null
                    pickerState.selectedDateMillis?.toUtcDate()?.let(viewState.onDatePicked)
                })
            },
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        ) {
            // The date at the top is in headlineLarge: in the app's font, 40 sp cuts its year off.
            val typography = MaterialTheme.typography
            MaterialTheme(typography = typography.copy(headlineLarge = typography.headlineSmall)) {
                DatePicker(
                    state = pickerState,
                    colors = DatePickerDefaults.colors(
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        selectedDayContainerColor = MaterialTheme.colorScheme.primary,
                        todayContentColor = MaterialTheme.colorScheme.onBackground,
                        todayDateBorderColor = MaterialTheme.colorScheme.onBackground,
                        dayContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        }
    }

    @Composable
    fun TimePicker(
        viewState: TimePickerViewState,
        modifier: Modifier = Modifier
    ) {
        val time = viewState.initialTime ?: timeProvider.localNow().toLocalTime()
        val pickerState = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
        )
        DatePickerDialog(
            modifier = modifier,
            onDismissRequest = { timePickerViewState = null },
            confirmButton = {
                ConfirmButton(
                    onClick = {
                        timePickerViewState = null
                        viewState.onTimePicked(
                            LocalTime.of(pickerState.hour, pickerState.minute)
                        )
                    }
                )
            },
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        ) {
            // The dialog lays its content out in a Box, which ignores ColumnScope's align: the
            // clock is centered across the dialog's width instead.
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                TimePicker(
                    modifier = Modifier.padding(16.dp),
                    state = pickerState,
                    colors = TimePickerDefaults.colors(
                        selectorColor = MaterialTheme.colorScheme.primary,
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary,
                        // The default is the color for primaryContainer, which in minimal colors
                        // is the primary's own: the hour would vanish on it.
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        // AM or PM, chosen like the hour. The default fill is, in minimal colors,
                        // the dialog's own grey: the half not chosen would look chosen.
                        periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary,
                        periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                )
            }
        }
    }

    @Composable
    fun ConfirmButton(
        modifier: Modifier = Modifier,
        onClick: () -> Unit,
    ) {
        Button(
            modifier = modifier,
            shape = PillShape,
            onClick = onClick
        ) {
            Text(text = stringResource(R.string.select))
        }
    }

    override fun pickDate(initialDate: Instant?, onDatePick: (LocalDate) -> Unit) {
        pickDate(
            initialDate = initialDate?.let { with(timeConverter) { it.toLocalDate() } },
            onDatePick = onDatePick,
        )
    }

    override fun pickDate(
        initialDate: LocalDate?,
        minDate: LocalDate?,
        maxDate: LocalDate?,
        onDatePick: (LocalDate) -> Unit
    ) {
        datePickerViewState = DatePickerViewState(
            initialDate = initialDate,
            minDate = minDate,
            maxDate = maxDate,
            onDatePicked = onDatePick
        )
    }

    override fun pickTime(initialTime: LocalTime?, onTimePick: (LocalTime) -> Unit) {
        timePickerViewState = TimePickerViewState(
            initialTime = initialTime,
            onTimePicked = onTimePick
        )
    }

    @Immutable
    data class DatePickerViewState(
        val initialDate: LocalDate?,
        val minDate: LocalDate?,
        val maxDate: LocalDate?,
        val onDatePicked: (LocalDate) -> Unit
    ) {
        fun allows(date: LocalDate): Boolean =
            (minDate == null || date >= minDate) && (maxDate == null || date <= maxDate)
    }

    @Immutable
    data class TimePickerViewState(
        val initialTime: LocalTime?,
        val onTimePicked: (LocalTime) -> Unit
    )
}

// The Material 3 date picker counts a day as the UTC midnight that starts it, whatever the
// device's time zone, so dates convert to and from it in UTC.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
