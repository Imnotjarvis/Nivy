package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.time.impl.AndroidDateTimePicker
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * The date picker and the time picker, over a page. Material 3 lays them out, so what an update of it
 * changes in them shows here. What's chosen is in the accent, AM or PM like the hour.
 */
@RunWith(TestParameterInjector::class)
class DateTimePickersPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    private val pickers = AndroidDateTimePicker(timeProvider = mockk(), timeConverter = mockk())

    @Test
    fun `snapshot a date to pick`() {
        // In a month that's past, as the picker outlines today.
        pickers.pickDate(initialDate = LocalDate.of(2026, 11, 24), minDate = null, maxDate = null) {}
        snapshotPickers()
    }

    @Test
    fun `snapshot a time to pick`() {
        pickers.pickTime(initialTime = LocalTime.of(14, 30)) {}
        snapshotPickers()
    }

    private fun snapshotPickers() = snapshot(theme, minimal = colors == Colors.Minimal) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            pickers.Content()
        }
    }
}
