package com.nivy.ui.time

import androidx.compose.runtime.staticCompositionLocalOf
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.ui.time.impl.DateTimePicker

// The app's injected time services, for composables that show dates and times, or pick them. The app's
// theme provides them from Hilt; the screenshot tests, their own.

val LocalTimeConverter = staticCompositionLocalOf<TimeConverter> { error("No LocalTimeConverter") }

val LocalTimeProvider = staticCompositionLocalOf<TimeProvider> { error("No LocalTimeProvider") }

val LocalTimeFormatter = staticCompositionLocalOf<TimeFormatter> { error("No LocalTimeFormatter") }

val LocalDateTimePicker = staticCompositionLocalOf<DateTimePicker> { error("No LocalDateTimePicker") }
